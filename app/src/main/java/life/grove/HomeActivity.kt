package life.grove

import android.app.role.RoleManager
import android.content.*
import android.content.res.Configuration
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import androidx.lifecycle.compose.*
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import life.grove.engine.*
import java.util.Locale

@AndroidEntryPoint
class HomeActivity:ComponentActivity() {
    private val vm:HomeModel by viewModels()
    private var homeIntent by mutableIntStateOf(0)
    private var isDefault by mutableStateOf(false)
    private val homeResult=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){checkHome()}
    private fun checkHome(){
        isDefault=getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    }
    private fun selectHome(){
        val manager=getSystemService(RoleManager::class.java)
        try {
            if(!isDefault && manager.isRoleAvailable(RoleManager.ROLE_HOME))
                homeResult.launch(manager.createRequestRoleIntent(RoleManager.ROLE_HOME))
            else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_:RuntimeException) {
            try {startActivity(Intent(Settings.ACTION_HOME_SETTINGS))}
            catch (_:RuntimeException){vm.error(R.string.role_error)}
        }
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            val state by vm.ui.collectAsStateWithLifecycle()
            val ctx=LocalContext.current
            val base=LocalConfiguration.current
            val tag=state.options.language
            val config=remember(base,tag){Configuration(base).apply {if(tag.isNotBlank())setLocale(Locale.forLanguageTag(tag))}}
            val local=remember(ctx,config){ctx.createConfigurationContext(config)}
            CompositionLocalProvider(LocalConfiguration provides config, LocalContext provides local, LocalContentColor provides Cream) {
                LocalStyle(state.options){
                MaterialTheme(typography=streetType(PersonalFont.current ?: LabelFont),colorScheme=darkColorScheme(primary=Gold,onPrimary=Ink,surface=Ink,background=Ink,
                    onSurface=Cream, onBackground=Cream,secondary=Peach, surfaceContainerHigh=Panel)) {
                    val err=state.error
                    LaunchedEffect(err) { if(err!=null){Toast.makeText(local,local.getString(err),Toast.LENGTH_LONG).show();vm.error(null)} }
                    if(state.ready) HomeScreen(vm,state,homeIntent,isDefault,::selectHome)
                    else Box(Modifier.fillMaxSize().background(Ink),contentAlignment=Alignment.Center){
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
    }
    override fun onNewIntent(intent:Intent) {super.onNewIntent(intent); setIntent(intent);homeIntent++}
    override fun onResume() {super.onResume();checkHome()}
}

data class Device(val time:Long=System.currentTimeMillis(),val battery:Int=0,
                  val charging:Boolean=false,val saving:Boolean=false)
@Composable
private fun deviceState(game:Street,model:HomeModel,active:Boolean):Device {
    val context=LocalContext.current.applicationContext
    var device by remember{mutableStateOf(Device())}
    val power=remember{context.getSystemService(PowerManager::class.java)}
    DisposableEffect(active,context) {
        val receiver=object:BroadcastReceiver() {
            override fun onReceive(c:Context,intent:Intent) {
                if(intent.action==Intent.ACTION_BATTERY_CHANGED){
                    val current=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,0)
                    val scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100).coerceAtLeast(1)
                    val level=(current*100/scale).coerceIn(0,100)
                    val charging=intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0
                    game.battery(level,charging)
                    device=device.copy(battery=level,charging=charging)
                }
                device=device.copy(time=System.currentTimeMillis(),saving=power.isPowerSaveMode)
            }
        }
        if(active) {
            // All five actions are protected broadcasts from Android. On API 30 an
            // app-specific receiver permission prevents delivery of the sticky battery intent.
            val sticky=ContextCompat.registerReceiver(context,receiver,IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            },ContextCompat.RECEIVER_EXPORTED)
            if(sticky!=null)receiver.onReceive(context,sticky)
            device=device.copy(time=System.currentTimeMillis(),saving=power.isPowerSaveMode)
            game.greet()
        }
        onDispose {
            if(active) {game.release();context.unregisterReceiver(receiver);model.store(game.save(System.currentTimeMillis()))}
        }
    }
    return device
}

