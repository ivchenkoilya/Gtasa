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
        val size=min(listOf(42,50,59)[o.icons]*dp,min(cw*.76f,h*(if(landscape).145f else .092f)))
        val cellH=size+if(o.labels)22*dp else 0f
        val base=if(landscape)max(61*dp,h*.24f) else max(if(compact)56*dp else 106*dp,h*.197f)
        val stride=min(h*.187f,max(cellH+6*dp,h*.147f))
        repeat(PAGE_SIZE){i->
            add(Cell(i+PAGE_SIZE*page,Offset(10*dp+(i%cols+.5f)*cw,base+(i/cols)*stride+cellH/2),
                cw,cellH,size))
        }
        repeat(4){i->
            val col=if(i<2)i else i+1
            val dw=(w-32*dp)/5
            val dim=min(min(49*dp,footer*.69f),dw*.78f)
            add(Cell(DOCK+i,Offset(16*dp+(col+.5f)*dw,h-footer/2),dw,footer,dim,true))
        }
    }
}

@Composable
fun StreetDesk(vm:HomeModel,art:Art?,o:Options,game:Street,device:Device,page:Int,map:Map<String,Entry>,
    active:Boolean,placing:Entry?,onPage:()->Unit,onApps:()->Unit,settings:()->Unit,menu:()->Unit,
    onSlot:(Int)->Unit,onHold:(Int)->Unit,cancel:()->Unit){
    val clock=remember{mutableLongStateOf(0L)}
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
            clock.longValue+=elapsed
            delay(if(saver)75L else if(!o.character || game.motion==Motion.REST || game.motion==Motion.IDLE)53L else 26L)
        }
    }
    District(art,light,clock,!saver)
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()){
        val d=LocalDensity.current
        val g=remember(constraints,d,page,o){Geometry(constraints.maxWidth.toFloat(),constraints.maxHeight.toFloat(),d.density,page,o)}
        val entries=remember(g,map){g.cells.associateWith{map[o.pins?.getOrNull(it.slot)]}}
        val platforms=remember(entries,o.ignored){entries.mapNotNull { (cell,e)->
            if(e==null || e.key in o.ignored)null else Platform(e.key,cell.center.x,
                if(cell.dock)cell.center.y-cell.icon/2 else cell.top,cell.icon/2)
        }}
        LaunchedEffect(g,platforms){game.layout(g.w,g.floor,g.dp,g.heroHeight,platforms)}
        val actions by rememberUpdatedState(listOf(onApps,onPage,settings,menu))
        val scope=rememberCoroutineScope()
        var lastTap by remember{mutableLongStateOf(-1000L)}
        var tapJob by remember{mutableStateOf<Job?>(null)}
        var dragging by remember(g){mutableIntStateOf(-1)}
        var shift by remember(g){mutableStateOf(Offset.Zero)}
        val gestures=Modifier.pointerInput(g,entries,placing,active){
            if(!active)return@pointerInput
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                val p=down.position
                val ray=o.character && placing==null && abs(p.x-game.x)<g.heroHeight*.33f &&
                    p.y>game.y-g.heroHeight && p.y<game.y+5*g.dp
                if(p.y>g.floor || entries.any{(c,e)->c.hit(p) && (e!=null || placing!=null)})return@awaitEachGesture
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
                            tapJob?.cancel();lastTap=-1000L;game.dance()
                        }
                        ray -> {
                            lastTap=down.uptimeMillis
                            tapJob=scope.launch{delay(295);game.tap()}
                        }
                        side -> actions[1]()
                        placing==null && up -> actions[0]()
                        placing==null && elapsed>=viewConfiguration.longPressTimeoutMillis && delta.getDistance()<viewConfiguration.touchSlop -> actions[2]()
                    }
                } finally { if(lifted)game.release() }
            }
        }
        Box(Modifier.fillMaxSize().then(gestures)) {
            if(o.hud && placing==null)Hud(device,light,energy,o.character,g.compact)
            val foot=with(d){g.footer.toDp()}
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(foot)
                .padding(horizontal=12.dp,vertical=3.dp).clip(RoundedCornerShape(26.dp))
                .background(Ink.copy(alpha=.83f)).border(1.dp,Cream.copy(alpha=.2f),RoundedCornerShape(26.dp)))
            val drawerSize=minOf(foot*.74f,with(d){g.w.toDp()}*.142f,53.dp)
            if(placing==null) {
                val apps=stringResource(R.string.all_apps)
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom=(foot-drawerSize)/2).size(drawerSize)
                    .clip(CircleShape).background(Lime).clickable(onClick=onApps).semantics{contentDescription=apps},
                    contentAlignment=Alignment.Center){
                    Canvas(Modifier.fillMaxSize(.49f)){
                        val step=size.width/3
                        repeat(9){i->drawRoundRect(Ink,Offset((i%3+.14f)*step,(i/3+.14f)*step),Size(step*.72f,step*.72f),CornerRadius(step*.2f))}
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom=foot+3.dp).fillMaxWidth().height(48.dp)
                .padding(horizontal=17.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                if(o.character && placing==null) {
                    TextButton(onClick=menu,contentPadding=PaddingValues(horizontal=10.dp)){
                        Canvas(Modifier.size(7.dp)){drawCircle(Lime)}
                        Text(stringResource(R.string.ray),Modifier.padding(start=7.dp),color=Cream,fontFamily=StreetFont)
                    }
                }else Spacer(Modifier.size(58.dp,1.dp))
                val marker=stringResource(R.string.home_page,page+1)
                Row(Modifier.width(92.dp).height(48.dp).clip(CircleShape).clickable(onClick=onPage)
                    .semantics{contentDescription=marker},verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally)){
                    repeat(2){i->Box(Modifier.size(if(i==page)24.dp else 7.dp,7.dp).background(if(i==page)Lime else Cream.copy(alpha=.55f),CircleShape))}
                }
                val desc=stringResource(R.string.settings)
                if(placing==null)Box(Modifier.size(58.dp,48.dp).clip(CircleShape).clickable(onClick=settings)
                    .semantics{contentDescription=desc},contentAlignment=Alignment.Center){
                    Canvas(Modifier.size(23.dp)){
                        val w=size.width
                        repeat(3){i->
                            val y=(.2f+.3f*i)*w
                            val x=(if(i==1).7f else .28f)*w
                            drawLine(Cream,Offset(.04f*w,y),Offset(w*.96f,y),1.7.dp.toPx(),StrokeCap.Round)
                            drawCircle(Cream,3.dp.toPx(),Offset(x,y));drawCircle(Ink,1.3.dp.toPx(),Offset(x,y))
                        }
                    }
                } else TextButton(cancel){Text(stringResource(R.string.cancel))}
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
                    val label=e?.title ?: stringResource(R.string.add)
                    Column(Modifier.zIndex(if(isDragging)5f else 0f)
                        .offset{IntOffset((c.center.x-c.width/2+if(isDragging)shift.x else 0f).roundToInt(),
                            (c.top+if(isDragging)shift.y else 0f).roundToInt())}
                        .size(with(d){c.width.toDp()},with(d){c.height.toDp()})
                        .then(drag).clip(RoundedCornerShape(15.dp))
                        .background(if(placing!=null || isDragging)Ink.copy(alpha=.56f) else Color.Transparent)
                        .clickable{onSlot(index)}.semantics{
                            contentDescription=label
                            if(e!=null && placing==null)onLongClick {onHold(index);true}
                        },horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=if(c.dock)Arrangement.Center else Arrangement.Top){
                        if(e!=null)AppLogo(vm,e,px) else Plus(px)
                        if(!c.dock && o.labels && e!=null)Text(e.title,Modifier.padding(horizontal=2.dp,vertical=1.dp)
                            .background(Color.Black.copy(alpha=.45f),CircleShape).padding(horizontal=6.dp).clearAndSetSemantics{},
                            color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=11.sp,lineHeight=16.sp,
                            maxLines=1,overflow=TextOverflow.Ellipsis,style=TextStyle(shadow=Shadow(Color.Black,Offset(1f,1f),3f)))
                    }
                }
            }
            if(o.character && placing==null)Ray(art,game,clock,g.heroHeight)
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
