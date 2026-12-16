package pet.melody

import org.junit.Assert.*
import org.junit.Test

class LibriVoxTest {
    @Test fun catalog(){
        val rows=parseCatalog("""{"books":[{"id":"200","title":"Alice","authors":[{"first_name":"Lewis","last_name":"Carroll"}],
            "sections":[{"section_number":"2","title":"Two","listen_url":"https://archive.org/download/book/2.mp3"},
            {"section_number":"1","title":"One","listen_url":"http://www.archive.org/download/book/1.mp3"}]}]}""").single()
        assertEquals("One",rows.first().title)
        assertEquals("Lewis Carroll",rows.first().artist)
        assertEquals("https://archive.org/download/book/1.mp3",rows.first().id)
        assertTrue(rows.all { it.libri && it.book })
        assertTrue(musicOnly(rows).isEmpty())
        val listened=Game().listen(rows.first().id,60000,true,true,1)
        assertEquals(1,listened.resumeChapter(rows))
        assertEquals(3,listened.total.earned)
    }
    @Test fun rejectsUnrelatedLinks(){
        assertNull(archiveLink("https://archive.org.example/download/test.mp3"))
        assertNull(archiveLink("file:///download/a.mp3"))
        assertTrue(parseCatalog("""{"error":"Audiobooks could not be found"}""").isEmpty())
    }
}
