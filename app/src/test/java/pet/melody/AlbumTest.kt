package pet.melody

import org.junit.Assert.*
import org.junit.Test

class AlbumTest {
    private val song=Song("1","Zebra","Pip","Moon","Various",1,1)
    @Test fun compilationAndDiscOrder(){
        val album=albumsOf(listOf(song.copy(id="3",disc=2),
            song.copy(id="2",artist="Fox",title="Alpha",track=2),song)).single()
        assertTrue(album.matches("fox"))
        assertEquals(listOf("1","2","3"),album.tracks.map { it.id })
    }
    @Test fun separateArtistsAndMissingTags(){
        val a=song.copy(albumArtist="")
        assertEquals(2,albumsOf(listOf(a,a.copy(artist="Fox"),a.copy(album="<unknown>"),
            a.copy(album=" "),a.copy(album=" moon "))).size)
    }
    @Test fun missingNumbersSortLast(){
        assertEquals(3,tagNumber("03/12"))
        assertEquals(0,tagNumber("unknown"))
        val other=song.copy(id="2",title="Alpha",track=0)
        assertEquals(song,albumsOf(listOf(other,song)).single().tracks.first())
    }
}
