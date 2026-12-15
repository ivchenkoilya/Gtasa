package life.grove

import android.app.Application
import android.content.*
import android.content.pm.*
import android.graphics.Bitmap
import android.os.Process
import android.os.UserHandle
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import life.grove.engine.Snapshot
import java.io.IOException
import java.text.Collator
import javax.inject.Inject
import javax.inject.Singleton

@HiltAndroidApp class GroveApp : Application()
private val Context.dataStore by preferencesDataStore("grove")
const val PAGE_SIZE = 8
const val DOCK = 2 * PAGE_SIZE
const val SLOTS = DOCK + 4

data class Options(
    val language:String="", val character:Boolean=true, val hud:Boolean=true,
    val labels:Boolean=true, val saver:Boolean=false, val size:Int=1, val speed:Int=1,
    val weather:Boolean=false,val contacts:Boolean=false,val autoJump:Boolean=false,
    val effects:Boolean=true, val retro:Boolean=true,
    val names:Map<String,String> = emptyMap(),val custom:Map<String,Int> = emptyMap(),
    val icons:Int=1, val intro:Boolean=true, val pins:List<String>?=null, val ignored:Set<String> = emptySet()
)
data class Saved(val options: Options, val snapshot: Snapshot)
@Singleton class HomeStorage @Inject constructor(@ApplicationContext private val context: Context) {
    private val store=context.dataStore
    private val language=stringPreferencesKey("language")
    private val slots=stringPreferencesKey("slots")
    private val ignored=stringSetPreferencesKey("ignore")
    private val last=longPreferencesKey("last")
    private val energy=intPreferencesKey("energy")
    private val x=floatPreferencesKey("position")
    suspend fun load():Saved {
        val p=store.data.first()
        fun flag(name:String,default:Boolean=true)=p[booleanPreferencesKey(name)] ?: default
        fun index(name:String)=(p[intPreferencesKey(name)] ?: 1).coerceIn(0,2)
        return Saved(
            Options(p[language].orEmpty(),flag("ray"),flag("hud"),flag("labels"),flag("save",false),
                index("size"),index("speed"),flag("weather",false),flag("contacts",false),flag("jump",false),
                flag("effects"),flag("retro"),
                p[stringSetPreferencesKey("names")].orEmpty().associate{it.substringBefore('|') to it.substringAfter('|')},
                p[stringSetPreferencesKey("custom")].orEmpty().associate{it.substringBefore('|') to it.substringAfter('|').toInt()},
                index("icons"),flag("intro"),
                p[slots]?.split('|')?.takeIf{it.size==SLOTS},p[ignored].orEmpty()),
            Snapshot(p[x] ?: .48f,p[energy] ?: 76,p[last] ?: 0L)
        )
    }
    suspend fun save(o:Options) {
        store.edit { p->
            p[language]=o.language
            p[booleanPreferencesKey("weather")]=o.weather
            p[booleanPreferencesKey("contacts")]=o.contacts
            p[booleanPreferencesKey("jump")]=o.autoJump
            p[booleanPreferencesKey("effects")]=o.effects
            p[booleanPreferencesKey("retro")]=o.retro
            p[stringSetPreferencesKey("names")]=o.names.map{it.key+"|"+it.value}.toSet()
            p[stringSetPreferencesKey("custom")]=o.custom.map{it.key+"|"+it.value}.toSet()
            p[booleanPreferencesKey("ray")]=o.character
            p[booleanPreferencesKey("hud")]=o.hud
            p[booleanPreferencesKey("labels")]=o.labels
            p[booleanPreferencesKey("intro")]=o.intro
            p[booleanPreferencesKey("save")]=o.saver
            p[intPreferencesKey("size")]=o.size
            p[intPreferencesKey("speed")]=o.speed
            p[intPreferencesKey("icons")]=o.icons
            p[ignored]=o.ignored
            if(o.pins!=null)p[slots]=o.pins.joinToString("|") else p.remove(slots)
        }
    }
    suspend fun save(s:Snapshot) { store.edit { it[last]=s.saved;it[energy]=s.energy;it[x]=s.fraction } }
}
data class Entry(val key:String,val title:String,val info:LauncherActivityInfo)
@Singleton class Catalog @Inject constructor(@ApplicationContext private val context:Context) {
    private val launcher=context.getSystemService(LauncherApps::class.java)
    private val user=Process.myUserHandle()
    private val cache=object:LruCache<String,Bitmap>(8192) {
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount/1024+1
    }
    @Suppress("DEPRECATION")
    suspend fun list():List<Entry> = withContext(Dispatchers.IO) {
        // Exclude synthetic details entries returned by LauncherApps for packages without a launcher.
        val entries=context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
            .map { ComponentName(it.activityInfo.packageName,it.activityInfo.name) }.toSet()
        val collator=Collator.getInstance()
        launcher.getActivityList(null,user)
            .filter { it.componentName.packageName!=context.packageName && it.componentName in entries }
            .distinctBy {it.componentName}
            .map {Entry(it.componentName.flattenToString(),it.label.toString(),it)}
            .sortedWith { a,b->collator.compare(a.title,b.title) }
    }
    fun watch(change:()->Unit):()->Unit {
        val cb=object:LauncherApps.Callback(){
            override fun onPackageAdded(packageName:String,user:UserHandle)=change()
            override fun onPackageRemoved(packageName:String,user:UserHandle)=change()
            override fun onPackageChanged(packageName:String,user:UserHandle)=change()
            override fun onPackagesAvailable(packageNames:Array<out String>,user:UserHandle,replacing:Boolean)=change()
            override fun onPackagesUnavailable(packageNames:Array<out String>,user:UserHandle,replacing:Boolean)=change()
        }
        launcher.registerCallback(cb)
        return { launcher.unregisterCallback(cb) }
    }
    fun clearCache() = cache.evictAll()
    suspend fun icon(e:Entry):Bitmap = withContext(Dispatchers.IO){
        cache.get(e.key) ?: run {
            val drawable=try { e.info.getBadgedIcon(context.resources.displayMetrics.densityDpi) }
                catch (_:RuntimeException){context.packageManager.defaultActivityIcon}
            printIcon(drawable.toBitmap(96,96,Bitmap.Config.ARGB_8888),e.key).also{cache.put(e.key,it)}
        }
    }
    fun launch(e:Entry) = launcher.startMainActivity(e.info.componentName,user,null,null)
    fun details(e:Entry) = launcher.startAppDetailsActivity(e.info.componentName,user,null,null)
}
data class HomeState(val options:Options=Options(),val apps:List<Entry> = emptyList(),
                     val snapshot:Snapshot=Snapshot(),val ready:Boolean=false,val error:Int?=null)
