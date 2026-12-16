package pet.melody

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.emptyPreferences
import androidx.media3.session.*
import kotlinx.coroutines.delay

class MainActivity:ComponentActivity(){
    private val model by viewModels<PlayerModel>()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContent {
            val prefs by settings.data.collectAsState(initial=emptyPreferences())
            val game by model.store.game.collectAsState()
            val message by model.store.notice.collectAsState()
            var controller by remember { mutableStateOf<MediaController?>(null) }
            DisposableEffect(Unit){
                val future=MediaController.Builder(this@MainActivity,
                    SessionToken(this@MainActivity,ComponentName(this@MainActivity,MusicService::class.java))).buildAsync()
                future.addListener({runCatching { controller=future.get() }.onFailure{
                    model.store.notice.value="Player unavailable. Restart MelodyPet."
                }},ContextCompat.getMainExecutor(this@MainActivity))
                onDispose { MediaController.releaseFuture(future) }
            }
            LaunchedEffect(message){
                if(message.isNotEmpty()){
                    Toast.makeText(this@MainActivity,message,Toast.LENGTH_LONG).show()
                    model.store.notice.value=""
                }
            }
            val night=prefs[dark]?:isSystemInDarkTheme()
            val palette=if(night) darkColorScheme(background=Color(0xff211b32),primary=Color(0xffffb19f))
                else lightColorScheme(background=Color(0xfffff6e9),primary=Color(0xff643a92),
                    onBackground=Color(0xff392946),secondaryContainer=Color(0xffffd7c9))
            MaterialTheme(colorScheme=palette){
                Surface(color=palette.background,modifier=Modifier.fillMaxSize()){
                    val g=game
                    val p=controller
                    when {
                        g==null || p==null->Box(contentAlignment=Alignment.Center){CircularProgressIndicator()}
                        g.name.isEmpty()->Adopt(model.store)
                        else->App(model,g,p,prefs[still]==true,night)
                    }
                }
            }
        }
    }
    override fun onResume(){
        super.onResume()
        model.store.change { it }
    }
}

@Composable fun Heading(text:String)=Text(text,fontFamily=FontFamily.Monospace,
    fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)

