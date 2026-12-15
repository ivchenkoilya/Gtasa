package life.grove

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog

val Ink=Color(0xFF101814)
val Panel=Color(0xFF1F2C25)
val Lime=Color(0xFFABED71)
val Cream=Color(0xFFF7F1DC)
val Peach=Color(0xFFFFB564)
val Soft=Color(0xFFBECCC2)
val StreetFont=FontFamily(Font(R.font.russo_one))

@Composable
fun MainButton(label:Int,click:()->Unit){
    Button(click,Modifier.fillMaxWidth().heightIn(min=50.dp),shape=RoundedCornerShape(15.dp)){
        Text(stringResource(label),fontFamily=StreetFont,fontSize=16.sp,textAlign=TextAlign.Center)
    }
}
@Composable
fun Action(label:Int,click:()->Unit) {
    TextButton(onClick=click,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
        Text(stringResource(label),fontSize=16.sp,textAlign=TextAlign.Center)
    }
}
@Composable
fun GroveDialog(label:Int?,dismiss:()->Unit,custom:String?=null,body:@Composable ColumnScope.()->Unit){
    Dialog(onDismissRequest=dismiss){
        Column(Modifier.widthIn(max=440.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Ink)
            .border(1.dp,Lime.copy(alpha=.28f),RoundedCornerShape(26.dp))
            .verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Image(painterResource(R.drawable.grove),null,Modifier.size(38.dp).clip(CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(custom ?: stringResource(requireNotNull(label)),color=Cream,fontFamily=StreetFont,fontSize=21.sp)
            }
            HorizontalDivider(color=Soft.copy(alpha=.15f))
            body()
        }
    }
}
@Composable
fun AppLogo(vm:HomeModel,e:Entry,size:Dp){
    val icon by produceState<ImageBitmap?>(null,e) { value=vm.icon(e).asImageBitmap() }
    val img=icon
    if(img==null)Spacer(Modifier.size(size))
    else Image(img,null,Modifier.size(size))
}
@Composable
private fun Header(title:Int,back:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        val label=stringResource(R.string.back)
        Box(Modifier.size(48.dp).clip(CircleShape).background(Panel).clickable(onClick=back)
            .semantics{contentDescription=label},contentAlignment=Alignment.Center) {
            Canvas(Modifier.size(22.dp)){
                val c=center
                val dx=size.width*.32f
                drawLine(Cream,c.copy(x=c.x-dx),c.copy(x=c.x+dx),2.dp.toPx(),StrokeCap.Round)
                for(d in listOf(-1,1))drawLine(Cream,c.copy(x=c.x-dx),c.copy(y=c.y+d*dx),2.dp.toPx(),StrokeCap.Round)
            }
        }
        Text(stringResource(title),Modifier.padding(start=16.dp),color=Cream,fontFamily=StreetFont,fontSize=25.sp)
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Apps(vm:HomeModel,apps:List<Entry>,choosing:Boolean,back:()->Unit,open:(Entry)->Unit,hold:(Entry)->Unit) {
    var search by remember { mutableStateOf("") }
    val list=remember(apps,search){apps.filter{it.title.contains(search.trim(),true)||it.info.componentName.packageName.contains(search.trim(),true)}}
    val scroll=rememberLazyGridState()
    LaunchedEffect(search){scroll.scrollToItem(0)}
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Panel,Ink,Ink)))
        .safeDrawingPadding().imePadding().padding(horizontal=16.dp)){
        Header(if(choosing)R.string.choose_app else R.string.all_apps,back)
        OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,
            shape=RoundedCornerShape(18.dp),placeholder={Text(stringResource(R.string.search))},
            trailingIcon={if(search.isNotEmpty()) TextButton({search=""}){Text(stringResource(R.string.clear),fontSize=12.sp)}})
        if(list.isEmpty()) {
            Text(stringResource(R.string.no_matches),Modifier.padding(22.dp),color=Soft)
            Action(R.string.refresh){vm.refresh()}
        } else LazyVerticalGrid(GridCells.Adaptive(86.dp),Modifier.weight(1f),state=scroll,
            contentPadding=PaddingValues(vertical=15.dp)){
            items(list,key={it.key}){e->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .combinedClickable(onClick={open(e)},onLongClick={if(choosing)open(e)else hold(e)})
                    .padding(horizontal=3.dp,vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    AppLogo(vm,e,50.dp)
                    Text(e.title,Modifier.padding(top=6.dp),color=Cream,maxLines=2,minLines=2,
                        fontSize=12.sp,lineHeight=15.sp,textAlign=TextAlign.Center,overflow=TextOverflow.Ellipsis)
                }
            }
        }
    }
}
@Composable
private fun Group(label:Int,body:@Composable ColumnScope.()->Unit){
    Text(stringResource(label),Modifier.padding(top=18.dp,bottom=9.dp),color=Lime,fontFamily=StreetFont,fontSize=17.sp)
    Column(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(20.dp)).padding(horizontal=15.dp,vertical=10.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp),content=body)
}
@Composable
private fun Toggle(label:Int,value:Boolean,write:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).clickable{write(!value)},
        verticalAlignment=Alignment.CenterVertically){
        Text(stringResource(label),Modifier.weight(1f),fontSize=16.sp)
        Switch(checked=value,onCheckedChange=write)
    }
}
@Composable
private fun Select(label:Int?,selected:Int,choices:List<Int>,write:(Int)->Unit) {
    if(label!=null)Text(stringResource(label),Modifier.padding(top=6.dp))
    Row(Modifier.fillMaxWidth().background(Ink,RoundedCornerShape(14.dp)).padding(4.dp)) {
        choices.forEachIndexed { index,id->
            val chosen=index==selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if(chosen)Lime else Ink)
                .clickable{write(index)}.semantics{this.selected=chosen}.heightIn(min=48.dp).padding(2.dp),
                contentAlignment=Alignment.Center){
                Text(stringResource(id),fontSize=13.sp,lineHeight=16.sp,color=if(chosen)Ink else Cream,
                    textAlign=TextAlign.Center,fontWeight=FontWeight.Bold)
            }
        }
    }
}
@Composable
fun SettingsPanel(vm:HomeModel,o:Options,isDefault:Boolean,requestHome:()->Unit,back:()->Unit){
    var reset by remember{mutableStateOf(false)}
    var license by remember{mutableStateOf(false)}
    val sizes=listOf(R.string.small,R.string.medium,R.string.large)
    val languages=listOf("","ru","en")
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=18.dp)){
        Header(R.string.settings,back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())){
            if(isDefault)Text(stringResource(R.string.default_home),Modifier.padding(bottom=12.dp),color=Soft)
            MainButton(if(isDefault)R.string.home_settings else R.string.home,requestHome)
            Group(R.string.language){
                Select(null,languages.indexOf(o.language),listOf(R.string.system,R.string.ru,R.string.en)){v->
                    vm.change{it.copy(language=languages[v])}
                }
            }
            Group(R.string.appearance){
                Toggle(R.string.show_hud,o.hud){v->vm.change{it.copy(hud=v)}}
                Toggle(R.string.show_labels,o.labels){v->vm.change{it.copy(labels=v)}}
                Select(R.string.icon_size,o.icons,sizes){v->vm.change{it.copy(icons=v)}}
            }
            Group(R.string.companion){
                Toggle(R.string.show_ray,o.character){v->vm.change{it.copy(character=v)}}
                if(o.character){
                    Select(R.string.ray_size,o.size,sizes){v->vm.change{it.copy(size=v)}}
                    Select(R.string.speed,o.speed,listOf(R.string.slow,R.string.normal,R.string.fast)){v->vm.change{it.copy(speed=v)}}
                }
                Toggle(R.string.power,o.saver){v->vm.change{it.copy(saver=v)}}
                Text(stringResource(R.string.saver_note),color=Soft,fontSize=14.sp)
            }
            Group(R.string.controls){
                Text(stringResource(R.string.hint),color=Cream)
                Text(stringResource(R.string.ray_hint),color=Soft)
            }
            Text(stringResource(R.string.privacy),Modifier.padding(vertical=16.dp),color=Soft,fontSize=14.sp)
            Action(R.string.reset){reset=true}
            Action(R.string.credits){license=true}
            Text(stringResource(R.string.version),Modifier.fillMaxWidth().padding(vertical=20.dp),
                textAlign=TextAlign.Center,fontFamily=StreetFont,fontSize=13.sp,color=Peach)
        }
    }
    if(reset)GroveDialog(R.string.reset,{reset=false}){
        Text(stringResource(R.string.reset_confirm))
        MainButton(R.string.confirm){vm.reset();reset=false}
        Action(R.string.cancel){reset=false}
    }
    if(license)GroveDialog(R.string.credits,{license=false}){
        Text(stringResource(R.string.credit_text))
        val ctx=LocalContext.current
        val body=remember{ctx.assets.open("licenses/RussoOne.txt").bufferedReader().use{it.readText()}}
        Text(body,color=Soft,fontSize=12.sp,lineHeight=17.sp)
        Action(R.string.close){license=false}
    }
}
