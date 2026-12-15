package life.grove

import android.Manifest.permission.*
import android.annotation.SuppressLint
import android.content.*
import android.content.pm.PackageManager
import android.hardware.camera2.*
import android.location.*
import android.net.Uri
import android.os.CancellationSignal
import android.provider.*
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.*
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

fun HomeModel.intent(ctx:Context,i:Intent){
    try{ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
    catch(_:RuntimeException){error(R.string.launch_error)}
}
fun Context.allowed(p:String)=checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED

@Composable
fun permission(vm:HomeModel,p:String,granted:()->Unit):()->Unit {
    val ctx=LocalContext.current
    val current by rememberUpdatedState(granted)
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it)current() else vm.error(R.string.denied)
    }
    return {if(ctx.allowed(p))current() else ask.launch(p)}
}

private data class Forecast(val place:String,val temp:Int?,val weather:Int?,val at:Long)
data class LocalWeather(val title:String,val line:String,val refresh:()->Unit)
val Weather=compositionLocalOf<LocalWeather>{error("Missing weather owner")}

@SuppressLint("MissingPermission")
private suspend fun locate(ctx:Context):Location? {
    val loc=ctx.getSystemService(LocationManager::class.java)
    if(!loc.isLocationEnabled || !ctx.allowed(ACCESS_COARSE_LOCATION))return null
    val sources=loc.getProviders(true)
    val cached=sources.mapNotNull{runCatching{loc.getLastKnownLocation(it)}.getOrNull()}
        .maxByOrNull{it.elapsedRealtimeNanos}
    if(cached!=null && SystemClock.elapsedRealtimeNanos()-cached.elapsedRealtimeNanos in 0..300_000_000_000L)return cached
    for(provider in listOf("fused",LocationManager.NETWORK_PROVIDER)){
        if(provider !in sources)continue
        val point=withTimeoutOrNull(5500){
            suspendCancellableCoroutine<Location?>{cont->
                val signal=CancellationSignal()
                cont.invokeOnCancellation{signal.cancel()}
                try{loc.getCurrentLocation(provider,signal,ctx.mainExecutor){if(cont.isActive)cont.resume(it)}}
                catch(_:RuntimeException){if(cont.isActive)cont.resume(null)}
            }
        }
        if(point!=null)return point
    }
    return null
}

private fun condition(code:Int)=when(code){
    0->R.string.clear_sky
    1,2->R.string.partial
    3->R.string.cloudy
    45,48->R.string.fog
    in 51..67,in 80..82->R.string.rain
    in 71..77,85,86->R.string.snow
    in 95..99->R.string.storm
    else->R.string.other_weather
}

@Suppress("DEPRECATION")
private suspend fun query(ctx:Context,locale:Locale):Forecast? = withContext(Dispatchers.IO){
    val point=locate(ctx) ?: return@withContext null
    fun round(d:Double)=String.format(Locale.US,"%.2f",d)
    val lat=round(point.latitude)
    val lon=round(point.longitude)
    ensureActive()
    val address=async{
        runCatching{
            val a=Geocoder(ctx,locale).getFromLocation(lat.toDouble(),lon.toDouble(),1)?.firstOrNull()
            a?.locality ?: a?.subAdminArea ?: a?.adminArea
        }.getOrNull() ?: "$lat, $lon"
    }
    val result=runCatching{
        val link="https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"
        val con=URL(link).openConnection() as HttpURLConnection
        try{
            con.connectTimeout=6000;con.readTimeout=6000
            con.instanceFollowRedirects=false
            val obj=con.inputStream.bufferedReader().use{JSONObject(it.readText())}.getJSONObject("current")
            obj.getDouble("temperature_2m").roundToInt() to condition(obj.getInt("weather_code"))
        } finally{con.disconnect()}
    }.getOrNull()
    Forecast(address.await(),result?.first,result?.second,SystemClock.elapsedRealtime())
}

