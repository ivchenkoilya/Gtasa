package life.grove

import android.content.*
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.media.*
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class Item(val title:Int,val resource:Int=0){
    SELECT(R.string.menu_audio,R.raw.select_fx), BACK(R.string.back_audio,R.raw.back_fx),
    TAP(R.string.tap_audio,R.raw.tap_fx), IN(R.string.plug_audio,R.raw.plug_fx),
    OUT(R.string.unplug_audio,R.raw.unplug_fx), TONE(R.string.phone_audio,R.raw.westbound),
    TYPE(R.string.font_file), HERO(R.string.sprite_file);
    fun file(ctx:Context)=File(ctx.filesDir,"personal_"+name)
    fun uri(ctx:Context):Uri=if(file(ctx).exists())Uri.fromFile(file(ctx))
        else Uri.parse("android.resource://"+ctx.packageName+"/"+resource)
}

class Sounds(private val ctx:Context){
    private val manager=ctx.getSystemService(AudioManager::class.java)
    private val pool=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids=ConcurrentHashMap<Item,Int>()
    fun load(){
        for(item in Item.entries.take(5)){
            val custom=item.file(ctx)
            ids[item]=if(custom.exists())pool.load(custom.path,1) else pool.load(ctx,item.resource,1)
        }
    }
    fun play(item:Item){
        val id=ids[item] ?: return
        if(manager.mode==AudioManager.MODE_NORMAL && manager.ringerMode==AudioManager.RINGER_MODE_NORMAL && !manager.isMusicActive)
            pool.play(id,.36f,.36f,1,0,1f)
    }
    fun close()=pool.release()
}
val Fx=staticCompositionLocalOf<Sounds?>{null}
class Personal {
    var revision by mutableIntStateOf(0)
    var visual by mutableIntStateOf(0)
    fun bump(item:Item){
        if(item==Item.HERO || item==Item.TYPE)visual++ else revision++
    }
}
val FilesLocal=staticCompositionLocalOf{Personal()}

@Composable
fun LocalStyle(o:Options,content:@Composable ()->Unit){
    val ctx=LocalContext.current.applicationContext
    val custom=remember{Personal()}
    val fx=remember(o.effects,custom.revision){if(o.effects)Sounds(ctx) else null}
    LaunchedEffect(fx){fx?.load()}
    DisposableEffect(fx){ onDispose{fx?.close()} }
    val family by produceState<FontFamily?>(null,custom.visual){
        value=withContext(Dispatchers.IO){
            val file=Item.TYPE.file(ctx)
            if(file.exists())runCatching{FontFamily(Typeface.createFromFile(file))}.getOrNull() else null
        }
    }
    val atlas=rememberTray()
    CompositionLocalProvider(Fx provides fx,FilesLocal provides custom,Prefs provides o,
        PersonalFont provides family,Tray provides atlas,content=content)
}

