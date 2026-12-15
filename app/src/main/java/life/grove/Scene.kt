package life.grove

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.withSave
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import life.grove.engine.*
import java.text.NumberFormat
import java.util.*
import kotlin.math.*

class Art(val background:ImageBitmap,val sprite:Bitmap)
@Composable
fun loadArt():Art? {
    val context=LocalContext.current.applicationContext
    val art by produceState<Art?>(null,context){
        value=withContext(Dispatchers.IO){
            fun decode(asset:String)=context.assets.open(asset).use{BitmapFactory.decodeStream(it)!!}
            Art(decode("palm_court.webp").asImageBitmap(),decode("ray.webp"))
        }
    }
    return art
}

private val grades=listOf(
    floatArrayOf(.99f,.79f,.99f,8f,10f,32f),floatArrayOf(.98f,1.10f,1.23f,0f,9f,22f),
    floatArrayOf(.86f,1.14f,1.46f,0f,11f,27f),floatArrayOf(1f,1f,1f,0f,0f,0f),
    floatArrayOf(.73f,.62f,.95f,6f,3f,24f),floatArrayOf(.28f,.47f,.87f,1f,6f,25f)
)
@Composable
fun District(art:Art?,light:Light,clock:State<Long>,animated:Boolean){
    if(art==null)return
    val filter=remember(light){
        val g=grades[light.ordinal]
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            g[0],0f,0f,0f,g[3], 0f,g[1],0f,0f,g[4], 0f,0f,g[2],0f,g[5], 0f,0f,0f,1f,0f)))
    }
    Image(art.background,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,colorFilter=filter)
    val stars=remember {val r=kotlin.random.Random(91);List(42){Offset(r.nextFloat(),r.nextFloat()*.37f)}}
    val night=light==Light.NIGHT || light==Light.EVENING
    Canvas(Modifier.fillMaxSize()) {
        val w=size.width;val h=size.height
        val time=if(animated)clock.value/1000f else 0f
        if(night) {
            stars.forEachIndexed{i,p->
                drawCircle(Cream.copy(alpha=(.5f+.31f*sin(time+i))),(.45f+.29f*(i%3)).dp.toPx(),Offset(p.x*w,p.y*h))
            }
            val scale=max(w/art.background.width,h/art.background.height)
            fun lamp(x:Float,y:Float,r:Float){
                val point=Offset(w/2+(x-.5f)*art.background.width*scale,h/2+(y-.5f)*art.background.height*scale)
                val radius=r*scale
                drawCircle(Brush.radialGradient(listOf(Peach.copy(alpha=.78f),Color.Transparent),point,radius),radius,point)
            }
            lamp(.665f,.386f,54f);lamp(.66f,.49f,26f)
        } else if(animated) {
            // Small flock, every 32 s. Sky activity stops in power saving mode.
            val k=(time%32f)/18f
            if(k<1f)for(i in 0..4){
                val p=Offset(w*(1.16f-1.42f*k+i*.045f),h*(.29f+.018f*sin(6f*k+i)))
                val span=(4+i%3).dp.toPx()
                val lift=span*(.32f+.54f*sin(time*6+i))
                val ink=Ink.copy(alpha=.7f)
                drawLine(ink,p,p+Offset(-span,-lift),1.dp.toPx(),StrokeCap.Round)
                drawLine(ink,p,p+Offset(span,-lift),1.dp.toPx(),StrokeCap.Round)
            }
        }
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha=.4f),.25f to Color.Transparent,
            .68f to Color.Transparent,1f to Color.Black.copy(alpha=.72f)))
    }
}
@Composable
fun Ray(art:Art?,game:Street,tick:State<Long>,height:Float){
    if(art==null)return
    val src=remember{Rect()};val dest=remember{RectF()};val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)}
    Canvas(Modifier.fillMaxSize()){
        tick.value
        val scale=height/184f
        val x=game.x;val y=game.y
        if(x==0f)return@Canvas
        if(!game.airborne && game.motion!=Motion.HELD){
            val shadowW=scale*90
            drawOval(Color.Black.copy(alpha=.32f),Offset(x-shadowW/2,y-7*scale),Size(shadowW,13*scale))
        }
        val l=game.frame*192;val t=game.motion.ordinal*224
        src.set(l,t,l+192,t+224)
        dest.set(x-96*scale,y-204*scale,x+96*scale,y+20*scale)
        drawIntoCanvas {
            val c=it.nativeCanvas
            c.withSave {
                if(game.facing<0)c.scale(-1f,1f,x,y)
                c.drawBitmap(art.sprite,src,dest,paint)
            }
        }
    }
}
@Composable
fun Hud(device:Device,light:Light,energy:Int,showRay:Boolean,compact:Boolean){
    val locale=androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val percent=remember(locale){NumberFormat.getPercentInstance(locale)}
    val time=remember(device.time,locale){java.text.SimpleDateFormat("HH:mm",locale).format(Date(device.time))}
    val title=stringResource(listOf(R.string.dawn,R.string.morning,R.string.day,R.string.sunset,R.string.evening,R.string.night)[light.ordinal])
    val shadow=Shadow(Color.Black,Offset(2f,4f),6f)
    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=if(compact)2.dp else 12.dp),
        horizontalArrangement=Arrangement.SpaceBetween){
        Column(Modifier.weight(1f)){
            if(!compact) Text(stringResource(R.string.app_name),color=Lime,letterSpacing=2.sp,
                fontFamily=StreetFont,fontSize=12.sp,style=TextStyle(shadow=shadow))
            Text(stringResource(R.string.district),color=Cream,fontFamily=StreetFont,
                fontSize=if(compact)18.sp else 25.sp,style=TextStyle(shadow=shadow))
            if(!compact)Row(verticalAlignment=Alignment.CenterVertically){
                Canvas(Modifier.size(13.dp)){
                    drawCircle(Peach,size.width*.34f)
                    drawLine(Peach,Offset(0f,size.height*.84f),Offset(size.width,size.height*.84f),1.dp.toPx())
                }
                Text(title,Modifier.padding(start=5.dp),color=Peach,fontSize=13.sp,style=TextStyle(shadow=shadow))
            }
        }
        Column(horizontalAlignment=Alignment.End){
            val text=TextStyle(fontFamily=StreetFont,fontSize=if(compact)23.sp else 34.sp,letterSpacing=1.sp)
            Box{
                Text(time,style=text.copy(drawStyle=Stroke(width=4.dp.value*androidx.compose.ui.platform.LocalDensity.current.density,
                    join=StrokeJoin.Round)),color=Color.Black,modifier=Modifier.clearAndSetSemantics{})
                Text(time,style=text,color=Cream)
            }
            Gauge(stringResource(if(device.charging)R.string.charging else R.string.battery),
                device.battery,if(device.charging)Peach else Color(0xFFFF725D),percent,false,compact)
            if(showRay && !compact)Gauge(stringResource(R.string.energy),energy,Lime,percent,true,false)
        }
    }
}
@Composable
private fun Gauge(label:String,value:Int,tint:Color,format:NumberFormat,bolt:Boolean,compact:Boolean){
    val caption=format.format(value/100.0)
    Row(Modifier.clearAndSetSemantics{contentDescription=label+" "+caption},verticalAlignment=Alignment.CenterVertically){
        Canvas(Modifier.size(14.dp)){
            val w=size.width
            if(bolt){
                val p=Path().apply {moveTo(.55f*w,.03f*w);lineTo(.16f*w,.57f*w);lineTo(.47f*w,.57f*w)
                    lineTo(.36f*w,w);lineTo(.87f*w,.36f*w);lineTo(.56f*w,.36f*w);close()}
                drawPath(p,tint)
            } else {
                drawRect(tint,Offset(0f,.26f*w),Size(.86f*w,.53f*w),style=Stroke(1.6.dp.toPx()))
                drawRect(tint,Offset(.88f*w,.42f*w),Size(.12f*w,.23f*w))
            }
        }
        Box(Modifier.padding(horizontal=5.dp).width(if(compact)45.dp else 72.dp).height(11.dp)
            .background(Color.Black).padding(2.dp)){
            Box(Modifier.fillMaxHeight().fillMaxWidth(value/100f).background(tint))
        }
        Text(caption,color=Cream,fontFamily=StreetFont,fontSize=11.sp,lineHeight=16.sp,
            textAlign=TextAlign.End,modifier=Modifier.widthIn(min=34.dp))
    }
}
