package life.grove

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint as NativePaint
import android.graphics.RectF
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

val Ink=Color(0xFF100F12)
val Panel=Color(0xFF282229)
val Gold=Color(0xFFFFB343)
val Cream=Color(0xFFFFF1D3)
val Peach=Color(0xFFFF9252)
val Soft=Color(0xFFDBCBB8)
val StreetFont=FontFamily(Font(R.font.russo_one))
val Brand=FontFamily(Font(R.font.unifrakturcook))
private val RuFont=FontFamily(Font(R.font.ruslandisplay))
val Numbers=FontFamily(Font(R.font.rubikmonoone))
@OptIn(ExperimentalTextApi::class)
val LabelFont=FontFamily(Font(R.font.tektur,variationSettings=FontVariation.Settings(
    FontVariation.weight(780),FontVariation.width(85f))))
val PersonalFont=staticCompositionLocalOf<FontFamily?>{null}
val Tray=staticCompositionLocalOf<ImageBitmap?>{null}
val Prefs=compositionLocalOf{Options()}
val headerFont:FontFamily @Composable get()=PersonalFont.current ?:
    if(LocalConfiguration.current.locales[0].language=="ru") RuFont else Brand

fun streetType(f:FontFamily):Typography{
    fun label(s:Int)=TextStyle(fontFamily=f,fontSize=s.sp,lineHeight=(s+5).sp,color=Color.Unspecified)
    return Typography(label(46),label(38),label(33),label(31),label(28),label(24),
        label(22),label(18),label(15),label(16),label(14),label(12),label(15),label(13),label(11))
}

@Composable
fun Print(text:String,sp:Int,modifier:Modifier=Modifier,family:FontFamily=LabelFont,
          tone:Color=Cream,edge:Float=2.6f,lines:Int=1,center:Boolean=false) {
    val style=TextStyle(fontFamily=PersonalFont.current ?: family,fontSize=sp.sp,lineHeight=(sp+5).sp,
        textAlign=if(center)TextAlign.Center else TextAlign.Start)
    val weight=with(LocalDensity.current){edge.dp.toPx()}
    Box(modifier){
        Text(text,Modifier.clearAndSetSemantics{},color=Color.Black,maxLines=lines,overflow=TextOverflow.Ellipsis,
            style=style.copy(drawStyle=Stroke(width=weight,join=StrokeJoin.Round)))
        Text(text,color=tone,maxLines=lines,overflow=TextOverflow.Ellipsis,style=style)
    }
}

@Composable
fun rememberTray():ImageBitmap? {
    val ctx=LocalContext.current.applicationContext
    val icons by produceState<ImageBitmap?>(null,ctx){
        value=withContext(Dispatchers.IO){ctx.assets.open("stickers.webp").use{
            BitmapFactory.decodeStream(it)!!.asImageBitmap()
        }}
    }
    return icons
}

@Composable
fun Sticker(id:Int,modifier:Modifier){
    val sheet=Tray.current
    val pixel=Prefs.current.retro
    Canvas(modifier){
        if(sheet!=null)drawImage(sheet,IntOffset(id%4*128,id/4*128),IntSize(128,128),
            dstSize=IntSize(size.width.toInt(),size.height.toInt()),
            filterQuality=if(pixel)FilterQuality.None else FilterQuality.Low)
    }
}

private val styles=listOf(
    "pentastic|goodlock|themepark|sketch" to 23, "gallery|галерея" to 1,
    "google.android.apps.photos|фото" to 6, "settings|настройки" to 0,
    "calendar|календар" to 2, "clock|alarm|часы" to 3,
    "dialer|телефон|phoneapp" to 16, "contact|контакты" to 17,
    "telegram|телеграм" to 14,"messag|whatsapp|mms|сообщения" to 5,
    "camera|камера" to 6, "vending|store|market|пятёрочка|пятерочка|pyaterochka|ozon" to 7,
    "myfiles|documentsui|files|файлы" to 8, "yandex.music|яндекс музыка|я.музыка" to 9,
    "spotify|music|музыка" to 27,"maps|карты|navigator|2gis" to 10,
    "notes|заметки|memo" to 11,"chrome|internet|browser|firefox|браузер" to 12,
    "youtube|video|видео" to 13,"googlequicksearchbox|поиск" to 15,
    "calculator|калькулятор" to 18,"mail|почта" to 19,"game|игры" to 20,
    "headphone|buds|player" to 21, "weather|погода" to 22,
    "wallet|bank|банк|сбер|кошел" to 24,"нетфликс|netflix|кино|телевизор" to 25,
    "battery|аккумулятор" to 28,"flashlight|фонарик" to 29,"taxi|такси" to 30,
    "equalizer|soundassistant" to 31
).map{Regex(it.first) to it.second}

