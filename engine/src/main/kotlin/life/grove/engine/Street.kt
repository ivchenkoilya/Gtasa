package life.grove.engine

import kotlin.math.*
import kotlin.random.Random

// Order is also the row order exported by art/bake.py.
enum class Motion(val seconds: Float) {
    IDLE(2.8f), WALK(.94f), RUN(.64f), CROUCH(.17f), LEAP(.34f), FALL(.42f),
    LAND(.24f), WAVE(1.45f), DANCE(.97f), LOOK(2.2f), HELD(1.16f), REST(2.9f),
    CELEBRATE(1.12f), STRETCH(2.4f)
}

enum class Light { DAWN, MORNING, DAY, SUNSET, EVENING, NIGHT }
fun lightAt(hour: Int) = when (hour) {
    in 5..6 -> Light.DAWN
    in 7..10 -> Light.MORNING
    in 11..16 -> Light.DAY
    in 17..19 -> Light.SUNSET
    in 20..21 -> Light.EVENING
    else -> Light.NIGHT
}
data class Platform(val id: String, val x: Float, val y: Float, val half: Float)
data class Snapshot(val fraction: Float = .48f, val energy: Int = 76, val saved: Long = 0) {
    fun recovered(now: Long): Int {
        val elapsed = if (saved in 1..now) (now - saved).coerceAtMost(12 * 3600000L) else 0L
        return (energy + (elapsed / 900000L).toInt()).coerceIn(0,100)
    }
}
enum class Unlock { THEME, VEHICLE, OUTFIT, DISTRICT, MOTION, LIFETIME }
data class Offer(val sku: String, val unlock: Unlock)
interface Entitlements {
    suspend fun catalog(): List<Offer>
    suspend fun owned(): Set<String>
}

