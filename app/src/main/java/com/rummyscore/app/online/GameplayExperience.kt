package com.rummyscore.app.online

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rummyscore.app.R
import java.util.concurrent.ConcurrentHashMap

internal data class GameplayPreferences(val sound:Boolean=false,val music:Boolean=false,
    val haptics:Boolean=false,val animations:Boolean=true,val dealer:Boolean=true)

@Composable internal fun rememberGameplayPreferences(): Pair<GameplayPreferences,(String,Boolean)->Unit> {
    val context=LocalContext.current
    val store=remember(context) {context.getSharedPreferences("gameplay_experience_v1",Context.MODE_PRIVATE)}
    fun read()=GameplayPreferences(store.getBoolean("sound",false),store.getBoolean("music",false),
        store.getBoolean("haptics",false),store.getBoolean("animations",true),store.getBoolean("dealer",true))
    var value by remember(store) {mutableStateOf(read())}
    DisposableEffect(store) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener {_,_->value=read()}
        store.registerOnSharedPreferenceChangeListener(listener)
        onDispose {store.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    return value to {key,enabled->store.edit().putBoolean(key,enabled).apply()}
}

@Composable internal fun GameplaySettingsDialog(value:GameplayPreferences,change:(String,Boolean)->Unit,
    close:()->Unit, rules:()->Unit, profile:()->Unit, rooms:()->Unit, practice:Boolean,dealerAvailable:Boolean=true) {
    AlertDialog(onDismissRequest=close,containerColor=TableColors.Navy,title={Text("Table settings",color=TableColors.Gold)},
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            listOf(Triple("sound","Sound effects",value.sound),Triple("music","Background music",value.music),
                Triple("haptics","Vibration",value.haptics),Triple("animations","Gameplay animations",value.animations),
                Triple("dealer","Show dealer",value.dealer)).filter {it.first!="dealer" || dealerAvailable}.forEach { (key,label,on)->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f),color=TableColors.White)
                    Switch(on,{change(key,it)},modifier=Modifier.semantics {contentDescription=label})
                }
            }
            TextButton({close();rules()}) {Text("Game rules",color=TableColors.Gold)}
            if(!practice)TextButton({close();profile()}) {Text("Player profile",color=TableColors.Gold)}
            TextButton({close();rooms()}) {Text(if(practice)"Practice menu" else "Return to rooms",color=TableColors.Gold)}
        }},confirmButton={TextButton(close){Text("Done",color=TableColors.Gold)}})
}

internal class TableAudio(context:Context) {
    private val pool=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val loaded=ConcurrentHashMap.newKeySet<Int>()
    private val ids=mapOf("deal" to R.raw.table_deal,"draw" to R.raw.table_draw,"discard" to R.raw.table_discard,
        "turn" to R.raw.table_turn,"warning" to R.raw.table_warning,"win" to R.raw.table_win,"tap" to R.raw.table_tap)
        .mapValues {pool.load(context,it.value,1)}
    init {pool.setOnLoadCompleteListener {_,id,status->if(status==0)loaded.add(id)}}
    fun play(kind:String) {ids[kind]?.takeIf {it in loaded}?.let {pool.play(it,.32f,.32f,1,0,1f)}}
    fun close()=pool.release()
}

@Composable internal fun rememberTableFeedback(preferences:GameplayPreferences):(String)->Unit {
    val context=LocalContext.current;val view=LocalView.current;val owner=LocalLifecycleOwner.current
    val audio=remember(context){TableAudio(context)}
    var foreground by remember {mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver {_,_->foreground=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)}
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer);audio.close()}
    }
    DisposableEffect(preferences.music,foreground,context) {
        val music=if(preferences.music && foreground)MediaPlayer.create(context,R.raw.table_ambient)?.apply {
            isLooping=true;setVolume(.08f,.08f);start()
        } else null
        onDispose {music?.release()}
    }
    return {kind->if(foreground) {
        if(preferences.sound)audio.play(kind)
        if(preferences.haptics && kind in listOf("draw","discard","turn","win"))
            view.performHapticFeedback(if(kind=="win")HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
    }}
}
