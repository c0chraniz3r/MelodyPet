package pet.melody

fun tagNumber(tag:String?) = tag?.substringBefore('/')?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0

private fun String.tag() = trim().takeUnless { it.equals("<unknown>",true) }.orEmpty()
val Song.credit get() = albumArtist.tag().ifEmpty { artist.tag() }
val Song.albumKey get() = album.tag().takeIf { !book && it.isNotEmpty() }?.let {
    it.lowercase() + "\u0000" + credit.lowercase()
}

data class Album(val key:String, val tracks:List<Song>) {
    val title = tracks.first().album.trim()
    val artist = tracks.first().credit
    fun matches(query:String) = tracks.any {
        listOf(title,artist,it.title,it.artist).any { field -> field.contains(query.trim(),true) }
    }
}

fun albumsOf(songs:List<Song>):List<Album> =
    songs.groupBy { it.albumKey }.mapNotNull { (key,rows) ->
        key?.let {
            Album(it,rows.sortedWith(compareBy<Song>(
                { s -> maxOf(1,s.disc) },
                { s -> s.track.takeIf { n -> n>0 } ?: Int.MAX_VALUE },
                { s -> s.title.lowercase() }, { s -> s.id }
            )))
        }
    }.sortedBy { it.key }
