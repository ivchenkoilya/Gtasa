package life.grove.engine

import kotlin.random.Random
import kotlin.test.*

class StreetTest {
    private val a=Platform("a",120f,320f,25f)
    private val b=Platform("b",245f,220f,25f)
    private val game=Street(Random(4))
    private fun layout(vararg p:Platform)=game.layout(360f,640f,1f,100f,p.toList())
    private fun advance(n:Int) = repeat(n){game.tick(.02f)}
    @Test fun clock() {
        assertEquals(listOf(2,4,6,3,2,7),Light.entries.map { l-> (0..23).count{lightAt(it)==l} })
    }
    @Test fun progress() {
        assertEquals(72,Snapshot(.5f,24,1).recovered(Long.MAX_VALUE))
        assertEquals(100,Snapshot(.5f,99,1).recovered(1000000000))
        assertEquals(23,Snapshot(.5f,23,2).recovered(1))
    }
    @Test fun navigationAndRemoval() {
        layout(a);game.jump();advance(58)
        assertEquals(a.y,game.y)
        layout(a,b);game.jump();advance(52)
        assertEquals(b.x,game.x);assertEquals(b.y,game.y)
        layout(a);assertEquals(Motion.FALL,game.motion);advance(45)
        assertEquals(640f,game.y)
    }
    @Test fun cancelJump() {
        layout(a);game.jump();advance(27);layout()
        assertEquals(Motion.FALL,game.motion);advance(60);assertEquals(640f,game.y)
    }
    @Test fun catchNearest() {
        layout(a,b.copy(x=120f))
        game.hold(120f,150f);advance(100);assertEquals(Motion.HELD,game.motion)
        game.release();advance(19);assertEquals(220f,game.y)
    }
    @Test fun charging() {
        layout();game.battery(44,true);advance(50)
        assertEquals(Motion.CELEBRATE,game.motion);assertTrue(game.stamina>77f)
        game.battery(15,false);advance(3);assertEquals(Motion.REST,game.motion)
    }
    @Test fun gestures() {
        layout();game.tap();assertNotEquals(Motion.IDLE,game.motion)
        game.dance();assertEquals(Motion.DANCE,game.motion)
        game.go(1);advance(3);assertTrue(game.x>180f)
        game.hold(-300f,900f);assertTrue(game.x>0);assertEquals(640f,game.y)
    }
    @Test fun streetLevelByDefault() {
        layout(a,b)
        repeat(12000) { game.tick(.04f); assertEquals(640f, game.y) }
        game.jump();advance(70)
        assertTrue(game.y<640f)
        advance(400);assertEquals(640f,game.y)
    }
    @Test fun disconnected() {
        layout();game.battery(74,false);game.battery(75,true);advance(2)
        assertEquals(Motion.CELEBRATE, game.motion)
        game.battery(75,false);advance(2)
        assertEquals(Motion.STRETCH,game.motion)
        game.battery(75,false);advance(3)
        assertEquals(Motion.STRETCH,game.motion)
    }
    @Test fun autonomousSoak() {
        game.autoJump=true
        layout(a,b);val seen=mutableSetOf<Motion>()
        repeat(30000){
            game.tick(.04f,1.35f);seen+=game.motion
            assertTrue(game.x in 0f..360f && game.y in 85f..641f)
            assertTrue(game.frame in 0..11 && game.stamina in 0f..100f)
        }
        assertTrue(Motion.LEAP in seen && Motion.RUN in seen && Motion.LAND in seen)
    }
}
