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

@Composable
fun MainButton(label:Int,click:()->Unit){
    val fx=Fx.current
    Button({fx?.play(Item.SELECT);click()},Modifier.fillMaxWidth().heightIn(min=50.dp),shape=RoundedCornerShape(2.dp)){
        Text(stringResource(label),fontFamily=PersonalFont.current ?: LabelFont,fontSize=16.sp,textAlign=TextAlign.Center)
    }
}
@Composable
fun Action(label:Int,click:()->Unit) {
    val fx=Fx.current
    TextButton(onClick={fx?.play(Item.SELECT);click()},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
        Text(stringResource(label),fontSize=16.sp,textAlign=TextAlign.Center)
    }
}
@Composable
fun GroveDialog(label:Int?,dismiss:()->Unit,custom:String?=null,body:@Composable ColumnScope.()->Unit){
    Dialog(onDismissRequest=dismiss){
        Column(Modifier.widthIn(max=440.dp).fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(Ink)
            .border(1.dp,Gold.copy(alpha=.28f),RoundedCornerShape(2.dp))
            .verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Image(painterResource(R.drawable.grove),null,Modifier.size(38.dp).clip(CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(custom ?: stringResource(requireNotNull(label)),color=Cream,fontFamily=PersonalFont.current ?: LabelFont,fontSize=21.sp)
            }
            HorizontalDivider(color=Soft.copy(alpha=.15f))
            body()
        }
    }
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
        Print(stringResource(title),32,Modifier.padding(start=15.dp),headerFont,lines=2)
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Apps(vm:HomeModel,apps:List<Entry>,choosing:Boolean,back:()->Unit,open:(Entry)->Unit,hold:(Entry)->Unit) {
    var search by remember { mutableStateOf("") }
    val o=Prefs.current
    val list=remember(apps,search,o.names){apps.filter{o.name(it).contains(search.trim(),true)||it.title.contains(search.trim(),true)||it.info.componentName.packageName.contains(search.trim(),true)}}
    val scroll=rememberLazyGridState()
    LaunchedEffect(search){scroll.scrollToItem(0)}
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Panel,Ink,Ink)))
        .safeDrawingPadding().imePadding().padding(horizontal=16.dp)){
        Header(if(choosing)R.string.choose_app else R.string.all_apps,back)
        OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,
            shape=RoundedCornerShape(2.dp),placeholder={Text(stringResource(R.string.search))},
            trailingIcon={if(search.isNotEmpty()) TextButton({search=""}){Text(stringResource(R.string.clear),fontSize=12.sp)}})
        if(!choosing)People(vm,search.trim())
        if(list.isEmpty()) {
            Text(stringResource(R.string.no_matches),Modifier.padding(22.dp),color=Soft)
            Action(R.string.refresh){vm.refresh()}
        } else LazyVerticalGrid(GridCells.Adaptive(82.dp),Modifier.weight(1f),state=scroll,
            contentPadding=PaddingValues(vertical=15.dp)){
            items(list,key={it.key}){e->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp))
                    .combinedClickable(onClick={open(e)},onLongClick={if(choosing)open(e)else hold(e)})
                    .padding(horizontal=3.dp,vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    AppLogo(vm,e,listOf(48,57,65)[o.icons].dp)
                    Print(o.name(e),13,Modifier.padding(top=3.dp).heightIn(min=36.dp),lines=2,center=true)
                }
            }
        }
    }
}
@Composable
private fun Group(label:Int,body:@Composable ColumnScope.()->Unit){
    Row(Modifier.padding(top=14.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically){
        Sticker(when(label){
            R.string.companion->4
            R.string.sound_group->9
            R.string.access->10
            R.string.appearance->23
            R.string.language->12
            else->31
        },Modifier.size(39.dp))
        Print(stringResource(label),25,Modifier.padding(start=9.dp),headerFont,Gold,lines=2)
    }
    HorizontalDivider(thickness=2.dp,color=Gold)
    Column(Modifier.fillMaxWidth().background(Ink.copy(alpha=.80f)).padding(horizontal=15.dp,vertical=10.dp),
        verticalArrangement=Arrangement.spacedBy(6.dp),content=body)
}
@Composable
fun Toggle(label:Int,value:Boolean,write:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).clickable{write(!value)},
        verticalAlignment=Alignment.CenterVertically){
        Text(stringResource(label),Modifier.weight(1f),fontSize=16.sp)
        Text(stringResource(if(value)R.string.yes else R.string.no),color=if(value)Gold else Soft,
            modifier=Modifier.padding(start=10.dp).semantics{selected=value},fontFamily=PersonalFont.current ?: StreetFont)
    }
}
@Composable
private fun Select(label:Int?,selected:Int,choices:List<Int>,write:(Int)->Unit) {
    if(label!=null)Text(stringResource(label),Modifier.padding(top=6.dp))
    Row(Modifier.fillMaxWidth().background(Ink,RoundedCornerShape(2.dp)).padding(4.dp)) {
        choices.forEachIndexed { index,id->
            val chosen=index==selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(2.dp)).background(if(chosen)Gold else Ink)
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
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Ink,Panel.copy(alpha=.75f),Ink)))
        .safeDrawingPadding().padding(horizontal=18.dp)){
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
                Toggle(R.string.retro,o.retro){v->vm.change{it.copy(retro=v)}}
                Select(R.string.icon_size,o.icons,sizes){v->vm.change{it.copy(icons=v)}}
            }
            Group(R.string.sound_group){SoundSettings(vm,o)}
            Group(R.string.access){LocationAndPeople(vm,o)}
            Group(R.string.companion){
                Toggle(R.string.show_ray,o.character){v->vm.change{it.copy(character=v)}}
                if(o.character){
                    Toggle(R.string.auto_jump,o.autoJump){v->vm.change{it.copy(autoJump=v)}}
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
                textAlign=TextAlign.Center,fontFamily=PersonalFont.current ?: LabelFont,fontSize=13.sp,color=Peach)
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
        val body=remember{ctx.assets.list("licenses").orEmpty().joinToString("\n"){name->
            ctx.assets.open("licenses/"+name).bufferedReader().use{it.readText()}
        }}
        body.chunked(3200).forEach{Text(it,color=Soft,fontSize=12.sp,lineHeight=17.sp)}
        Action(R.string.close){license=false}
    }
}
