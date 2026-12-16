package pet.melody

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun RoomArt(g:Game,playing:Boolean,reduced:Boolean,sleep:Boolean=false){
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing,reduced){
        frame=0
        if(!reduced) while(true){delay(if(playing)135 else 360);frame=(frame+1)%24}
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.72f).clip(RoundedCornerShape(22.dp))
        .semantics { contentDescription="${g.name}, ${stages[g.stage]}, "+when{
            sleep->"sleeping";g.fullness<20->"hungry";playing->"dancing";else->"resting"} }){
        val ink=Color(0xff432e57)
        val cream=Color(0xfffff2ce)
        val blush=Color(0xffff8082)
        val violet=Color(0xff8665bf)
        val aqua=Color(0xff69dfc1)
        val gold=Color(0xffffcc54)
        val sky=if(6 in g.decor)Color(0xff504482) else Color(0xffffcbb6)
        scale(size.width/96,size.height/56,Offset.Zero){
            fun box(x:Int,y:Int,w:Int,h:Int,c:Color)=drawRect(c,Offset(x.toFloat(),y.toFloat()),Size(w.toFloat(),h.toFloat()))
            fun star(x:Int,y:Int){box(x-1,y,3,1,gold);box(x,y-1,1,3,cream)}
            box(0,0,96,56,sky)
            repeat(12){box(it*8,0,2,38,cream.copy(alpha=.18f))}
            box(0,36,96,20,Color(0xffcf8391))
            repeat(3){box(0,38+it*7,96,6,Color(0xfff3a58d))}
            box(7,6,24,24,ink);box(8,7,22,22,cream);box(9,8,20,19,violet)
            box(12,11,6,6,gold);box(15,10,4,5,violet);star(25,13);star(14,22)
            box(18,8,2,19,cream);box(9,17,20,2,cream)
            box(5,29,28,2,ink)
            if(8 in g.decor)repeat(9){star(6+it*10,2+it%2*2)}
            box(73,30,17,15,ink);box(74,31,15,12,violet);box(80,34,3,1,cream)
            if(9 in g.decor){
                box(73,26,17,4,aqua);box(75,24,12,2,ink);box(79,24,4,2,blush)
            }else{
                box(78,24,7,6,cream);box(80,17,2,7,ink);box(76,18,5,4,aqua);box(82,15,4,5,aqua)
            }
            val rug=if(10 in g.decor)ink else violet
            box(23,41,50,9,rug);box(19,43,58,5,rug);box(26,42,44,6,if(7 in g.decor)blush else Color(0xffb798ed))
            if(10 in g.decor)repeat(10){box(25+it*5,48,2,1,gold)}
            val beat=listOf(0,1,2,1)[frame%4]
            val bounce=if(sleep)0 else if(playing)beat*(if(11 in g.decor)3 else 2) else beat/2
            val step=if(playing && !sleep && frame%8>=4)1 else 0
            if(playing && !sleep) for(x in listOf(31,62)){
                val y=23-frame%12
                box(x,y,4,3,ink);box(x+3,y-6,1,7,ink);box(x+4,y-6,3,2,ink)
            }
            box(38,44,20,2,ink.copy(alpha=.35f))
            val zoom=if(g.stage==0)1.65f else 1.65f+g.stage*.20f
            translate(48f+step,45f-bounce){
                scale(zoom,zoom,Offset.Zero){
                    val body=when {1 in g.decor->aqua;0 in g.decor->blush;else->listOf(gold,blush,aqua,Color(0xffc6a0fa))[g.pet]}
                    if(g.stage>0)when(g.pet){
                        0->{box(-1,-13,2,4,ink);box(0,-14,3,2,ink)}
                        1->for(x in listOf(-5,2)){box(x,-14,3,6,ink);box(x+1,-13,1,4,blush)}
                        2->{box(-6,-11,12,8,ink);box(-7,-9,14,4,ink);box(0,-14,1,4,ink);box(-1,-15,3,2,blush)}
                        else->for(x in listOf(-5,3)){box(x,-13,2,4,gold)}
                    }
                    val sprite=if(g.stage==0)listOf("....####....","...#wwww#...","..#wwwwww#..","..#wwwwww#..",
                        ".#wwwwwwww#.",".#wwwwwwww#.",".#wwwwwwww#.",".#wwwwwwww#.",".#wbbwwbbw#.","..#bbbbbb#..","...######...")
                    else listOf("...######...","..#bbbbbb#..",".#bbwwbbbb#.",".#bbbbbbbb#.","#bbbbbbbbbb#",
                        "#bbbbbbbbbb#","#bbbbbbbbbb#","#bbbwwwwbbb#",".#bwwwwwwb#.","..########..","..##....##..")
                    sprite.forEachIndexed { row,line->line.forEachIndexed { col,ch->
                        if(ch!='.')box(col-6,row-11-if(row==10 && col<5)step else 0,1,1,when(ch){'#'->ink;'w'->cream;else->body})
                    }}
                    for(x in listOf(-3,2)){
                        if(sleep || g.energy<15 || frame==19)box(x,-6,2,1,ink) else box(x,-7,1,2,ink)
                        box(x,-5,1,1,blush)
                    }
                    box(-1,-5,2,if(playing && !sleep)2 else 1,if(g.fullness<20)ink else Color(0xffdc5649))
                    if(2 in g.decor){box(-4,-12,8,1,ink);for(x in listOf(-6,4)){box(x,-11,2,6,ink);box(x,-8,2,2,violet)}}
                    if(3 in g.decor || g.stage==4){box(-3,-13,6,2,gold);for(x in -3..2 step 2)box(x,-14,1,1,gold)}
                    if(4 in g.decor)box(-4,-3,8,1,blush)
                    if(5 in g.decor){box(-3,-3,5,3,gold);box(0,-3,1,1,ink);box(2,-3,5,1,ink)}
                }
            }
            if(g.stage>=3){star(29,33);star(66,36)}
        }
    }
}