@HiltViewModel
class HomeModel @Inject constructor(private val storage:HomeStorage,private val catalog:Catalog):ViewModel(){
    private val state=MutableStateFlow(HomeState())
    val ui=state.asStateFlow()
    private var reload:Job?=null
    private var started=false
    private var stopWatching:(()->Unit)?=null
    init {
        viewModelScope.launch {
            val data=try {storage.load()} catch (_:IOException){error(R.string.save_error);Saved(Options(),Snapshot())}
            state.update {it.copy(options=data.options,snapshot=data.snapshot)}
            started=true
            stopWatching=runCatching {catalog.watch {viewModelScope.launch { catalog.clearCache(); refresh() }}}.getOrNull()
            refresh()
        }
    }
    fun refresh() {
        if(!started)return
        reload?.cancel()
        reload=viewModelScope.launch {
            try {
                val apps=catalog.list()
                if(state.value.options.pins==null && apps.isNotEmpty()) change{it.copy(pins=suggested(apps))}
                state.update {it.copy(apps=apps,ready=true)}
            } catch(e:CancellationException){throw e}
            catch(_:RuntimeException){state.update{it.copy(error=R.string.apps_error,ready=true)}}
        }
    }
    private fun suggested(apps:List<Entry>):List<String>{
        val available=apps.toMutableList()
        val order=mutableListOf<String>()
        val patterns=listOf("dialer|incallui","messag|mms|telegram","chrome|browser|sbrowser","camera")
        for (regex in patterns) {
            val pick=available.firstOrNull{Regex(regex,RegexOption.IGNORE_CASE).containsMatchIn(it.key)}
            order+=pick?.key.orEmpty()
            if(pick!=null)available.remove(pick)
        }
        for(i in order.indices)if(order[i].isEmpty() && available.isNotEmpty())order[i]=available.removeAt(0).key
        val top=listOf("settings","gallery|photos","calendar","clock","music|spotify","mail","map","calculator")
        val priority=available.sortedBy {app->top.indexOfFirst { Regex(it,RegexOption.IGNORE_CASE).containsMatchIn(app.key) }.let{if(it<0)99 else it} }
        return List(DOCK){priority.getOrNull(it)?.key.orEmpty()}+order
    }
    fun reset(){ change{Options(intro=false,language=it.language,pins=suggested(state.value.apps))} }
    fun change(edit:(Options)->Options) {
        val result=edit(state.value.options)
        state.update {it.copy(options=result)}
        viewModelScope.launch {try {storage.save(result)}catch(_:IOException){error(R.string.save_error)}}
    }
    fun store(s:Snapshot) {
        state.update {it.copy(snapshot=s)}
        viewModelScope.launch {try{storage.save(s)}catch(_:IOException){error(R.string.save_error)}}
    }
    fun put(slot:Int,key:String) = change { o->
        val pins=(o.pins ?: List(SLOTS){""}).toMutableList()
        val previous=pins.indexOf(key)
        if(previous>=0 && key.isNotEmpty())pins[previous]=pins[slot]
        pins[slot]=key
        o.copy(pins=pins)
    }
    suspend fun icon(e:Entry)=catalog.icon(e)
    fun open(e:Entry,details:Boolean=false) {
        try { if(details)catalog.details(e) else catalog.launch(e) }
        catch(_:RuntimeException){error(R.string.launch_error);refresh()}
    }
    fun error(id:Int?) {state.update{it.copy(error=id)}}
    override fun onCleared(){stopWatching?.invoke()}
}