fun Entry.artwork():Int? {
    val description=(info.componentName.packageName+" "+title).lowercase()
    return styles.firstOrNull{it.first.containsMatchIn(description)}?.second
}
fun Options.name(e:Entry)=names[e.key] ?: e.title

// Off the UI thread, once per cache entry. Maintain the app's silhouette and local contrast.
fun printIcon(input:Bitmap,key:String):Bitmap {
    val size=96
    val rgb=IntArray(size*size)
    input.getPixels(rgb,0,size,0,0,size,size)
    val accent=intArrayOf(0xEF7936,0xF6B63F,0x869FC8,0xDF5442,0xCB9974)[Math.floorMod(key.hashCode(),5)]
    for(i in rgb.indices){
        val px=rgb[i]
        val l=((px shr 16 and 255)*30+(px shr 8 and 255)*59+(px and 255)*11)/100
        val ink=when{l<50->0x110F12;l<100->0x483434;l<170->accent;l<215->0xE9BC84;else->0xFFF2D6}
        rgb[i]=(px and -0x1000000) or ink
    }
    val poster=Bitmap.createBitmap(rgb,size,size,Bitmap.Config.ARGB_8888)
    val out=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
    val c=NativeCanvas(out)
    val p=NativePaint(NativePaint.ANTI_ALIAS_FLAG)
    c.rotate(-6f,64f,64f)
    for((inset,col) in listOf(6f to 0xff100f12,9f to 0xfffff1d3,13f to 0xff100f12)){
        p.color=col.toInt()
        c.drawRoundRect(RectF(inset,inset,128-inset,128-inset),24f,24f,p)
    }
    c.drawBitmap(poster,16f,16f,p)
    return out
}

@Composable
fun AppLogo(vm:HomeModel,e:Entry,size:Dp){
    val auto=remember(e){e.artwork()}
    val id=Prefs.current.custom[e.key] ?: auto
    if(id!=null)Sticker(id,Modifier.size(size))
    else {
        val icon by produceState<ImageBitmap?>(null,e) { value=vm.icon(e).asImageBitmap() }
        val img=icon
        if(img==null)Spacer(Modifier.size(size))
        else Image(img,null,Modifier.size(size),filterQuality=FilterQuality.None)
    }
}

@Composable
fun EditIcon(vm:HomeModel,o:Options,e:Entry,close:()->Unit){
    var name by remember{mutableStateOf(o.name(e))}
    var icon by remember{mutableStateOf(o.custom[e.key])}
    GroveDialog(R.string.customize,close){
        OutlinedTextField(name,{name=it.take(60)},singleLine=true,label={Text(stringResource(R.string.caption))})
        repeat(8){row->
            Row(Modifier.fillMaxWidth()){
                repeat(4){col->
                    val id=row*4+col
                    val desc=stringResource(R.string.icon_number,id+1)
                    Sticker(id,Modifier.weight(1f).aspectRatio(1f)
                        .background(if(id==icon)Gold else Ink).clickable{icon=id}
                        .semantics{contentDescription=desc;selected=id==icon}.padding(3.dp))
                }
            }
        }
        MainButton(R.string.apply_changes){
            vm.change{a->a.copy(
                custom=icon?.let{a.custom+(e.key to it)} ?: (a.custom-e.key),
                names=if(name.isBlank() || name.trim()==e.title)a.names-e.key else a.names+(e.key to name.trim()))}
            close()
        }
        Action(R.string.automatic){name=e.title;icon=null}
        Action(R.string.cancel,close)
    }
}
