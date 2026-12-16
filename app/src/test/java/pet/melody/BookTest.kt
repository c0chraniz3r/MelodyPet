package pet.melody

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class BookTest {
    @Test fun extension(){
        assertTrue(isM4b("Long Story.M4B"))
        assertFalse(isM4b("story.m4b.txt"))
        assertFalse(isM4b(null))
    }
    @Test fun separateQueues(){
        val song=Song("1","Title","Artist","Album")
        val mixed=listOf(song,song.copy(id="2",book=true))
        assertEquals(listOf(song),musicOnly(mixed))
        assertEquals(listOf(song),albumsOf(mixed).single().tracks)
    }
    @Test fun resumeAndFeed(){
        val gson=Gson()
        val first=gson.fromJson("{}",Game::class.java).checkpoint("book",7200000,false)
        val saved=gson.fromJson(gson.toJson(first),Game::class.java)
        val pass=Traversal(saved.bookmarks.getValue("book"))
        val next=saved.listen("book",pass.sample(60000,60000),false,true,1)
        assertEquals(1,next.total.earned)
        assertEquals(1,next.care(0).total.used)
        assertFalse(pass.finish(7260000))
        assertTrue(next.checkpoint("book",7260000,true).bookmarks.isEmpty())
    }
}
