"""Run Gradle with the project's isolated, verified toolchain."""
import json
import os
from pathlib import Path
import subprocess
import sys

project = Path(__file__).resolve().parents[1]
config = json.loads((project / 'toolchain.local.json').read_text())
env = dict(os.environ, JAVA_HOME=config['java_home'], ANDROID_HOME=config['sdk'],
           ANDROID_SDK_ROOT=config['sdk'], GRADLE_USER_HOME=config['gradle_user_home'])
env['PATH'] = str(Path(config['java_home']) / 'bin') + os.pathsep + env['PATH']
sys.exit(subprocess.call([config['gradle'], '--console=plain', *sys.argv[1:]],
                         cwd=project, env=env, shell=True))
