package life.grove

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.*
import life.grove.engine.*
import java.util.Calendar
import kotlin.math.*

private data class Cell(val slot:Int,val center:Offset,val width:Float,val height:Float,val icon:Float,val dock:Boolean=false){
    val top get()=center.y-height/2
    fun hit(p:Offset)=abs(p.x-center.x)<=width/2 && abs(p.y-center.y)<=height/2
}
private class Geometry(val w:Float,val h:Float,val dp:Float,val page:Int,val o:Options){
    val compact=h<520*dp
    val landscape=w>h*1.25f
    val footer=min(76*dp,h*.17f)
    val toolY=h-footer-27*dp
    val floor=toolY-23*dp
    val heroHeight=min(listOf(88,112,138)[o.size]*dp,min(w*.33f,h*.19f))
    val cells=buildList {
        val cols=if(landscape)8 else 4
        val cw=(w-20*dp)/cols
        val size=min(listOf(48,58,66)[o.icons]*dp,min(cw*.76f,h*(if(landscape).145f else .092f)))
        val cellH=size+if(o.labels)32*dp else 0f
        val base=if(landscape)max(61*dp,h*.24f) else max(if(compact)56*dp else 122*dp,h*.19f)
        val stride=min(h*.187f,max(cellH+6*dp,h*.147f))
        repeat(PAGE_SIZE){i->
            add(Cell(i+PAGE_SIZE*page,Offset(10*dp+(i%cols+.5f)*cw,base+(i/cols)*stride+cellH/2),
                cw,cellH,size))
        }
        repeat(4){i->
            val col=if(i<2)i else i+1
            val dw=(w-32*dp)/5
            val dim=min(min(56*dp,footer*.76f),dw*.78f)
            add(Cell(DOCK+i,Offset(16*dp+(col+.5f)*dw,h-footer/2),dw,footer,dim,true))
        }
    }
}

