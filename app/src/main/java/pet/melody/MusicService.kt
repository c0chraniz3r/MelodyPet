package pet.melody

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.*
import kotlinx.coroutines.*

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MusicService:MediaSessionService(), Player.Listener {
    private lateinit var player:ExoPlayer
    private lateinit var session:MediaSession
    private val store get()=application as Melody
    private val scope=CoroutineScope(Dispatchers.Main)
    private var id=""
    private var position=0L
    private var clock=0L
    private var running=false
    private var duration=0L
    private var pass=Traversal()
    private var fresh=true

    override fun onCreate(){
        super.onCreate()
        player=ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.DEFAULT,true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        player.addListener(this)
        session=MediaSession.Builder(this,player)
            .setSessionActivity(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
        scope.launch { while(isActive){ delay(2000); if(running) sample(player.currentPosition) } }
    }
    override fun onGetSession(controllerInfo:MediaSession.ControllerInfo):MediaSession? =
        if(controllerInfo.uid==android.os.Process.myUid() || controllerInfo.isTrusted) session else null

    private fun sample(end:Long,finished:Boolean=false){
        val now=SystemClock.elapsedRealtime()
        val ms=if(running) pass.sample(now-clock,end-position) else 0L
        clock=now
        position=end
        val complete=finished && pass.finish(duration)
        val track=id
        if(track.isEmpty()) return
        if(ms==0L && !complete){
            if(finished && store.songs.value.any { it.id==track && it.book })
                store.change { it.checkpoint(track,end,true) }
            return
        }
        val first=fresh
        fresh=false
        val date=System.currentTimeMillis()
        store.change { game ->
            val earned=game.listen(track,ms,complete,first,date)
            val updated=if(store.songs.value.any { it.id==track && it.book })
                earned.checkpoint(track,end,finished) else earned
            if(!complete || updated.albumDone) updated else {
                val songs=store.songs.value
                val song=songs.find { it.id==track }
                val album=songs.filter { it.albumKey==song?.albumKey }
                updated.copy(albumDone=song?.albumKey!=null &&
                    album.size>=2 && album.all { it.id in updated.counts })
            }
        }
    }
    override fun onPositionDiscontinuity(oldPosition:Player.PositionInfo,newPosition:Player.PositionInfo,reason:Int){
        val auto=reason==Player.DISCONTINUITY_REASON_AUTO_TRANSITION
        sample(oldPosition.positionMs,auto)
        val next=newPosition.mediaItem?.mediaId.orEmpty()
        if(auto || next!=id || oldPosition.mediaItemIndex!=newPosition.mediaItemIndex ||
            reason==Player.DISCONTINUITY_REASON_REMOVE || newPosition.positionMs==0L){
            fresh=true
            pass=Traversal(newPosition.positionMs)
        }else pass.seek()
        if(reason==Player.DISCONTINUITY_REASON_SEEK && store.songs.value.any { it.id==next && it.book }){
            val target=newPosition.positionMs
            store.change { it.checkpoint(next,target,false) }
        }
        id=next
        position=newPosition.positionMs
        duration=player.duration
        clock=SystemClock.elapsedRealtime()
        running=player.isPlaying
    }
    override fun onEvents(player:Player,events:Player.Events){
        val current=player.currentMediaItem?.mediaId.orEmpty()
        if(current!=id){
            id=current
            fresh=true
            pass=Traversal()
            position=0
        }
        duration=player.duration
        sample(player.currentPosition,player.playbackState==Player.STATE_ENDED)
        running=player.isPlaying
    }
    override fun onPlayerError(error:PlaybackException){
        store.notice.value="Unable to play this track. Check format or file access."
    }
    override fun onDestroy(){
        sample(player.currentPosition)
        scope.cancel()
        player.removeListener(this)
        session.release()
        player.release()
        super.onDestroy()
    }
}