private fun importFile(ctx:Context,item:Item,uri:Uri) {
    val tmp=File.createTempFile("personal",".tmp",ctx.cacheDir)
    try{
        ctx.contentResolver.openInputStream(uri)!!.use {input->
            tmp.outputStream().use{output->
                val buf=ByteArray(32768)
                var total=0
                while(true){
                    val n=input.read(buf)
                    if(n<0)break
                    total+=n
                    require(total<=16*1024*1024)
                    output.write(buf,0,n)
                }
            }
        }
        when(item){
            Item.TYPE -> require(Typeface.Builder(tmp).build()!=null)
            Item.HERO -> {
                val options=BitmapFactory.Options().also{it.inJustDecodeBounds=true}
                BitmapFactory.decodeFile(tmp.path,options)
                require(options.outWidth==2304 && options.outHeight==3136)
                val bmp=requireNotNull(BitmapFactory.decodeFile(tmp.path))
                require(bmp.hasAlpha())
                bmp.recycle()
            }
            else -> {
                val m=MediaMetadataRetriever()
                try{
                    m.setDataSource(tmp.path)
                    require(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
                    require(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() in
                        1L..(if(item==Item.TONE)600000L else 5000L))
                    require(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.startsWith("audio/")==true)
                } finally{m.release()}
            }
        }
        check(tmp.renameTo(item.file(ctx)))
    }finally{tmp.delete()}
}

// This writes a new public copy. Never overwrite a ringtone owned by another app.
private fun installTone(ctx:Context){
    check(Settings.System.canWrite(ctx))
    val r=ctx.contentResolver
    val audio=Item.TONE.uri(ctx)
    val mime=if(audio.scheme=="file"){
        val meta=MediaMetadataRetriever()
        try{
            meta.setDataSource(audio.path!!)
            requireNotNull(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
        }finally{meta.release()}
    } else "audio/ogg"
    val ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "ogg"
    val info=ContentValues().apply{
        put(MediaStore.Audio.Media.DISPLAY_NAME,"Grove Street - Westbound."+ext)
        put(MediaStore.Audio.Media.TITLE,"Grove Street - Westbound")
        put(MediaStore.Audio.Media.MIME_TYPE,mime)
        put(MediaStore.Audio.Media.RELATIVE_PATH,Environment.DIRECTORY_RINGTONES+"/Grove Street")
        put(MediaStore.Audio.Media.IS_RINGTONE,true)
        put(MediaStore.Audio.Media.IS_MUSIC,false)
        put(MediaStore.Audio.Media.IS_PENDING,1)
    }
    val uri=requireNotNull(r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,info))
    try {
        r.openInputStream(audio)!!.use{input->r.openOutputStream(uri)!!.use{input.copyTo(it)}}
        check(r.update(uri,ContentValues().apply{put(MediaStore.Audio.Media.IS_PENDING,0)},null,null)>0)
        RingtoneManager.setActualDefaultRingtoneUri(ctx,RingtoneManager.TYPE_RINGTONE,uri)
    } catch (e:Exception){
        runCatching{r.delete(uri,null,null)}
        throw e
    }
    check(RingtoneManager.getActualDefaultRingtoneUri(ctx,RingtoneManager.TYPE_RINGTONE)?.lastPathSegment==uri.lastPathSegment)
}

@Composable
fun SoundSettings(vm:HomeModel,o:Options){
    val ctx=LocalContext.current.applicationContext
    val files=FilesLocal.current
    val jobs=rememberCoroutineScope()
    var target by rememberSaveable{mutableStateOf(Item.TONE)}
    var playing by remember{mutableStateOf<MediaPlayer?>(null)}
    var confirm by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var item by remember{mutableStateOf<Item?>(null)}
    fun stop(){playing?.release();playing=null}
    DisposableEffect(Unit){onDispose{stop()}}
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE){stop()}
    fun preview(selected:Item){
        if(playing!=null){stop();return}
        val m=MediaPlayer()
        try {
            playing=m
            m.setOnCompletionListener{if(playing===it)stop()}
            m.setOnErrorListener{p,_,_->if(playing===p){stop();vm.error(R.string.bad_file)};true}
            m.setOnPreparedListener{if(playing===it)it.start()}
            m.setDataSource(ctx,selected.uri(ctx))
            m.prepareAsync()
        }catch(_:Exception){stop();vm.error(R.string.bad_file)}
    }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            val selected=target
            busy=true
            jobs.launch{
                try{
                    withContext(Dispatchers.IO){importFile(ctx,selected,uri)}
                    files.bump(selected)
                    vm.error(R.string.imported)
                }catch(_:Exception){vm.error(R.string.bad_file)}
                finally{busy=false}
            }
        }
    }
    Toggle(R.string.sound,o.effects){v->vm.change{it.copy(effects=v)}}
    Action(if(playing!=null)R.string.stop else R.string.listen){preview(Item.TONE)}
    MainButton(R.string.install){stop();confirm=true}
    Action(R.string.system_audio){vm.intent(ctx,Intent(Settings.ACTION_SOUND_SETTINGS))}
    if(confirm)GroveDialog(R.string.install,{confirm=false}){
        Text(stringResource(R.string.confirm_tone))
        MainButton(R.string.install){
            confirm=false
            if(!Settings.System.canWrite(ctx)){
                vm.intent(ctx,Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+ctx.packageName)))
            }else if(!busy){
                busy=true
                jobs.launch{
                    try{ withContext(Dispatchers.IO){installTone(ctx)};vm.error(R.string.applied) }
                    catch(_:Exception){vm.error(R.string.tone_fail)}
                    finally{busy=false}
                }
            }
        }
        Action(R.string.cancel){confirm=false}
    }
    Action(R.string.imports){stop();item=Item.SELECT}
    if(item!=null)GroveDialog(R.string.imports,{stop();item=null}){
        Text(stringResource(R.string.import_hint),fontSize=14.sp,color=Soft)
        val rev=files.revision+files.visual
        Item.entries.forEach{asset->
            val present=remember(rev,asset){asset.file(ctx).exists()}
            Action(asset.title){item=asset}
            if(item==asset){
                if(!busy){
                    MainButton(R.string.pick){
                        stop()
                        target=asset
                        open.launch(when(asset){
                            Item.TYPE->arrayOf("*/*")
                            Item.HERO->arrayOf("image/png","image/webp")
                            else->arrayOf("audio/*")
                        })
                    }
                    if(asset.resource!=0)Action(if(playing==null)R.string.play_file else R.string.stop){preview(asset)}
                    if(present)Action(R.string.revert){stop();if(asset.file(ctx).delete())files.bump(asset)}
                }else LinearProgressIndicator()
            }
        }
        Action(R.string.close){stop();item=null}
    }
}
