package pet.melody

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.*
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter

fun Song.item(dir:java.io.File):MediaItem=MediaItem.Builder().setMediaId(id)
    .setUri(if(libri && localCopy(dir).exists()) Uri.fromFile(localCopy(dir)) else Uri.parse(id))
    .apply { if(book && !libri) setMimeType(MimeTypes.AUDIO_MP4) }
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).build()).build()

fun Player.togglePlayback(){
    if(isPlaying)pause() else {
        if(playbackState==Player.STATE_ENDED)seekToDefaultPosition()
        if(playbackState==Player.STATE_IDLE)prepare()
        play()
    }
}
fun time(ms:Long)="%d:%02d:%02d".format(ms/3600000,ms/60000%60,ms/1000%60)

@Composable fun NowPlaying(song:Song,p:Player,game:Game,reduced:Boolean,favorite:Boolean,toggle:()->Unit){
    val context=LocalContext.current
    val art by produceState<android.graphics.Bitmap?>(null,song.id){
        value=null
        if(song.libri)return@produceState
        value=withContext(Dispatchers.IO){
            runCatching{
                val reader=MediaMetadataRetriever()
                try {
                    reader.setDataSource(context,Uri.parse(song.id))
                    reader.embeddedPicture?.let { bytes->
                        val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
                        options.inSampleSize=maxOf(1,maxOf(options.outWidth,options.outHeight)/600)
                        options.inJustDecodeBounds=false
                        BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
                    }
                }finally{reader.release()}
            }.getOrNull()
        }
    }
    var pos by remember {mutableLongStateOf(0L)}
    var duration by remember {mutableLongStateOf(1L)}
    var drag by remember(song.id){mutableStateOf<Float?>(null)}
    var repeatMode by remember{mutableIntStateOf(p.repeatMode)}
    var shuffle by remember{mutableStateOf(p.shuffleModeEnabled)}
    LaunchedEffect(song.id){
        while(true){
            pos=p.currentPosition
            duration=p.duration.coerceAtLeast(1)
            repeatMode=p.repeatMode
            shuffle=p.shuffleModeEnabled
            delay(300)
        }
    }
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(10.dp)){
        art?.let{Image(it.asImageBitmap(),"Album cover",Modifier.size(208.dp))}
            ?:RoomArt(game,p.isPlaying,reduced)
        Heading(song.title)
        Text("${song.artist} • ${song.album}")
        Slider(drag?:pos.toFloat(),{drag=it},valueRange=0f..duration.toFloat(),
            onValueChangeFinished={drag?.let{p.seekTo(it.toLong())};drag=null})
        Text("${time(drag?.toLong()?:pos)} / ${time(duration)}")
        Row(Modifier.horizontalScroll(rememberScrollState())){
            if(song.book) TextButton(onClick={p.seekTo((p.currentPosition-30000).coerceAtLeast(0))}){Text("−30s")}
            else TextButton(onClick={p.seekToPrevious()}){Text("Previous")}
            TextButton(onClick={p.seekBack()}){Text("Rewind")}
            Button(onClick={p.togglePlayback()}){Text(if(p.isPlaying)"Pause" else "Play")}
            if(song.book) TextButton(onClick={p.seekTo((p.currentPosition+30000).coerceAtMost(duration))}){Text("+30s")}
            else TextButton(onClick={p.seekToNext()}){Text("Next")}
        }
        Row(Modifier.horizontalScroll(rememberScrollState())){
            FilterChip(shuffle,{p.shuffleModeEnabled=!shuffle},{Text("Shuffle")})
            FilterChip(repeatMode!=0,{p.repeatMode=(repeatMode+1)%3},{Text("Repeat ${listOf("off","one","all")[repeatMode]}")})
            FilterChip(favorite,toggle,{Text("♥ Favorite")})
        }
    }
}

@Composable fun Stats(g:Game,songs:Map<String,Song>){
    var period by remember{mutableIntStateOf(3)}
    val today=LocalDate.now()
    val start=when(period){
        0->today
        1->today.with(DayOfWeek.MONDAY)
        2->today.withDayOfMonth(1)
        else->LocalDate.MIN
    }
    val days=g.days.filterKeys{LocalDate.parse(it)>=start}.values
    val total=if(period==3)g.total else Day(days.sumOf{it.ms},days.sumOf{it.songs},days.sumOf{it.earned},days.sumOf{it.used})
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(Modifier.horizontalScroll(rememberScrollState())){
            listOf("Today","Week","Month","Lifetime").forEachIndexed{i,title->
                FilterChip(period==i,{period=i},{Text(title)})
            }
        }
        Heading(time(total.ms))
        Text("${total.songs} songs completed\n${total.earned} food earned • ${total.used} consumed")
        Heading("Lifetime")
        Text("${g.name} • ${(System.currentTimeMillis()-g.born)/86400000} days old\nLevel ${g.level} • ${g.xp} XP")
        Heading("Most played")
        g.counts.entries.sortedByDescending{it.value}.take(5).forEach{
            Text("${it.value} × ${songs[it.key]?.title.orEmpty()}")
        }
        Heading("Favorite artists")
        g.counts.entries.groupBy { songs[it.key]?.artist }.mapValues { it.value.sumOf{row->row.value} }
            .entries.sortedByDescending{it.value}.take(5).forEach{Text("${it.key} • ${it.value} plays")}
        Heading("Recent listens")
        val fmt=DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
        var limit by remember{mutableIntStateOf(12)}
        g.history.takeLast(limit).asReversed().forEach{
            Text("${songs[it.id]?.title}  ${if(it.completed)"✓" else ""}\n${fmt.format(Instant.ofEpochMilli(it.at))} • ${time(it.ms)}")
        }
        if(limit<g.history.size)TextButton(onClick={limit+=20}){Text("Show more")}
    }
}