@Composable
fun weatherState(vm:HomeModel,o:Options,visible:Boolean):LocalWeather{
    val ctx=LocalContext.current.applicationContext
    val locale=LocalConfiguration.current.locales[0]
    var ask by remember{mutableStateOf(false)}
    var count by remember{mutableIntStateOf(0)}
    val enabled=o.weather && ctx.allowed(ACCESS_COARSE_LOCATION)
    var forecast by remember(enabled,locale){mutableStateOf<Forecast?>(null)}
    var busy by remember{mutableStateOf(false)}
    val grant=permission(vm,ACCESS_COARSE_LOCATION){vm.change{it.copy(weather=true,hud=true)};count++}
    LaunchedEffect(visible,enabled,count,locale){
        if(!visible || !enabled)return@LaunchedEffect
        while(isActive){
            val cached=forecast
            val wait=if(cached==null)0 else cached.at+ (if(cached.temp==null)120000L else 900000L)-SystemClock.elapsedRealtime()
            if(wait>0)delay(wait)
            if(!ctx.allowed(ACCESS_COARSE_LOCATION))break
            busy=true
            try{forecast=query(ctx,locale)}
            catch(e:CancellationException){throw e}
            catch(_:Exception){forecast=null}
            finally{busy=false}
            if(forecast==null)delay(120000L)
        }
    }
    if(ask)GroveDialog(R.string.location,{ask=false}){
        Text(stringResource(R.string.share))
        MainButton(R.string.enable){ask=false;grant()}
        Action(R.string.cancel){ask=false}
    }
    val f=forecast
    val title=f?.place ?: stringResource(if(!enabled)R.string.location else if(busy)R.string.locating else R.string.unavailable)
    val line=when{
        f?.temp!=null && f.weather!=null -> stringResource(R.string.forecast,f.temp,stringResource(f.weather))
        !enabled->stringResource(R.string.activate)
        busy->stringResource(R.string.updating)
        else -> stringResource(R.string.retry)
    }
    return LocalWeather(title,line){
        if(!enabled)ask=true else if(!busy){forecast=null;count++}
    }
}

@Composable
fun LocationAndPeople(vm:HomeModel,o:Options){
    val ctx=LocalContext.current
    val request=permission(vm,READ_CONTACTS){vm.change{it.copy(contacts=true)}}
    val weather=Weather.current
    Toggle(R.string.location,o.weather && ctx.allowed(ACCESS_COARSE_LOCATION)){v->
        if(v)weather.refresh() else vm.change{it.copy(weather=false)}
    }
    Text(stringResource(R.string.share),color=Soft,fontSize=13.sp)
    Action(R.string.location_settings){vm.intent(ctx,Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))}
    Toggle(R.string.people,o.contacts && ctx.allowed(READ_CONTACTS)){v->
        if(v)request() else vm.change{it.copy(contacts=false)}
    }
    Text(stringResource(R.string.people_hint),color=Soft,fontSize=13.sp)
    Action(R.string.permissions){vm.intent(ctx,Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+ctx.packageName)))}
}

@Composable
fun People(vm:HomeModel,q:String){
    val ctx=LocalContext.current.applicationContext
    if(!Prefs.current.contacts || !ctx.allowed(READ_CONTACTS) || q.length<2)return
    val matches by produceState<List<Pair<Long,String>>>(emptyList(),q){
        value=emptyList()
        delay(220L)
        value=withContext(Dispatchers.IO){
            val filter=Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI,Uri.encode(q))
            runCatching {
                buildList {
                    ctx.contentResolver.query(filter,arrayOf(ContactsContract.Contacts._ID,ContactsContract.Contacts.DISPLAY_NAME),
                        null,null,null)?.use{c->while(size<3 && c.moveToNext())add(c.getLong(0) to c.getString(1).orEmpty())}
                }
            }.getOrDefault(emptyList())
        }
    }
    matches.forEach{(id,name)->
        TextButton(onClick={vm.intent(ctx,Intent(Intent.ACTION_VIEW,ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI,id)))}) {
            Sticker(17,Modifier.size(28.dp));Text(name,Modifier.padding(start=10.dp))
        }
    }
}
@Composable
fun QuickTools(vm:HomeModel,close:()->Unit,settings:()->Unit){
    val ctx=LocalContext.current.applicationContext
    val manager=remember{ctx.getSystemService(CameraManager::class.java)}
    val lens=remember{runCatching{manager.cameraIdList.firstOrNull{
        manager.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE]==true
    }}.getOrNull()}
    var lit by remember{mutableStateOf(false)}
    DisposableEffect(manager,lens){
        val cb=object:CameraManager.TorchCallback(){
            override fun onTorchModeChanged(cameraId:String,enabled:Boolean){if(cameraId==lens)lit=enabled}
        }
        runCatching{manager.registerTorchCallback(ctx.mainExecutor,cb)}
        onDispose{manager.unregisterTorchCallback(cb)}
    }
    val torch=permission(vm,CAMERA){
        try{manager.setTorchMode(requireNotNull(lens),!lit)}
        catch(_:Exception){vm.error(R.string.torch_fail)}
    }
    GroveDialog(R.string.tools,close){
        if(lens!=null)Action(if(lit)R.string.light_off else R.string.light_on,torch)
        Action(R.string.net){vm.intent(ctx,Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))}
        Action(R.string.volume){vm.intent(ctx,Intent(Settings.Panel.ACTION_VOLUME))}
        Action(R.string.alarms){vm.intent(ctx,Intent(AlarmClock.ACTION_SHOW_ALARMS))}
        Action(R.string.system_audio){vm.intent(ctx,Intent(Settings.ACTION_SOUND_SETTINGS))}
        MainButton(R.string.settings,settings)
        Action(R.string.close,close)
    }
}