@Composable
fun StreetDesk(vm:HomeModel,art:Art?,o:Options,game:Street,device:Device,page:Int,map:Map<String,Entry>,
    active:Boolean,placing:Entry?,onPage:()->Unit,onApps:()->Unit,tools:()->Unit,settings:()->Unit,menu:()->Unit,
    onSlot:(Int)->Unit,onHold:(Int)->Unit,cancel:()->Unit){
    val clock=remember{mutableLongStateOf(0L)}
    val sky=remember{mutableLongStateOf(0L)}
    val fx=Fx.current
    var notice by remember{mutableIntStateOf(0)}
    var noticeId by remember{mutableIntStateOf(0)}
    fun react(text:Int,sound:Item){
        fx?.play(sound)
        notice=text;noticeId++
    }
    LaunchedEffect(noticeId){if(notice!=0){delay(1900);notice=0}}
    var last by remember{mutableStateOf<Device?>(null)}
    LaunchedEffect(device.battery,device.charging){
        val before=last
        if(before!=null)when {
            before.charging!=device.charging -> if(device.charging)react(R.string.plugged,Item.IN) else react(R.string.unplugged,Item.OUT)
            device.charging && device.battery==100 && before.battery<100 -> react(R.string.full,Item.IN)
            device.battery<=15 && before.battery>15 && !device.charging -> react(R.string.low,Item.OUT)
        }
        last=device
    }
    LaunchedEffect(o.autoJump){game.autoJump=o.autoJump}
    val light=remember(device.time){lightAt(Calendar.getInstance().apply{timeInMillis=device.time}.get(Calendar.HOUR_OF_DAY))}
    val saver=device.saving || o.saver
    var energy by remember{mutableIntStateOf(game.stamina.roundToInt())}
    val speed=listOf(.72f,1f,1.35f)[o.speed]
    LaunchedEffect(light){game.light=light}
    LaunchedEffect(active,o.character,saver,speed,placing){
        if(!active || placing!=null || (!o.character && saver))return@LaunchedEffect
        var prev=0L
        while(isActive) {
            val now=withFrameMillis{it}
            val elapsed=if(prev==0L)16 else (now-prev).coerceIn(1,100)
            prev=now
            if(o.character) {
                game.tick(elapsed/1000f,speed)
                energy=game.stamina.roundToInt()
            }
            if(o.character)clock.longValue=now
            if(!saver && now-sky.longValue>=96L)sky.longValue=now
            // Never delay an active walk, drag or flight. Only the sky is sampled at 10 Hz.
            if(saver)delay(72L)
            else if(!o.character || game.motion==Motion.REST || game.motion==Motion.IDLE)delay(54L)
        }
    }
    District(art,light,sky,!saver)
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()){
        val d=LocalDensity.current
        val g=remember(constraints,d,page,o){Geometry(constraints.maxWidth.toFloat(),constraints.maxHeight.toFloat(),d.density,page,o)}
        val entries=remember(g,map){g.cells.associateWith{map[o.pins?.getOrNull(it.slot)]}}
        val platforms=remember(entries,o.ignored){entries.mapNotNull { (cell,e)->
            if(e==null || e.key in o.ignored)null else Platform(e.key,cell.center.x,
                if(cell.dock)cell.center.y-cell.icon/2 else cell.top,cell.icon/2)
        }}
        LaunchedEffect(g,platforms){game.layout(g.w,g.floor,g.dp,g.heroHeight,platforms)}
        val actions by rememberUpdatedState(listOf(onApps,onPage,settings,menu,tools))

        var lastTap by remember{mutableLongStateOf(-1000L)}

        var editing by remember(placing){mutableStateOf(false)}
        androidx.activity.compose.BackHandler(editing){editing=false}
        var dragging by remember(g){mutableIntStateOf(-1)}
        var shift by remember(g){mutableStateOf(Offset.Zero)}
        val gestures=Modifier.pointerInput(g,entries,placing,active){
            if(!active)return@pointerInput
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                val p=down.position
                val ray=o.character && placing==null && abs(p.x-game.x)<g.heroHeight*.33f &&
                    p.y>game.y-g.heroHeight && p.y<game.y+5*g.dp
                if(p.y>g.floor || (!ray && o.hud && p.y<min(g.h*.18f,116*g.dp)) || entries.any{(c,e)->c.hit(p) && (e!=null || placing!=null)})return@awaitEachGesture
                var delta=Offset.Zero
                var lifted=false
                var elapsed=0L
                val start=Offset(game.x,game.y)
                if(ray)down.consume()
                try {
                    while(true){
                        val event=awaitPointerEvent(PointerEventPass.Initial)
                        val it=event.changes.firstOrNull{it.id==down.id} ?: break
                        elapsed=it.uptimeMillis-down.uptimeMillis
                        delta=it.position-p
                        if(ray) {
                            it.consume()
                            if(delta.getDistance()>viewConfiguration.touchSlop && (elapsed>135 || lifted)){
                                lifted=true
                                val target=start+delta
                                game.hold(target.x,target.y)
                            }
                        }
                        if(!it.pressed)break
                    }
                    val up=delta.y < -32*g.dp && abs(delta.y)>abs(delta.x)
                    val side=abs(delta.x)>36*g.dp && abs(delta.x)>abs(delta.y)
                    when {
                        lifted -> game.release()
                        ray && up -> game.jump()
                        ray && side -> game.go(if(delta.x>0)1 else -1)
                        ray && elapsed>=viewConfiguration.longPressTimeoutMillis -> actions[3]()
                        ray && down.uptimeMillis-lastTap<viewConfiguration.doubleTapTimeoutMillis -> {
                            lastTap=-1000L;game.dance();react(R.string.groove,Item.TAP)
                        }
                        ray -> {
                            lastTap=down.uptimeMillis
                            game.tap();react(R.string.greeting,Item.TAP)
                        }
                        side -> actions[1]()
                        placing==null && up -> actions[0]()
                        placing==null && delta.y>38*g.dp -> actions[4]()
                        placing==null && elapsed>=viewConfiguration.longPressTimeoutMillis && delta.getDistance()<viewConfiguration.touchSlop -> actions[2]()
                    }
                } finally { if(lifted)game.release() }
            }
        }
        Box(Modifier.fillMaxSize().then(gestures)) {
            if(o.hud && placing==null)Hud(device,light,energy,o.character,g.compact)
            val foot=with(d){g.footer.toDp()}
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(foot)
                .background(Brush.verticalGradient(listOf(Ink.copy(alpha=.54f),Ink)))
                .drawBehind{drawLine(Gold,Offset.Zero,Offset(size.width,0f),2.dp.toPx())})
            val drawerSize=minOf(foot*.74f,with(d){g.w.toDp()}*.142f,53.dp)
            if(placing==null) {
                val apps=stringResource(R.string.all_apps)
                Sticker(26,Modifier.align(Alignment.BottomCenter).padding(bottom=(foot-drawerSize)/2).size(drawerSize)
                    .clickable(onClick=onApps).semantics{contentDescription=apps})
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom=foot+3.dp).fillMaxWidth().height(48.dp)
                .padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                if(placing==null){
                    val label=stringResource(R.string.tools)
                    Sticker(29,Modifier.size(45.dp).clickable(onClick=tools).semantics{contentDescription=label})
                    if(o.character)Print(stringResource(R.string.ray),14,Modifier.clickable(onClick=menu).padding(6.dp))
                }
                val marker=stringResource(R.string.home_page,page+1)
                Row(Modifier.width(64.dp).height(48.dp).clickable(onClick=onPage)
                    .semantics{contentDescription=marker},verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(7.dp,Alignment.CenterHorizontally)){
                    repeat(2){i->Box(Modifier.rotate(45f).size(9.dp).background(if(i==page)Gold else Ink).border(1.dp,Cream))}
                }
                if(placing==null) {
                    Print(stringResource(R.string.edit),14,Modifier.clickable{editing=!editing}.padding(6.dp),tone=if(editing)Gold else Cream)
                    val desc=stringResource(R.string.settings)
                    Sticker(31,Modifier.size(46.dp).clickable(onClick=settings).semantics{contentDescription=desc})
                } else TextButton(cancel){Text(stringResource(R.string.cancel))}
            }
            if(notice!=0 && placing==null){
                Print(stringResource(notice),18,Modifier.align(Alignment.BottomCenter)
                    .padding(bottom=foot+with(d){g.heroHeight.toDp()}+55.dp),tone=Gold,edge=3.8f)
            }
            if(placing!=null) {
                Text(stringResource(R.string.pin_help),Modifier.padding(12.dp).fillMaxWidth()
                    .background(Ink,RoundedCornerShape(16.dp)).padding(12.dp),fontSize=14.sp,color=Cream)
            }
            entries.forEach { (c,e)->
                val index=c.slot
                val isDragging=dragging==index
                val px=with(d){c.icon.toDp()}
                val drag=if(e==null || placing!=null) Modifier else Modifier.pointerInput(g,e.key){
                    detectDragGesturesAfterLongPress(
                        onDragStart={dragging=index;shift=Offset.Zero},
                        onDragCancel={dragging=-1;shift=Offset.Zero},
                        onDragEnd={
                            val to=g.cells.firstOrNull{it.hit(c.center+shift)}
                            if(shift.getDistance()<10*g.dp)onHold(index)
                            else if(to!=null && to!=c) vm.put(to.slot,e.key)
                            dragging=-1;shift=Offset.Zero
                        }
                    ){change,amount->change.consume();shift+=amount}
                }
                if(e!=null || placing!=null || dragging>=0 || c.dock) key(index,e?.key){
                    val label=if(e==null)stringResource(R.string.add) else o.name(e)
                    Column(Modifier.zIndex(if(isDragging)5f else 0f)
                        .offset{IntOffset((c.center.x-c.width/2+if(isDragging)shift.x else 0f).roundToInt(),
                            (c.top+if(isDragging)shift.y else 0f).roundToInt())}
                        .size(with(d){c.width.toDp()},with(d){c.height.toDp()})
                        .then(drag).clip(RoundedCornerShape(15.dp))
                        .background(if(placing!=null || isDragging)Ink.copy(alpha=.56f) else Color.Transparent)
                        .clickable{if(editing && e!=null)onHold(index) else onSlot(index)}.semantics{
                            contentDescription=label
                            if(e!=null && placing==null)onLongClick {onHold(index);true}
                        },horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=if(c.dock)Arrangement.Center else Arrangement.Top){
                        if(e!=null)AppLogo(vm,e,px) else Plus(px)
                        if(!c.dock && o.labels && e!=null)Print(label,13,Modifier.padding(horizontal=2.dp)
                            .clearAndSetSemantics{},lines=2,center=true)
                    }
                    if(editing && e!=null && !isDragging){
                        val remove=stringResource(R.string.remove)+" "+label
                        Box(Modifier.zIndex(4f).offset{
                            IntOffset((c.center.x+c.width/2-34*g.dp).roundToInt(),(c.top-6*g.dp).roundToInt())
                        }.size(35.dp).clickable{vm.put(index,"")}.semantics{contentDescription=remove}
                            .padding(4.dp).background(Color(0xFFD43824),CircleShape).border(2.dp,Cream,CircleShape),
                            contentAlignment=Alignment.Center){
                            Box(Modifier.size(13.dp,3.dp).background(Cream))
                        }
                    }
                }
            }
            if(o.character && placing==null && !editing)Ray(art,game,clock,g.heroHeight)
        }
    }
}
@Composable
private fun Plus(size:Dp){
    Canvas(Modifier.size(size)){
        drawCircle(Cream.copy(alpha=.7f),this.size.width*.4f,style=Stroke(1.dp.toPx()))
        val r=this.size.width*.17f
        drawLine(Cream,center-Offset(r,0f),center+Offset(r,0f),2.dp.toPx())
        drawLine(Cream,center-Offset(0f,r),center+Offset(0f,r),2.dp.toPx())
    }
}
