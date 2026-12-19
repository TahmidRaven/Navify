package dev.sisyphus.navify

data class Account(val server: String, val username: String, val password: String) {
    override fun toString(): String = "Account(server=$server, username=$username, password=<redacted>)"
}

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val coverArt: String? = null,
    val duration: Int = 0,
    val starred: Boolean = false,
    // Opaque account-scoped cache key, never an authenticated URL.
    val offlineKey: String? = null,
)

data class MusicPlaylist(
    val id: String,
    val name: String,
    val count: Int = 0,
    val coverArt: String? = null,
    val duration: Int = 0,
)

data class MusicAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val coverArt: String? = null,
    val year: Int = 0,
)

data class LibraryState(
    val account: Account? = null,
    val connecting: Boolean = false,
    val loading: Boolean = false,
    val playlists: List<MusicPlaylist> = emptyList(),
    val albums: List<MusicAlbum> = emptyList(),
    val favorites: List<Song> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<Song> = emptyList(),
    val searching: Boolean = false,
    val selectedPlaylist: MusicPlaylist? = null,
    val selectedAlbum: MusicAlbum? = null,
    val detailSongs: List<Song> = emptyList(),
    val detailLoading: Boolean = false,
    val error: String? = null,
    val savedLoginAvailable: Boolean = false,
    val savedLoginLabel: String = "",
    val savedLoginServer: String = "",
)

data class PlaybackState(
    val song: Song? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = 0,
    val queueIndex: Int = 0,
    val queue: List<Song> = emptyList(),
    val error: String? = null,
    val wantsPlayback: Boolean = false,
)

fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    val minutes = safe / 60
    val remainder = (safe % 60).toString().padStart(2, '0')
    return if (safe < 3600) "$minutes:$remainder"
    else "${safe / 3600}:${(minutes % 60).toString().padStart(2, '0')}:$remainder"
}
