package pet.melody

import android.app.Application
import android.content.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import androidx.room.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.*
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@androidx.room.Entity
data class Song(@PrimaryKey val id:String,val title:String,val artist:String,val album:String,
    @ColumnInfo(defaultValue="''") val albumArtist:String="",
    @ColumnInfo(defaultValue="0") val disc:Int=0,
    @ColumnInfo(defaultValue="0") val track:Int=0,
    @ColumnInfo(defaultValue="0") val book:Boolean=false)
@androidx.room.Entity
data class Save(@PrimaryKey val slot:Int=1,val payload:String)

@Dao interface Library {
    @Query("SELECT * FROM Song ORDER BY title COLLATE NOCASE") fun songs():Flow<List<Song>>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun add(rows:List<Song>)
    @Query("SELECT * FROM Save WHERE slot=1") suspend fun load():Save?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun write(save:Save)
}

@Database(entities=[Song::class,Save::class],version=3,exportSchema=false)
abstract class Vault:RoomDatabase(){ abstract fun library():Library }

val Context.settings by preferencesDataStore("preferences")
val dark=booleanPreferencesKey("dark")
val still=booleanPreferencesKey("still")

class Melody:Application(){
    val db by lazy { Room.databaseBuilder(this,Vault::class.java,"melody.db")
        .addMigrations(object:androidx.room.migration.Migration(1,2){
            override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE Song ADD COLUMN albumArtist TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE Song ADD COLUMN disc INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE Song ADD COLUMN track INTEGER NOT NULL DEFAULT 0")
            }
        },object:androidx.room.migration.Migration(2,3){
            override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
                db.execSQL("ALTER TABLE Song ADD COLUMN book INTEGER NOT NULL DEFAULT 0")
            }
        }).build().library() }
    val songs by lazy { db.songs().stateIn(scope,SharingStarted.Eagerly,emptyList()) }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val lock=kotlinx.coroutines.sync.Mutex()
    private val gson=Gson()
    val game=MutableStateFlow<Game?>(null)
    val notice=MutableStateFlow("")
    override fun onCreate(){
        super.onCreate()
        change { it }
    }
    // Serialize UI and player updates. Only publish committed snapshots.
    fun change(edit:(Game)->Game){
        scope.launch(start=CoroutineStart.UNDISPATCHED){
            lock.lock()
            try {
                withContext(Dispatchers.IO){
                    val before=game.value ?: db.load()?.let { gson.fromJson(it.payload,Game::class.java) } ?: Game()
                    val next=edit(before.age(System.currentTimeMillis()))
                    db.write(Save(payload=gson.toJson(next)))
                    game.value=next
                }
            } catch(e:Exception){ notice.value="Save unavailable • ${e.message}" }
            finally { lock.unlock() }
        }
    }
}

class PlayerModel(val app:Application):AndroidViewModel(app){
    val store=app as Melody
    val catalog=Catalog(this)
    val resolver=app.contentResolver
    val busy=MutableStateFlow(false)
    fun toggle(key:Preferences.Key<Boolean>,current:Boolean){
        viewModelScope.launch { app.settings.edit { it[key]=!current } }
    }
    private fun readFile(file:DocumentFile):Song? {
        val name=file.name?:"Untitled"
        val id=file.uri.toString()
        val book=isM4b(name)
        val reader=MediaMetadataRetriever()
        return try {
            reader.setDataSource(app,file.uri)
            Song(id,reader.extractMetadata(7)?:name,reader.extractMetadata(2)?:"Unknown",
                reader.extractMetadata(1).orEmpty(),
                reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).orEmpty(),
                tagNumber(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)),
                tagNumber(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)),book)
        }catch(_:Exception){
            // Some document providers expose MP4 audiobooks as opaque binary files.
            if(book) Song(id,name,"Unknown","",book=true) else null
        }finally{runCatching { reader.release() }}
    }
    fun importBook(uri:Uri){
        viewModelScope.launch(Dispatchers.IO){
            try {
                val file=requireNotNull(DocumentFile.fromSingleUri(app,uri))
                require(isM4b(file.name))
                resolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val book=requireNotNull(readFile(file))
                store.db.add(listOf(book))
                store.notice.value="Added ${book.title}"
            }catch(_:Exception){store.notice.value="Choose a readable local .m4b file."}
        }
    }
    fun scan(folder:Uri?=null){
        if(!busy.compareAndSet(false,true))return
        viewModelScope.launch(Dispatchers.IO){
            try {
                val rows=mutableListOf<Song>()
                if(folder==null){
                    val uri=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    val columns=mutableListOf("_id","title","artist","album","track")
                    if(android.os.Build.VERSION.SDK_INT>=30) columns.addAll(listOf(
                        MediaStore.Audio.Media.ALBUM_ARTIST, MediaStore.Audio.Media.DISC_NUMBER,
                        MediaStore.Audio.Media.CD_TRACK_NUMBER))
                    columns.add(MediaStore.Audio.Media.DISPLAY_NAME)
                    resolver.query(uri,columns.toTypedArray(),"is_music != 0 OR _display_name LIKE ?",arrayOf("%.m4b"),null)?.use {
                        while(it.moveToNext()){
                            // MediaStore encodes the disc in the thousands digits.
                            val packed=it.getInt(4).coerceAtLeast(0)
                            rows+=Song(ContentUris.withAppendedId(uri,it.getLong(0)).toString(),
                            it.getString(1)?:"Untitled",it.getString(2)?:"Unknown",it.getString(3)?:"",
                            if(columns.size>6) it.getString(5).orEmpty() else "",
                            if(columns.size>6) tagNumber(it.getString(6)).takeIf { n->n>0 } ?: packed/1000 else packed/1000,
                            if(columns.size>6) tagNumber(it.getString(7)).takeIf { n->n>0 } ?: packed%1000 else packed%1000,
                            book=isM4b(it.getString(columns.lastIndex)))
                        }
                    }
                } else {
                    resolver.takePersistableUriPermission(folder,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    fun visit(file:DocumentFile){
                        if(file.isDirectory) file.listFiles().forEach(::visit)
                        else if(isM4b(file.name) || file.type?.startsWith("audio/")==true ||
                            file.name?.substringAfterLast('.')?.lowercase() in listOf("mp3","flac","wav","aac","m4a","ogg")){
                            readFile(file)?.let(rows::add)
                        }
                    }
                    visit(requireNotNull(DocumentFile.fromTreeUri(app,folder)))
                }
                store.db.add(rows)
                store.notice.value="Found ${rows.size} tracks"
            }catch(_:Exception){ store.notice.value="Couldn’t read music. Check access and try again." }
            finally{busy.value=false}
        }
    }
}