/** Local coordinates in px. x/y are the midpoint between the soles. One UI-thread owner. */
class Street(private val random: Random = Random.Default, saved: Snapshot = Snapshot(), now: Long = 0L) {
    var x = 0f; private set
    var y = 0f; private set
    var motion = Motion.IDLE; private set
    var facing = 1; private set
    var stamina = saved.recovered(now).toFloat(); private set
    var light = Light.DAY
    var autoJump = false
    var plugged = false; private set
    var low = false; private set
    private var full = false
    private var initializedPower = false
    private var width = 0f
    private var ground = 0f
    private var scale = 1f
    private var size = 1f
    private var supports = listOf<Platform>()
    private var support: String? = null
    private var fraction = saved.fraction.coerceIn(.08f,.92f)
    private var age = 0f
    private var timeout = 1.15f
    private var goal = 0f
    private var destination: Platform? = null
    private var startX = 0f
    private var startY = 0f
    private var flight = 0f
    private var duration = 0f
    private var arc = 0f
    private var velocity = 0f
    private var lastChoice = Motion.IDLE
    private var pending: Motion? = Motion.WAVE
    private var between = 0
    private val margin get() = min(width*.31f,size*.36f)
    private fun clamp(v:Float) = v.coerceIn(margin,width-margin)
    val frame get() = ((age / motion.seconds * 12).toInt()).let {
        if (motion in oneShot) it.coerceAtMost(11) else it % 12
    }
    private val oneShot = setOf(Motion.CROUCH,Motion.LEAP,Motion.LAND,Motion.WAVE)
    val airborne get() = motion == Motion.LEAP || motion == Motion.FALL
    fun save(time:Long) = Snapshot(if(width>0)x/width else fraction,stamina.roundToInt(),time)
    fun layout(w: Float, floor: Float, density: Float, height: Float, items: List<Platform>) {
        if (w<=0 || floor<=0) return
        val resize = w != width || floor != ground || height != size
        if(width>0) fraction=x/width
        width=w; ground=floor; scale=density; size=height
        supports=items.filter { it.x in margin..(width-margin) && it.y in (height*1.1f)..(ground-4) }
        if(resize) {
            x=clamp(fraction*w);y=ground;support=null
            if(motion==Motion.IDLE)set(Motion.IDLE,.65f)
        } else if (support!=null && supports.none { it.id==support && it.y==y && it.x==x } ||
            (motion==Motion.CROUCH || motion==Motion.LEAP) && destination!=null && destination !in supports) {
            drop()
        }
    }
    fun battery(percent:Int, charging:Boolean) {
        val charged = percent>=100 && charging
        if((charged && !full) || (charging && !plugged)) pending=Motion.CELEBRATE
        else if(percent<=15 && !charging && !low) pending=Motion.REST
        else if(plugged && !charging) pending=Motion.STRETCH
        low=percent<=15 && !charging
        full=charged;plugged=charging
        if(initializedPower && pending!=null && !airborne && motion!=Motion.HELD && motion!=Motion.CROUCH)
            set(Motion.IDLE,0f)
        initializedPower=true
    }
    fun greet() { if (pending==null) pending=Motion.WAVE }
    private fun set(m:Motion, seconds:Float=m.seconds) { motion=m;age=0f;timeout=seconds }
    private fun relaxed() = set(Motion.IDLE, .55f + random.nextFloat()*1.1f)
    private fun standOrQueue(m:Motion) {
        if(airborne || motion==Motion.HELD || motion==Motion.CROUCH) pending=m
        else { pending=null;set(m,if(m==Motion.DANCE) 2.91f else m.seconds) }
    }
    fun tap() = standOrQueue(listOf(Motion.WAVE, Motion.LOOK, Motion.CELEBRATE, Motion.STRETCH).filter { it!=motion }.random(random))
    fun dance() = standOrQueue(Motion.DANCE)
    fun rest() = standOrQueue(Motion.REST)
    fun hold(px:Float,py:Float) {
        if(motion!=Motion.HELD){ set(Motion.HELD);support=null;pending=null }
        x=clamp(px);y=py.coerceIn(min(size,ground),ground)
    }
    fun release() { if(motion==Motion.HELD) drop() }
    private fun drop() { support=null;destination=null;velocity=0f;set(Motion.FALL) }
    fun go(direction:Int, run:Boolean = true) {
        if(motion==Motion.HELD || airborne || motion==Motion.CROUCH) return
        facing=if(direction<0)-1 else 1
        val target=clamp(x+facing*scale*(96+random.nextInt(166)))
        if(support!=null) { startJump(null,target);return }
        goal=target;set(if(run) Motion.RUN else Motion.WALK)
    }
    private fun neighbors(): List<Platform> {
        val nearby=supports.filter { it.id!=support && abs(it.y-y)<ground*.74f && abs(it.x-x)<width*.69f }
        return nearby.ifEmpty { supports.filter { it.id!=support } }
    }
    fun jump() {
        if(airborne || motion==Motion.HELD || motion==Motion.CROUCH)return
        val next=neighbors().randomOrNull(random)
        startJump(next,next?.x ?: x)
    }
    private fun startJump(p:Platform?,tx:Float) {
        destination=p;goal=tx
        if(tx!=x) facing=if(tx>x)1 else -1
        set(Motion.CROUCH)
    }
    private fun launch() {
        startX=x;startY=y;support=null;flight=0f
        val targetY=destination?.y ?: ground
        duration=(.49f+hypot(goal-x,targetY-y)/(820f*scale)).coerceAtMost(1.24f)
        val headroom=(min(y,targetY)-size*1.07f).coerceAtLeast(0f)
        val apex=min(headroom,scale*86f)
        // Parabolic path whose apex is above the higher of the two platforms.
        arc=(sqrt(y-min(y,targetY)+apex)+sqrt(targetY-min(y,targetY)+apex)).pow(2)
        set(Motion.LEAP)
    }
    private fun land(p:Platform?) {
        support=p?.id;y=p?.y ?: ground
        if(p!=null) x=p.x
        stamina=(stamina-1).coerceAtLeast(0f)
        set(Motion.LAND)
    }
    private fun choose() {
        pending?.let {pending=null;set(it);return}
        between++
        if(!autoJump && support!=null){ drop();return }
        if(autoJump && between>=6 && supports.isNotEmpty()){
            between=0
            if(support!=null && random.nextFloat()<.34f)startJump(null,clamp(random.nextFloat()*width))
            else jump()
            return
        }
        val pick=buildList {
            add(Motion.LOOK);add(Motion.STRETCH);add(Motion.REST)
            if(light==Light.NIGHT || low || stamina<22)repeat(5){add(Motion.REST)}
            else {add(Motion.DANCE);add(Motion.RUN)}
            if(support==null) repeat(4){add(Motion.WALK)}
            if(autoJump && supports.isNotEmpty())add(Motion.LEAP)
        }.filter { it!=lastChoice }.random(random)
        lastChoice=pick
        when(pick) {
            Motion.WALK,Motion.RUN -> go(if(x<width*.44f)1 else -1,pick==Motion.RUN)
            Motion.LEAP -> {between=0;jump()}
            else -> set(pick)
        }
    }
    fun tick(delta:Float,speed:Float=1f) {
        if(width<=0)return
        val raw=delta.coerceIn(0f,.10f)
        val dt=raw*speed.coerceIn(.5f,1.8f)
        age+=dt
        stamina=(stamina+raw*when {
            plugged -> 2.2f
            motion==Motion.REST -> 2f
            motion==Motion.RUN || motion==Motion.DANCE -> -.7f
            else -> .095f
        }).coerceIn(0f,100f)
        when(motion) {
            Motion.HELD -> Unit
            Motion.WALK, Motion.RUN -> {
                val dx=dt*scale*if(motion==Motion.RUN)184f else 84f
                if(abs(x-goal)<=dx){x=goal;relaxed()} else x+=sign(goal-x)*dx
            }
            Motion.CROUCH -> if(age>=timeout) launch()
            Motion.LEAP -> {
                flight+=dt
                val u=(flight/duration).coerceIn(0f,1f)
                x=startX+(goal-startX)*u
                y=startY+((destination?.y ?: ground)-startY)*u-arc*u*(1-u)
                if(u>=1) land(destination)
            }
            Motion.FALL -> {
                velocity+=scale*1620f*dt
                val next=y+velocity*dt
                val hit=supports.filter { it.y in y..next && abs(x-it.x)<=it.half }.minByOrNull { it.y }
                if(hit!=null || next>=ground)land(hit) else y=next
            }
            Motion.IDLE -> if(age>=timeout)choose()
            else -> if(age>=timeout)relaxed()
        }
    }
}
