package pet.melody

import java.time.LocalDate

val foods = listOf("Melody Munchies","Rhythm Berries","Bass Biscuits","Harmony Apples",
    "Tempo Treats","Golden Music Notes","Symphony Cakes")
val stages = listOf("Egg","Baby","Juvenile","Adult","Legendary")
val species = listOf("Pip • songbird","Luma • moon fox","Bit • synth bot","Momo • cloud imp")
val styles = listOf("Peach","Mint","Headphones","Crown","Scarf","Guitar","Moon wallpaper",
    "Cushion","Star lights","Turntable","Concert stage","Super bounce")

data class Play(val id:String, val at:Long, val ms:Long, val completed:Boolean)
data class Day(val ms:Long=0,val songs:Int=0,val earned:Int=0,val used:Int=0)

data class Game(
    val name:String="", val born:Long=0, val lastCare:Long=0,
    val fullness:Int=45,val energy:Int=80,val joy:Int=65,val bond:Int=0,val xp:Int=0,
    val pet:Int=0,val decor:Set<Int> = emptySet(),
    val bag:List<Int> = listOf(1,0,0,0,0,0,0),
    val total:Day=Day(), val days:Map<String,Day> = emptyMap(),
    val counts:Map<String,Int> = emptyMap(), val history:List<Play> = emptyList(),
    val favorites:Set<String> = emptySet(),val lists:Map<String,List<String>> = emptyMap(),
    val bookmarks:Map<String,Long> = emptyMap(),
    val albumDone:Boolean=false
) {
    val level get() = 1+xp/50
    val stage get() = when {
        xp>=500 && bond>=80 && total.ms>=36000000 -> 4
        xp>=200 && bond>=35 && total.ms>=3600000 -> 3
        xp>=60 && bond>=10 && total.ms>=300000 -> 2
        xp>=10 && bond>=1 -> 1
        else -> 0
    }
    fun age(now:Long):Game {
        if (name.isBlank()) return this
        val hours=((now-lastCare)/3600000).coerceAtLeast(0)
        return copy(lastCare=lastCare+hours*3600000,
            fullness=maxOf(0,fullness-hours.coerceAtMost(24).toInt()*6),
            energy=maxOf(0,energy-hours.coerceAtMost(24).toInt()*5))
    }
    private fun record(delta:Day,date:String=LocalDate.now().toString()):Game {
        fun Day.plusDelta()=Day(ms+delta.ms,songs+delta.songs,earned+delta.earned,used+delta.used)
        return copy(total=total.plusDelta(),days=days+(date to (days[date]?:Day()).plusDelta()))
    }
    fun care(action:Int):Game {
        val feed=action>=0
        if(feed && bag[action]<=0) return this
        val special=action>=4
        val sleep=action == -2
        return record(Day(used=if(feed) 1 else 0)).copy(
            bag=bag.mapIndexed { i,n -> if(i==action)n-1 else n },
            fullness=minOf(100,fullness+if(feed) 30 else 0),
            energy=if(sleep)100 else energy,
            joy=minOf(100,joy+if(special)25 else 8),
            bond=minOf(100,bond+if(special)8 else 2),
            xp=xp+when { special->30; feed->10; else->2 })
    }
    fun listen(id:String,ms:Long,finish:Boolean,newPlay:Boolean,now:Long):Game {
        require(ms>=0)
        fun crossed(period:Long)=((total.ms+ms)/period-total.ms/period).toInt()
        val minutes=crossed(60000)
        val bonus=crossed(1800000)*5+if(finish) (if(id in favorites)3 else 2) else 0
        val treat=finish && id !in counts && (counts.size+1)%10==0
        val stock=bag.toMutableList()
        repeat(minutes){stock[((total.ms/60000+it)%4).toInt()]++}
        stock[0]+=bonus
        if(treat) stock[4+(counts.size/10)%3]++
        val previous=history.lastOrNull()?.takeIf { !newPlay && it.id==id && !it.completed }
        val entry=Play(id,previous?.at?:now,(previous?.ms?:0)+ms,finish)
        return record(Day(ms,if(finish)1 else 0,minutes+bonus+if(treat)1 else 0)).copy(
            counts=if(finish) counts+(id to (counts[id]?:0)+1) else counts,
            history=(if(previous==null)history.takeLast(499) else history.dropLast(1))+entry,
            bag=stock)
    }
    fun badges()=mapOf("First Bite" to (total.used>0),"Music Lover" to (total.ms>=3600000),
        "Album Explorer" to albumDone,"On Repeat" to counts.values.any{it>=10},
        "Musical Buffet" to (total.earned>=1000),"Best Friends" to (bond==100),
        "Legendary Companion" to (stage==4),"Marathon Listener" to (total.ms>=360000000))
}

// A new instance represents a single traversal, including repeat-one transitions.
class Traversal(start:Long=0) {
    private var valid=start==0L
    private var listened=0L
    private var ended=false
    fun seek(){valid=false}
    fun sample(elapsed:Long,advance:Long):Long {
        if(ended) return 0
        val credit=minOf(elapsed,advance).coerceAtLeast(0)
        listened+=credit
        return credit
    }
    fun finish(duration:Long):Boolean {
        if(ended) return false
        ended=true
        return valid && duration>0 && listened>=duration-minOf(1000,duration/20)
    }
}
