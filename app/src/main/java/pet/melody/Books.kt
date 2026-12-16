package pet.melody

fun isM4b(name:String?) = name?.endsWith(".m4b",ignoreCase=true)==true

fun Game.checkpoint(id:String,position:Long,ended:Boolean):Game =
    copy(bookmarks=if(ended || position<=0) bookmarks-id else bookmarks+(id to position))

fun musicOnly(songs:List<Song>)=songs.filterNot { it.book }
