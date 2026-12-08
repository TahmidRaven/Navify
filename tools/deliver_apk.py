"""Publish an explicitly requested APK to a temporary private Tailscale link.

Requires NAVIFY_SSH_HOST, NAVIFY_SSH_USER and NAVIFY_SSH_PASSWORD in this process environment. The password is never
saved, logged, copied into the APK or passed on a remote command line.
"""
import datetime
import base64
import hashlib
import json
import os
from pathlib import Path
import shlex
import sys
import urllib.request
import uuid
import warnings

warnings.filterwarnings('ignore', category=DeprecationWarning)
import paramiko

project = Path(__file__).resolve().parents[1]
directory = Path(sys.argv[1]).resolve()
delivery = json.loads((directory / 'delivery.json').read_text())
apk = next(directory.glob('Navify-*-debug.apk'))
sha = hashlib.sha256(apk.read_bytes()).hexdigest()
if delivery['checksums'].get(apk.name) != sha:
    raise RuntimeError('APK delivery checksum mismatch; upload was not started')
native = delivery.get('native_emulator_test') or {}
if not native.get('passed') or native.get('app_apk_sha256') != sha:
    raise RuntimeError('This APK lacks matching successful native-test evidence')
password = os.environ['NAVIFY_SSH_PASSWORD']
username = os.environ['NAVIFY_SSH_USER']
hostname = os.environ['NAVIFY_SSH_HOST']
port = int(os.environ.get('NAVIFY_DELIVERY_PORT', '8877'))
if not 1024 <= port <= 65535:
    raise ValueError('Choose an unprivileged delivery port from 1024 through 65535')
remote_root = '/mnt/raid1/DATA/Downloads/Navify'
remote_name = 'Navify-' + delivery['version'] + '-debug-' + sha[:12] + '.apk'
remote_apk = remote_root + '/' + remote_name
host_source = (project / 'tools/serve_apk.py').read_bytes()
host_hash = hashlib.sha256(host_source).hexdigest()
remote_host = remote_root + '/serve-apk-' + host_hash[:12] + '.py'
client = paramiko.SSHClient()
client.load_system_host_keys()
client.set_missing_host_key_policy(paramiko.WarningPolicy())


def remote_python(source, parameters):
    encoded = base64.b64encode(json.dumps(parameters).encode()).decode()
    prefix = 'import base64,json\nargs=json.loads(base64.b64decode(' + repr(encoded) + '))\n'
    stdin, stdout, stderr = client.exec_command('python3 -u -c ' + shlex.quote(prefix + source), timeout=45)
    stdin.channel.shutdown_write()
    text = stdout.read().decode()
    error = stderr.read().decode()
    if stdout.channel.recv_exit_status():
        raise RuntimeError('Private delivery setup failed: ' + error[-1500:])
    return json.loads(text)


try:
    client.connect(hostname, username=username, password=password,
                   look_for_keys=False, allow_agent=False, timeout=15, auth_timeout=15)
    setup = remote_python("""
from pathlib import Path
import subprocess,json,os,socket
p=Path(args['root'])
if not os.path.ismount('/mnt/raid1'):raise RuntimeError('RAID1 is not mounted')
if p.is_symlink():raise RuntimeError('Delivery directory is a symlink; stopped')
p.mkdir(exist_ok=True)
ip=subprocess.check_output(['tailscale','ip','-4'],text=True,timeout=15).strip().splitlines()[0]
with socket.socket() as probe:probe.bind((ip,args['port']))
print(json.dumps({'ip':ip}))
""", {'root': remote_root, 'port': port})
    sftp = client.open_sftp()
    for local, remote in [(apk, remote_apk), (project / 'tools/serve_apk.py', remote_host)]:
        try:
            sftp.stat(remote)
        except FileNotFoundError:
            partial = remote + '.upload-' + uuid.uuid4().hex
            sftp.put(str(local), partial)
            sftp.chmod(partial, 0o644)
            sftp.rename(partial, remote)
    sftp.close()
    started = remote_python("""
from pathlib import Path
import hashlib,json,subprocess,datetime,socket,time
apk=Path(args['apk'])
if hashlib.sha256(apk.read_bytes()).hexdigest()!=args['sha']:raise RuntimeError('Uploaded APK checksum mismatch')
host=Path(args['host'])
if hashlib.sha256(host.read_bytes()).hexdigest()!=args['host_sha']:raise RuntimeError('Download server source checksum mismatch')
log=apk.parent/('download-server-'+str(args['port'])+'.log')
with log.open('ab') as output:
 process=subprocess.Popen(['python3',str(host),'--apk',str(apk),'--bind',args['ip'],'--port',str(args['port']),'--hours','24'],
   stdin=subprocess.DEVNULL,stdout=output,stderr=subprocess.STDOUT,start_new_session=True)
deadline=time.monotonic()+15
while True:
 if process.poll() is not None:raise RuntimeError('Download process exited before startup: '+log.read_text()[-1000:])
 try:
  with socket.create_connection((args['ip'],args['port']),timeout=1):break
 except OSError:
  if time.monotonic()>deadline:raise RuntimeError('Private download server did not become ready')
  time.sleep(0.1)
record={'pid':process.pid,'url':'http://'+args['ip']+':'+str(args['port'])+'/'+apk.name,'sha256':args['sha'],'apk':str(apk),
 'expires_utc':(datetime.datetime.now(datetime.timezone.utc)+datetime.timedelta(hours=24)).isoformat()}
(apk.parent/('download-server-'+str(args['port'])+'.json')).write_text(json.dumps(record,indent=2))
print(json.dumps(record))
""", {'apk': remote_apk, 'sha': sha, 'host': remote_host, 'host_sha': host_hash, 'ip': setup['ip'], 'port': port})
finally:
    client.close()

# Validate the actual HTTP download, not merely the child process creation.
digest = hashlib.sha256()
with urllib.request.urlopen(started['url'], timeout=45) as response:
    for chunk in iter(lambda: response.read(1024 * 1024), b''):
        digest.update(chunk)
if digest.hexdigest() != sha:
    raise RuntimeError('Private HTTP download checksum did not match the APK')
(project / 'delivery.local.json').write_text(json.dumps(started, indent=2))
(directory / 'private-download.json').write_text(json.dumps(started, indent=2))
print('PRIVATE_APK_DOWNLOAD_VERIFIED', json.dumps(started))