enum class Sheet { DESK, APPS, SETTINGS }
data class Focused(val entry:Entry,val slot:Int?)
@Composable
fun HomeScreen(vm:HomeModel,state:HomeState,homeIntent:Int,isDefault:Boolean,requestHome:()->Unit){
    val o=state.options
    val art=loadArt(o.character,o.retro)
    val fx=Fx.current
    val game=remember(vm){Street(saved=state.snapshot,now=System.currentTimeMillis())}
    var screen by remember { mutableStateOf(Sheet.DESK) }
    var page by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf<Focused?>(null) }
    var rayMenu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Int?>(null) }
    var placing by remember { mutableStateOf<Entry?>(null) }
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active=lifecycle==Lifecycle.State.RESUMED
    val device=deviceState(game,vm,active)
    var custom by remember{mutableStateOf<Entry?>(null)}
    var quick by remember{mutableStateOf(false)}
    val local=weatherState(vm,o,active && screen==Sheet.DESK && o.hud && !o.intro)
    val map=remember(state.apps){state.apps.associateBy{it.key}}
    fun home(){quick=false;custom=null;screen=Sheet.DESK;focused=null;rayMenu=false;picking=null;placing=null}
    fun choose(i:Int){picking=i;screen=Sheet.APPS}
    LaunchedEffect(homeIntent){if(homeIntent!=0){home();page=0}}
    BackHandler(enabled=screen!=Sheet.DESK || placing!=null || page>0 || isDefault){
        fx?.play(Item.BACK)
        if(screen!=Sheet.DESK || placing!=null) home() else page=0
    }
    CompositionLocalProvider(Weather provides local){
    Box(Modifier.fillMaxSize().background(Ink)) {
        if(o.intro) {
            fun done(){vm.change{it.copy(intro=false)}}
            BackHandler{done()}
            District(art,Light.SUNSET,remember{mutableLongStateOf(0L)},false)
            Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
                Image(painterResource(R.drawable.grove),null,Modifier.size(64.dp))
                Print(stringResource(R.string.app_name),48,family=Brand,edge=5f)
                Spacer(Modifier.height(110.dp))
                Column(Modifier.fillMaxWidth().background(Ink.copy(alpha=.94f),RoundedCornerShape(2.dp)).padding(22.dp),
                    verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.welcome),color=Gold,fontFamily=headerFont,fontSize=24.sp)
                    Text(stringResource(R.string.intro),color=Cream)
                    Text(stringResource(R.string.home_hint),color=Soft)
                    MainButton(R.string.try_home){done()}
                    if(!isDefault)Action(R.string.home){done();requestHome()}
                }
            }
        } else if(screen==Sheet.DESK) {
            StreetDesk(vm,art,o,game,device,page,map,active && !o.intro && focused==null && !rayMenu && !quick && custom==null,
                placing,onPage={page=1-page},onApps={fx?.play(Item.SELECT);picking=null;screen=Sheet.APPS},tools={fx?.play(Item.SELECT);quick=true},
                settings={fx?.play(Item.SELECT);screen=Sheet.SETTINGS}, menu={rayMenu=true},
                onSlot={ slot->
                    val e=placing
                    val app=map[o.pins?.getOrNull(slot)]
                    if(e!=null){vm.put(slot,e.key);placing=null}
                    else if(app!=null){fx?.play(Item.SELECT);vm.open(app)}
                    else choose(slot)
                },onHold={i->map[o.pins?.getOrNull(i)]?.let{focused=Focused(it,i)} ?: choose(i)},
                cancel={placing=null})
        } else if(screen==Sheet.APPS) {
            Apps(vm,state.apps,picking!=null,back={home()},open={e->
                val index=picking
                home()
                if(index==null){fx?.play(Item.SELECT);vm.open(e)} else vm.put(index,e.key)
            },hold={e->focused=Focused(e,null)})
        } else {
            District(art,Light.SUNSET,remember{mutableLongStateOf(0L)},false)
            SettingsPanel(vm,o,isDefault,requestHome){fx?.play(Item.BACK);home()}
        }
    }
    if(quick)QuickTools(vm,{quick=false}){quick=false;screen=Sheet.SETTINGS}
    custom?.let{EditIcon(vm,o,it){custom=null}}
    }
    focused?.let { selected->
        val entry=selected.entry
        val slot=selected.slot
        fun dismiss(){focused=null}
        GroveDialog(null,::dismiss,o.name(entry)){
            if(slot!=null) {
                Action(R.string.replace){dismiss();choose(slot)}
                MainButton(R.string.remove){dismiss();vm.put(slot,"")}
            } else Action(R.string.pin){home();placing=entry}
            Action(R.string.customize){dismiss();custom=entry}
            val blocked=entry.key in o.ignored
            Action(if(blocked)R.string.jump_on else R.string.jump_off){
                vm.change{it.copy(ignored=if(blocked)it.ignored-entry.key else it.ignored+entry.key)}
                dismiss()
            }
            Action(R.string.details){dismiss();vm.open(entry,true)}
            Action(R.string.close){dismiss()}
        }
    }
    if(rayMenu) GroveDialog(R.string.ray,{rayMenu=false}){
        MainButton(R.string.tools){rayMenu=false;quick=true}
        Action(R.string.greet){game.tap();rayMenu=false}
        Action(R.string.jump){game.jump();rayMenu=false}
        Action(R.string.dance){game.dance();rayMenu=false}
        Action(R.string.rest){game.rest();rayMenu=false}
        Action(R.string.hide){vm.change{it.copy(character=false)};rayMenu=false}
        Action(R.string.close){rayMenu=false}
    }
}
