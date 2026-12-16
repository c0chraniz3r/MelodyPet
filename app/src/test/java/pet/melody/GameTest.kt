package pet.melody

import org.junit.Assert.*
import org.junit.Test

class GameTest {
    @Test fun resumeAfterSave(){
        val gson=com.google.gson.Gson()
        val first=Game(name="Pip",favorites=setOf("song")).listen("song",59000,false,true,0)
        val restored=gson.fromJson(gson.toJson(first),Game::class.java)
        assertEquals(first,restored)
        assertEquals(4,restored.listen("song",1000,true,false,1).total.earned)
    }
    @Test fun carryAcrossTracks(){
        val a=Game().listen("a",59999,false,true,0)
        assertEquals(0,a.total.earned)
        assertEquals(35,a.listen("b",1740001,false,true,0).total.earned)
    }
    @Test fun repeatedFavorites(){
        var game=Game(favorites=setOf("a"))
        repeat(10){game=game.listen("a",60000,true,true,0)}
        assertEquals(40,game.total.earned)
        assertTrue(game.badges().getValue("On Repeat"))
        assertEquals(0,game.bag.drop(4).sum())
    }
    @Test fun uniqueTreat(){
        var game=Game()
        repeat(11){game=game.listen(it.toString(),10000,true,true,0)}
        assertEquals(1,game.bag[4])
    }
    @Test fun skipAndSeek(){
        val pass=Traversal()
        assertEquals(1000L,pass.sample(1000,90000))
        pass.seek()
        pass.sample(100000,100000)
        assertFalse(pass.finish(100000))
        assertFalse(Traversal(90000).finish(100000))
    }
    @Test fun singleCompletion(){
        val pass=Traversal()
        pass.sample(60000,60000)
        assertTrue(pass.finish(60000))
        assertFalse(pass.finish(60000))
        assertEquals(0L,pass.sample(1000,1000))
    }
    @Test fun evolution(){
        val baby=Game().care(0)
        assertEquals(1,baby.stage)
        assertEquals(baby,baby.care(0))
        val grown=baby.copy(xp=500,bond=100)
        assertEquals(1,grown.stage)
        assertEquals(4,grown.listen("a",36000000,false,true,0).stage)
        assertEquals(1,baby.copy(name="Pip").age(999999999).stage)
    }
}
