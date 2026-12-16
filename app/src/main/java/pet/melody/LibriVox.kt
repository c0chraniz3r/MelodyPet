package pet.melody

import com.google.gson.JsonParser
import java.io.File
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.lifecycle.viewModelScope

val Song.libri get()=book && albumArtist.startsWith("lv:") && id.startsWith("https://archive.org/download/")

fun archiveLink(raw:String):String? = runCatching {
    val uri=URI(raw.trim().replace(" ","%20"))
    require(uri.scheme in listOf("https","http") && uri.host in listOf("archive.org","www.archive.org"))
    require(uri.rawPath.startsWith("/download/") && uri.rawPath.endsWith(".mp3",true))
    "https://archive.org"+uri.rawPath
}.getOrNull()

fun parseCatalog(json:String):List<List<Song>> {
    val root=JsonParser.parseString(json).asJsonObject
    return root.getAsJsonArray("books")?.mapNotNull { row->
        val book=row.asJsonObject
        val author=book.getAsJsonArray("authors")?.joinToString(", "){
            val a=it.asJsonObject
            listOf("first_name","last_name").mapNotNull { key->
                a[key]?.takeUnless { v->v.isJsonNull }?.asString
            }.joinToString(" ").trim()
        }.orEmpty().ifBlank{"Unknown author"}
        val chapters=book.getAsJsonArray("sections")?:return@mapNotNull null
        val tracks=chapters.mapIndexedNotNull { i,section->
            val s=section.asJsonObject
            val url=archiveLink(s["listen_url"]?.takeUnless{it.isJsonNull}?.asString.orEmpty())
                ?:return@mapIndexedNotNull null
            val number=s["section_number"]?.takeUnless{it.isJsonNull}?.asString?.toIntOrNull()?:i+1
            Song(url,s["title"]?.takeUnless{it.isJsonNull}?.asString?:"Chapter $number",author,
                book["title"].asString,"lv:"+book["id"].asString,track=number,book=true)
        }.sortedBy { it.track }
        tracks.takeIf { it.isNotEmpty() && it.size==chapters.size() }
    }.orEmpty()
}

fun Song.localCopy(dir:File)=File(dir,"libri-${java.util.UUID.nameUUIDFromBytes(id.toByteArray())}.mp3")

private fun <T> fetch(url:String,read:(java.io.InputStream)->T):T {
    val connection=URL(url).openConnection() as HttpsURLConnection
    return try {
        connection.connectTimeout=15000
        connection.readTimeout=30000
        connection.setRequestProperty("User-Agent","MelodyPet/1.3 (Android)")
        check(connection.responseCode==200)
        connection.inputStream.use(read)
    }finally{connection.disconnect()}
}

class Catalog(private val vm:PlayerModel){
    val results=MutableStateFlow<List<List<Song>>>(emptyList())
    val status=MutableStateFlow("")
    val saving=MutableStateFlow("")
    val refresh=MutableStateFlow(0)
    fun search(query:String){
        if(!status.compareAndSet("","Searching…"))return
        vm.viewModelScope.launch(Dispatchers.IO){
            try {
                val prefix=URLEncoder.encode("^"+query.trim(),"UTF-8")
                results.value=fetch("https://librivox.org/api/feed/audiobooks/?title=$prefix&format=json&limit=12&extended=1"){
                    parseCatalog(it.bufferedReader().readText())
                }
                if(results.value.isEmpty())vm.store.notice.value="No matches. Try the first words of the title."
            }catch(_:Exception){vm.store.notice.value="LibriVox unavailable. Check your connection and retry."}
            finally{status.value=""}
        }
    }
    fun add(rows:List<Song>){
        vm.viewModelScope.launch {
            try {
                vm.store.db.add(rows)
                vm.store.notice.value="Added to Audiobooks"
            }catch(_:Exception){vm.store.notice.value="Could not save this title."}
        }
    }
    private var job:Job?=null
    fun cancel(){job?.cancel()}
    fun download(rows:List<Song>){
        if(!saving.compareAndSet("","Starting…"))return
        job=vm.viewModelScope.launch(Dispatchers.IO){
            try {
                rows.forEachIndexed { i,song->
                    ensureActive()
                    require(song.libri && archiveLink(song.id)==song.id)
                    val target=song.localCopy(vm.app.filesDir)
                    if(!target.exists()){
                        saving.value="Saving chapter ${i+1} of ${rows.size}"
                        val temp=File(target.path+".part")
                        try {
                            fetch(song.id){input->
                                temp.outputStream().use { out->
                                    val buffer=ByteArray(65536)
                                    while(true){
                                        ensureActive()
                                        val n=input.read(buffer)
                                        if(n<0)break
                                        out.write(buffer,0,n)
                                    }
                                }
                            }
                            check(temp.length()>0 && temp.renameTo(target))
                            refresh.value++
                        }finally{temp.delete()}
                    }
                }
                vm.store.notice.value="Book available offline"
            }catch(_:CancellationException){}catch(_:Exception){
                vm.store.notice.value="Download stopped. Check storage and connection, then retry."
            }finally{saving.value=""}
        }
    }
}

fun Game.resumeChapter(chapters:List<Song>):Int {
    val positions=chapters.mapIndexed { i,s -> s.id to i }.toMap()
    val last=history.lastOrNull { it.id in positions }
    if(last!=null){
        val index=positions.getValue(last.id)
        return if(last.completed) (index+1)%chapters.size else index
    }
    return chapters.indexOfFirst { it.id in bookmarks }.coerceAtLeast(0)
}
