/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rvc.app.soundboard.SoundboardLibrary
import com.rvc.app.soundboard.SoundboardMode
import com.rvc.app.vinyl.LocalTrackStreamer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

/** Audio controls; UI polls vinyl consumption at 10Hz, playback thread publishes no StateFlow. */
@Composable
fun AudioExperiencePanel(modifier:Modifier=Modifier,onApplyCalibration:(VoiceAutoCalibrator.Plan)->Unit={},canCalibrate:Boolean=true,vm:RvcViewModel?=null) {
    val context=LocalContext.current
    val f0Backend = vm?.f0BackendSetting?.collectAsStateWithLifecycle()?.value ?: "rmvpe"
    val scope=rememberCoroutineScope()
    val library=remember(context){SoundboardLibrary(context,AudioMixBus.soundboard)}
    val vinyl=remember(context){AudioMixBus.ensureVinyl(context.applicationContext)}
    var selectedSlot by remember{mutableIntStateOf(0)}
    var consumed by remember{mutableLongStateOf(0L)}
    var trackVolume by remember{mutableStateOf(vinyl.volume)}
    var loopTrack by remember{mutableStateOf(false)}
    var localTrackTitle by remember{mutableStateOf(AudioMixBus.vinylTitle)}
    val vinylRotation = ((consumed.toDouble()/LocalTrackStreamer.SAMPLE_RATE*198.0)%360.0).toFloat()
    var vadEnabled by remember{mutableStateOf(AudioMixBus.vad.enabled)}
    var ambientPct by remember{mutableFloatStateOf(AudioMixBus.ambient.percent)}
    var targetCenterHz by remember{mutableIntStateOf(210)}
    var calibrationPlans by remember{mutableStateOf<List<VoiceAutoCalibrator.Plan>>(emptyList())}
    var calibrationStatus by remember{mutableStateOf("念一段 3 秒语音，自动生成三套声纹参数")}
    var externalTrack by remember{mutableStateOf<com.rvc.app.vinyl.VinylMediaBridge.SystemTrack?>(null)}
    val albumArt = remember(externalTrack?.albumArtBytes) { externalTrack?.albumArtBytes?.let { android.graphics.BitmapFactory.decodeByteArray(it,0,it.size)?.asImageBitmap() } }
    val mediaBridge=remember(context){com.rvc.app.vinyl.VinylMediaBridge(context)}
    val vadModel=remember(context){com.rvc.app.nativeengine.NativeModelStore().resolveSileroVad(context.filesDir)}
    val effectPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){runCatching{context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)};scope.launch(Dispatchers.IO){runCatching{library.import(selectedSlot,uri)}}}
    }
    val trackPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){runCatching{context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)};scope.launch(Dispatchers.IO){
            runCatching{vinyl.loadTrack(uri)}
            val name=runCatching{context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use{c->if(c.moveToFirst())c.getString(0) else null}}.getOrNull() ?: "本地伴奏"
            kotlinx.coroutines.withContext(Dispatchers.Main){localTrackTitle=name;AudioMixBus.vinylTitle=name}
        }}
    }
    LaunchedEffect(vinyl){while(true){consumed=vinyl.consumedSamples;delay(100)}}
    Column(modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text("音效板 / 语音包",fontSize=14.sp,color=GlassPalette.Ink)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(3.dp)){for(i in 0..3)TextButton(text=if(i==selectedSlot)"槽位 ${i+1} · 选中" else "槽位 ${i+1}",onClick={selectedSlot=i;effectPicker.launch(arrayOf("audio/*"))})}
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            TextButton(text="叠加试播",onClick={library.play(selectedSlot,SoundboardMode.OVERLAY)})
            TextButton(text="压麦试播",onClick={library.play(selectedSlot,SoundboardMode.DUCK)})
            TextButton(text="停止全部",onClick=library::stopAll)
        }
        Text("RNNoise 残差环境音",fontSize=14.sp,color=GlassPalette.Ink)
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text("默认关闭 · 推荐 8%–15%",fontSize=11.sp,color=GlassPalette.Ink2,modifier=Modifier.weight(1f))
            GlassSwitch(on=ambientPct>0f,onChange={enabled->ambientPct=if(enabled) .12f else 0f;AudioMixBus.ambient.percent=ambientPct})
        }
        Slider(value=ambientPct,onValueChange={ambientPct=it;AudioMixBus.ambient.percent=it},valueRange=0f..0.25f,modifier=Modifier.fillMaxWidth())
        Text("Silero VAD 智能人声门限（可选）",fontSize=14.sp,color=GlassPalette.Ink)
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text(if(vadModel!=null)"SHA-256 验证模型已就绪" else "无模型时回退实例级能量门",fontSize=11.sp,color=GlassPalette.Ink2,modifier=Modifier.weight(1f))
            GlassSwitch(on=vadEnabled,onChange={enabled->
                vadEnabled=enabled; AudioMixBus.vad.enabled=enabled
                if(enabled && vadModel!=null) scope.launch(Dispatchers.IO){ runCatching{ AudioMixBus.loadVadModel(vadModel) } }
            })
        }
        Text("一键声纹自标定 · 目标音域 ${targetCenterHz}Hz",fontSize=14.sp,color=GlassPalette.Ink)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            listOf("萝莉" to 245,"女声" to 210,"少年" to 160,"磁性男" to 115).forEach { (label,hz)->
                TextButton(text=if(targetCenterHz==hz)"$label ${hz}Hz · 选中" else "$label ${hz}Hz",onClick={targetCenterHz=hz})
            }
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text(calibrationStatus,fontSize=11.sp,color=GlassPalette.Ink2,modifier=Modifier.weight(1f))
            TextButton(text=if(canCalibrate)"录 3 秒" else "引擎运行中",onClick={
                val selectedTargetCenterHz=targetCenterHz.toFloat()
                if(canCalibrate) scope.launch(Dispatchers.IO) {
            val result=runCatching {
                        val captured=VoiceCalibrationCapture.record3Seconds(context)
                        val estimate=VoiceCalibrationF0.estimate(context.filesDir,captured,f0Backend)
                        estimate to VoiceAutoCalibrator.calibrate(estimate.frames,selectedTargetCenterHz)
                    }
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        result.onSuccess { (estimate,calibration)->calibrationPlans=calibration.plans;calibrationStatus="${estimate.backend} · f0 %.0f Hz · 应用后写入音色参数".format(calibration.medianF0) }
                            .onFailure { calibrationStatus="校准失败：${it.message?:it.javaClass.simpleName}" }
                    }
                }
            })
        }
        if(calibrationPlans.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            calibrationPlans.forEach { plan -> TextButton(text="${plan.title} · ${"%+d".format(plan.pitchShift)} st",onClick={onApplyCalibration(plan)}) }
        }
        Text("黑胶 / 本地伴奏",fontSize=14.sp,color=GlassPalette.Ink)
        Text("已播放 ${consumed/48_000}s / ${if(vinyl.durationMs>0)vinyl.durationMs/1000 else "--"}s · 1MiB SPSC 缓存 · 选中 ${if(loopTrack)"单曲循环" else "不循环"}",fontSize=11.sp,color=GlassPalette.Ink2)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text("伴奏音量",fontSize=11.sp,color=GlassPalette.Ink2)
            Slider(value=trackVolume,onValueChange={trackVolume=it;vinyl.changeVolume(it)},valueRange=0f..1f,modifier=Modifier.weight(1f))
            GlassSwitch(on=loopTrack,onChange={loopTrack=it;vinyl.setLooping(it)})
            Text("循环",fontSize=10.sp,color=GlassPalette.Ink2)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
            TextButton(text="选择本地伴奏",onClick={trackPicker.launch(arrayOf("audio/*"))})
            TextButton(text="播放",onClick=vinyl::play)
            TextButton(text="暂停",onClick=vinyl::pause)
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(72.dp).graphicsLayer { rotationZ=vinylRotation }, contentAlignment=androidx.compose.ui.Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(72.dp)) {
                    drawCircle(androidx.compose.ui.graphics.Color(0xFF10131A),radius=size.minDimension*.49f)
                    for(r in floatArrayOf(.28f,.34f,.40f,.46f)) drawCircle(androidx.compose.ui.graphics.Color.White.copy(alpha=.14f),radius=size.minDimension*r,style=androidx.compose.ui.graphics.drawscope.Stroke(width=1.dp.toPx()))
                    drawCircle(GlassPalette.Primary,radius=size.minDimension*.14f)
                    drawCircle(androidx.compose.ui.graphics.Color.White,radius=size.minDimension*.025f)
                }
                albumArt?.let { androidx.compose.foundation.Image(bitmap=it,contentDescription="专辑封面",contentScale=androidx.compose.ui.layout.ContentScale.Crop,modifier=Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape)) }
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Text(localTrackTitle,fontSize=12.sp,color=GlassPalette.Ink,maxLines=1)
                Text(externalTrack?.let { "${it.title} · ${it.artist}" } ?: "本地流式伴奏 · ${consumed/48_000}s",fontSize=10.sp,color=GlassPalette.Ink2,maxLines=1)
            }
        }
        Text("系统播放器联动",fontSize=14.sp,color=GlassPalette.Ink)
        Text(externalTrack?.let { "${it.title} · ${it.artist}" } ?: "未授权或暂无活跃 MediaSession · 本地伴奏仍可用",fontSize=11.sp,color=GlassPalette.Ink2)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            TextButton(text="授权系统媒体访问",onClick={context.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))})
            TextButton(text="读取当前播放器",onClick={scope.launch(Dispatchers.IO){val state=mediaBridge.currentTrack();kotlinx.coroutines.withContext(Dispatchers.Main){externalTrack=state}}})
            TextButton(text="上一曲",onClick=mediaBridge::previous)
            TextButton(text="播放 / 暂停",onClick=mediaBridge::playPause)
            TextButton(text="下一曲",onClick=mediaBridge::next)
        }
        Text("系统播放器联动需用户在系统设置中授权通知访问；未授权时静默降级纯本地模式，不读取通知内容。",fontSize=10.sp,color=GlassPalette.Ink2)
    }
}