@Composable fun Option(title:String,detail:String="",enabled:Boolean=true,action:()->Unit){
    FilledTonalButton(enabled=enabled,onClick=action,modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large){
        Column(Modifier.fillMaxWidth()){
            Text(title,fontWeight=FontWeight.Bold)
            if(detail.isNotEmpty())Text(detail,style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable private fun Adopt(store:Melody){
    var name by rememberSaveable {mutableStateOf("")}
    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement=Arrangement.spacedBy(18.dp)){
        Heading("♫ MelodyPet")
        Text("Your music. Their food. Your companion.")
        RoomArt(Game(),false,true)
        Heading("A little egg found you!")
        Text("Name your companion and share a welcome snack to help it hatch.")
        OutlinedTextField(name,{name=it.take(22)},singleLine=true,label={Text("Pet name")})
        Button(enabled=name.isNotBlank(),onClick={
            val now=System.currentTimeMillis()
            store.change{it.copy(name=name.trim(),born=now,lastCare=now)}
        }){Text("Adopt my egg")}
    }
}

@Composable fun App(vm:PlayerModel,g:Game,p:MediaController,reduced:Boolean,night:Boolean){
    val store=vm.store
    val songs by store.songs.collectAsState()
    val scanning by vm.busy.collectAsState()
    val context=LocalContext.current
    var page by rememberSaveable{mutableStateOf("Home")}
    var search by rememberSaveable{mutableStateOf("")}
    var list by rememberSaveable{mutableStateOf("")}
    var newList by rememberSaveable{mutableStateOf("")}
    var choosing by remember {mutableStateOf<Song?>(null)}
    var reaction by remember {mutableStateOf("")}
    var playing by remember {mutableStateOf(false)}
    var id by remember {mutableStateOf("")}
    val permission=if(Build.VERSION.SDK_INT>=33)"android.permission.READ_MEDIA_AUDIO" else "android.permission.READ_EXTERNAL_STORAGE"
    val grant=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it)vm.scan() else store.notice.value="Choose a folder for limited access."
    }
    val bookPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){it?.let(vm::importBook)}
    val books=remember(songs){songs.filter { it.book && !it.libri }}
    val shelf=remember(songs){songs.filter { it.libri }.groupBy { it.albumArtist }
        .mapValues { (_,rows)->rows.sortedBy { it.track } }}
    val catalog=vm.catalog
    val results by catalog.results.collectAsState()
    val status by catalog.status.collectAsState()
    val saving by catalog.saving.collectAsState()
    val refresh by catalog.refresh.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var edition by rememberSaveable { mutableStateOf("") }
    val chapters=shelf[edition].orEmpty()
    val offline=remember(chapters,refresh){chapters.count { it.localCopy(context.filesDir).exists() }}
    fun playChapters(index:Int){
        val chapter=chapters[index]
        p.shuffleModeEnabled=false
        p.repeatMode=androidx.media3.common.Player.REPEAT_MODE_OFF
        p.setMediaItems(chapters.map { it.item(context.filesDir) },index,g.bookmarks[chapter.id]?:0L)
        p.prepare()
        p.play()
        page="Playing"
    }
    val music=remember(songs){musicOnly(songs)}
    fun openBook(book:Song,start:Long){
        p.repeatMode=androidx.media3.common.Player.REPEAT_MODE_OFF
        p.setMediaItem(book.item(context.filesDir),start)
        p.prepare()
        p.play()
        page="Playing"
    }
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){it?.let(vm::scan)}
    LaunchedEffect(Unit){
        if(ContextCompat.checkSelfPermission(context,permission)==PackageManager.PERMISSION_GRANTED)vm.scan()
        while(true){
            playing=p.isPlaying
            id=p.currentMediaItem?.mediaId.orEmpty()
            delay(350)
        }
    }
    LaunchedEffect(reaction){if(reaction.isNotEmpty()){delay(2600);reaction=""}}
    fun care(index:Int){
        store.change {it.care(index)}
        reaction=when(index){-2->"Zzz…";-1->"Happy chirps!";else->"Yum! +${if(index>=4)30 else 10} XP"}
        page="Home"
    }
    fun favorite(key:String)=store.change{it.copy(favorites=it.favorites.toggle(key))}
    val byId=remember(songs){songs.associateBy {it.id}}
    val current=byId[id]
    var albumSearch by rememberSaveable { mutableStateOf("") }
    var selectedAlbum by rememberSaveable { mutableStateOf("") }
    val albums=remember(songs){albumsOf(songs)}
    val album=albums.find { it.key==selectedAlbum }
    fun playAlbum(record:Album,index:Int=0){
        p.shuffleModeEnabled=false
        p.repeatMode=androidx.media3.common.Player.REPEAT_MODE_OFF
        p.setMediaItems(record.tracks.map { it.item(context.filesDir) },index,0)
        p.prepare()
        p.play()
        selectedAlbum=record.key
        page="Playing"
    }
    BackHandler(page!="Home"){
        page=when(page){
            "Album"->"Albums"
            "Chapters","LibriVox"->"Audiobooks"
            "Albums","Audiobooks"->"Library"
            "Playing"->if(current?.book==true)"Audiobooks" else if(current?.albumKey==selectedAlbum)"Album" else "Home"
            else->"Home"
        }
    }
    choosing?.let { song->
        AlertDialog(onDismissRequest={choosing=null},title={Text("Add to playlist")},text={
            Column(Modifier.verticalScroll(rememberScrollState())){
                fun add(title:String){
                    store.change { it.copy(lists=it.lists+(title to (it.lists[title].orEmpty()+song.id).distinct())) }
                    newList=""
                    choosing=null
                }
                OutlinedTextField(newList,{newList=it},label={Text("New playlist")},singleLine=true)
                TextButton(enabled=newList.isNotBlank(),onClick={add(newList.trim())}){Text("Save and add")}
                g.lists.keys.forEach { Option(it){add(it)} }
            }
        },confirmButton={TextButton(onClick={choosing=null}){Text("Close")}})
    }
    Column(Modifier.safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Heading(if(page=="Home")"♫ MelodyPet" else page)}
            TextButton(onClick={page="Pantry"}){Text("Food  ${g.bag.sum()}")}
        }
        key(page){
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(16.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)){
                when(page){
                    "Home"->item {
                        Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                            Text("${g.name}  •  ${stages[g.stage]}  •  Lv ${g.level}",fontWeight=FontWeight.Bold)
                            RoomArt(g,playing,reduced,reaction=="Zzz…")
                            Text(reaction.ifEmpty {when{
                                g.stage==0->"Feed me to hatch!"
                                g.fullness<20->"A little snack?"
                                g.energy<20->"Time for a nap…"
                                playing->"♪ Dancing to your music"
                                else->"Every minute of music grows a snack."
                            }})
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Button(onClick={page="Pantry"},Modifier.weight(1f)){Text("Feed")}
                                FilledTonalButton(onClick={care(-1)},Modifier.weight(1f)){Text("Pet")}
                                FilledTonalButton(onClick={care(-2)},Modifier.weight(1f)){Text("Nap")}
                            }
                            for((label,value) in listOf("Fullness" to g.fullness,"Happiness" to g.joy,
                                "Energy" to g.energy,"Affection" to g.bond)){
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(label,Modifier.weight(1f))
                                    LinearProgressIndicator(progress={value/100f},Modifier.weight(1.5f))
                                    Text("  $value")
                                }
                            }
                            Text("${g.xp} XP  •  ${60-g.total.ms/1000%60}s to next snack")
                            if(g.stage<4)Text(listOf("Baby • 10 XP and 1 affection",
                                "Juvenile • 60 XP, 10 affection, 5 min",
                                "Adult • 200 XP, 35 affection, 1 hour",
                                "Legendary • 500 XP, 80 affection, 10 hours")[g.stage],
                                style=MaterialTheme.typography.bodyMedium)
                            Option("Customize room & pet"){page="Studio"}
                            Option("Pet collection"){page="Collection"}
                        }
                    }
                    "Pantry"->{
                        item{Text("One snack per minute. Complete 10 different songs for a special treat.")}
                        items(foods.size){i->Option("${foods[i]}  × ${g.bag[i]}",
                            if(i>=4)"+30 XP • extra affection and joy" else "+10 XP • +30 fullness",g.bag[i]>0){care(i)}}
                    }
                    "LibriVox"->{
                        item{
                            Text("Search LibriVox by the first words of a title. Searches go to LibriVox. Audio comes from Internet Archive.")
                            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,
                                label={Text("Title starts with")})
                            Button(enabled=query.isNotBlank() && status.isEmpty(),onClick={catalog.search(query)}){
                                Text(status.ifEmpty { "Search" })
                            }
                        }
                        items(results){rows->
                            val book=rows.first()
                            val saved=book.albumArtist in shelf
                            Option(book.album,"${book.artist} • ${rows.size} chapters • Edition ${book.albumArtist.drop(3)} • "+
                                if(saved)"Open" else "Add to shelf"){
                                if(saved){edition=book.albumArtist;page="Chapters"}
                                else catalog.add(rows)
                            }
                        }
                    }
                    "Chapters"->if(chapters.isNotEmpty()){
                        val resume=g.resumeChapter(chapters)
                        item{
                            Heading(chapters.first().album)
                            Text("${chapters.first().artist} • LibriVox")
                            Text("$offline of ${chapters.size} chapters offline. Unsaved chapters stream over the internet.")
                            Button(onClick={playChapters(resume)}){
                                Text(if(resume>0 || chapters[resume].id in g.bookmarks)"Resume chapter ${resume+1}" else "Play book")
                            }
                            if(saving.isNotEmpty())TextButton(onClick={catalog.cancel()}){Text("$saving • Cancel")}
                            else if(offline<chapters.size)TextButton(onClick={catalog.download(chapters)}){Text("Download for offline listening")}
                        }
                        itemsIndexed(chapters){index,chapter->
                            Option("${index+1}. ${chapter.title}",g.bookmarks[chapter.id]?.let { "Resume at "+time(it) }.orEmpty()){
                                playChapters(index)
                            }
                        }
                    }
                    "Audiobooks"->{
                        item{Option("LibriVox","Find free audiobooks online"){page="LibriVox"}}
                        items(shelf.values.toList()){rows->
                            Option(rows.first().album,"LibriVox • ${rows.first().artist} • ${rows.size} chapters"){
                                edition=rows.first().albumArtist
                                page="Chapters"
                            }
                        }
                        item{
                            Column{
                                Text("Listen to DRM-free M4B books and earn one snack per minute. Your place is saved automatically.")
                                Button(onClick={bookPicker.launch(arrayOf("*/*"))}){Text("Add M4B file")}
                                TextButton(enabled=!scanning,onClick={folder.launch(null)}){Text("Choose folder")}
                                if(scanning)LinearProgressIndicator()
                            }
                        }
                        items(books,key={it.id}){book->
                            val start=g.bookmarks[book.id]?:0L
                            Column{
                                Option(book.title,book.artist+" • "+if(start>0)"Resume at ${time(start)}" else "Play"){
                                    if(id==book.id && p.playbackState!=androidx.media3.common.Player.STATE_ENDED){
                                        p.play()
                                        page="Playing"
                                    }else openBook(book,start)
                                }
                                if(start>0)TextButton(onClick={openBook(book,0)}){Text("Start over")}
                            }
                        }
                    }
                    "Albums"->{
                        item {
                            OutlinedTextField(albumSearch,{albumSearch=it},Modifier.fillMaxWidth(),
                                singleLine=true,label={Text("Album, artist or song")})
                        }
                        val results=albums.filter { it.matches(albumSearch) }
                        if(results.isEmpty())item{
                            Text(if(scanning)"Scanning music…" else if(albums.isEmpty())
                                "Scan your library or choose a folder. Albums need an album title tag."
                                else "No matching albums.")
                        }
                        items(results,key={it.key}){record->
                            Option(record.title,"${record.artist} • ${record.tracks.size} tracks"){
                                selectedAlbum=record.key
                                page="Album"
                            }
                        }
                    }
                    "Album"->{
                        item{TextButton(onClick={page="Albums"}){Text("‹ All albums")}}
                        if(album!=null){
                            item{
                                Heading(album.title)
                                Text(album.artist)
                                Button(onClick={playAlbum(album)},modifier=Modifier.fillMaxWidth()){
                                    Text("Play album • ${album.tracks.size} tracks")
                                }
                            }
                            itemsIndexed(album.tracks,key={_,song->song.id}){index,song->
                                val number=if(song.track>0)"${song.track}. " else ""
                                val disc=if(song.disc>0)"Disc ${song.disc} • " else ""
                                Option(number+song.title,disc+song.artist){playAlbum(album,index)}
                            }
                        }
                    }
                    "Library","Playlists"->{
                        item{
                            Column {
                                if(page=="Library"){
                                    Option("Audiobooks","${books.size+shelf.size} books • LibriVox and M4B"){page="Audiobooks"}
                                    Option("Albums","${albums.size} albums • Browse and play in order"){page="Albums"}
                                    Row {
                                        TextButton(enabled=!scanning,onClick={grant.launch(permission)}){Text("Scan device")}
                                        TextButton(enabled=!scanning,onClick={folder.launch(null)}){Text("Choose folder")}
                                    }
                                    if(scanning) LinearProgressIndicator()
                                    Text("${music.size} tracks • Tap + to create a playlist")
                                }else{
                                    Row(Modifier.horizontalScroll(rememberScrollState())){
                                        (listOf("")+g.lists.keys).forEach { key->
                                            FilterChip(list==key,{list=key},{Text(key.ifEmpty{"♥ Favorites"})})
                                        }
                                    }
                                    if(list!="")TextButton(onClick={
                                        val old=list
                                        store.change { it.copy(lists=it.lists-old) }
                                        list=""
                                    }){Text("Remove playlist")}
                                    else Text("Use + beside any track to create a playlist.")
                                }
                                OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,
                                    label={Text("Song, artist or album")})
                            }
                        }
                        val queue=(if(page=="Library")music else if(list=="")g.favorites.mapNotNull(byId::get)
                            else g.lists[list].orEmpty().mapNotNull(byId::get)).filter{
                            "${it.title} ${it.album} ${it.artist}".contains(search,true)}
                        itemsIndexed(queue,key={_,s->s.id}){i,s->
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f).clickable{
                                    p.setMediaItems(queue.map{it.item(context.filesDir)},i,0)
                                    p.prepare()
                                    p.play()
                                    page="Playing"
                                }.padding(vertical=8.dp)){
                                    Text(s.title,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                                    Text("${s.artist} • ${s.album}",style=MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick={favorite(s.id)}){
                                    Icon(if(s.id in g.favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Toggle favorite")
                                }
                                if(page=="Playlists" && list!=""){
                                    val key=list
                                    IconButton(onClick={store.change{it.copy(lists=it.lists+(key to (it.lists[key].orEmpty()-s.id)))}}){
                                        Icon(Icons.Default.Close,"Remove track")
                                    }
                                }else IconButton(onClick={choosing=s}){Icon(Icons.Default.Add,"Add to playlist")}
                            }
                        }
                    }
                    "Playing"->item{ if(current!=null){
                        NowPlaying(current,p,g,reduced,id in g.favorites){favorite(id)}
                        current.albumKey?.let { key->
                            Option("View album",current.album){selectedAlbum=key;page="Album"}
                        }
                    }
                        else Option("Choose music"){page="Library"} }
                    "More"->items(listOf("Playlists","Stats","Achievements","Studio","Collection","Settings")){
                        Option(it){page=it}
                    }
                    "Settings"->item{
                        Option("Dark theme • ${if(night)"On" else "Off"}"){vm.toggle(dark,night)}
                        Option("Reduce motion • ${if(reduced)"On" else "Off"}"){vm.toggle(still,reduced)}
                        Text("Text follows Android’s font size. Your library and game stay on this device.")
                    }
                    "Stats"->item{Stats(g,byId)}
                    "Achievements"->itemsIndexed(g.badges().toList()){index,(title,won)->
                        Column {
                            Text(if(won)"★  $title" else "☆  $title",fontWeight=FontWeight.Bold)
                            Text(listOf("Feed your pet once","Listen for one hour",
                                "Finish every track on an album (2+ tracks)",
                                "Complete the same track 10 times","Earn 1,000 food",
                                "Reach 100 affection","Reach Legendary","Listen for 100 hours")[index])
                        }
                    }
                    "Collection"->{
                        item{Text("Your companions share a name, care, and progress.")}
                        items(species.size){i->Option(species[i],if(i==g.pet)"Active" else "Stage • ${stages[i]}",
                            g.stage>=i){store.change{it.copy(pet=i)};page="Home"}}
                    }
                    "Studio"->{
                        item{RoomArt(g,playing,reduced)}
                        items(styles.size){i->
                            val unlocked=when(i){8->g.total.ms>=1800000;9->g.total.used>0;else->g.level>=i/2+1}
                            Option(styles[i],if(i in g.decor)"Equipped" else when(i){
                                8->"30 minutes";9->"First Bite";else->"Level ${i/2+1}"},unlocked){
                                store.change{it.copy(decor=it.decor.toggle(i)-when(i){0->1;1->0;else->-1})}
                            }
                        }
                    }
                }
            }
        }
        Surface(color=MaterialTheme.colorScheme.secondaryContainer){
            Row(Modifier.fillMaxWidth().padding(start=16.dp),verticalAlignment=Alignment.CenterVertically){
                Text(current?.title?:"Choose local music",Modifier.weight(1f).clickable{
                    page=if(current==null)"Library" else "Playing"
                }.padding(vertical=14.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                TextButton(onClick={if(current==null)page="Library" else p.togglePlayback()}){Text(if(playing)"Pause" else "Play")}
                TextButton(enabled=p.hasNextMediaItem(),onClick={p.seekToNextMediaItem()}){Text("Next")}
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            listOf("Home","Library","Playing","More").forEach{tab->
                TextButton(onClick={page=tab},contentPadding=PaddingValues(4.dp)){Text(tab,fontWeight=if(page==tab)FontWeight.Bold else FontWeight.Normal)}
            }
        }
    }
}
fun <T> Set<T>.toggle(key:T)=if(key in this)this-key else this+key
