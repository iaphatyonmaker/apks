package com.example.poweramppulseplayer

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val uri: Uri
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF07080C)) {
                PowerampPulseScreen()
            }
        }
    }
}

@Composable
fun PowerampPulseScreen() {
    val context = LocalContext.current
    val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPerm) == PackageManager.PERMISSION_GRANTED)
    }
    var hasMicPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    var tracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var currentIdx by remember { mutableIntStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var showList by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(1L) }
    var liveLevel by remember { mutableFloatStateOf(0f) }
    var waveSamples by remember { mutableStateOf(FloatArray(64) { 0f }) }

    val player = remember { MediaPlayer() }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasAudioPerm = ok
        if (ok) tracks = loadTracks(context)
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasMicPerm = ok
    }

    LaunchedEffect(hasAudioPerm) {
        if (hasAudioPerm && tracks.isEmpty()) tracks = loadTracks(context)
    }

    DisposableEffect(isPlaying, hasMicPerm, currentIdx) {
        var visualizer: Visualizer? = null
        if (isPlaying && hasMicPerm && currentIdx >= 0) {
            try {
                visualizer = Visualizer(player.audioSessionId).apply {
                    captureSize = Visualizer.getCaptureSizeRange()[1]
                    setDataCaptureListener(
                        object : Visualizer.OnDataCaptureListener {
                            override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                                if (waveform == null || waveform.isEmpty()) return
                                val out = FloatArray(64)
                                var sum = 0f
                                val step = (waveform.size / 64).coerceAtLeast(1)
                                for (i in 0 until 64) {
                                    val idx = (i * step).coerceAtMost(waveform.lastIndex)
                                    val s = ((waveform[idx].toInt() and 0xFF) - 128) / 128f
                                    out[i] = s
                                    sum += abs(s)
                                }
                                waveSamples = out
                                val avg = (sum / 64f) * 2.2f
                                liveLevel = (liveLevel * 0.65f + avg.coerceIn(0f, 1f) * 0.35f).coerceIn(0.05f, 1f)
                            }
                            override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
                        },
                        Visualizer.getMaxCaptureRate(),
                        true,
                        false
                    )
                    enabled = true
                }
            } catch (_: Exception) {
                visualizer = null
            }
        } else {
            liveLevel = 0f
        }
        onDispose {
            try {
                visualizer?.enabled = false
                visualizer?.release()
            } catch (_: Exception) {}
        }
    }

    fun playAt(index: Int) {
        if (index !in tracks.indices) return
        currentIdx = index
        try {
            player.reset()
            player.setDataSource(context, tracks[index].uri)
            player.prepare()
            player.start()
            durMs = player.duration.coerceAtLeast(1).toLong()
            posMs = 0L
            isPlaying = true
        } catch (_: Exception) {
            isPlaying = false
        }
    }

    fun togglePlay() {
        if (currentIdx !in tracks.indices) {
            if (tracks.isNotEmpty()) playAt(0)
            return
        }
        try {
            if (player.isPlaying) {
                player.pause()
                isPlaying = false
            } else {
                player.start()
                isPlaying = true
            }
        } catch (_: Exception) {
            isPlaying = false
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            try {
                if (player.isPlaying) {
                    posMs = player.currentPosition.toLong()
                    durMs = player.duration.coerceAtLeast(1).toLong()
                }
            } catch (_: Exception) {}
            delay(180L)
        }
    }

    DisposableEffect(Unit) {
        player.setOnCompletionListener {
            if (tracks.isNotEmpty()) playAt((currentIdx + 1) % tracks.size) else isPlaying = false
        }
        onDispose { player.release() }
    }

    val current = tracks.getOrNull(currentIdx)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("POWERAMP PULSE", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text(
                    if (isPlaying) "Visualizador tricolor activo" else "Motor de audio listo",
                    color = Color(0xFFA0A8C0),
                    fontSize = 12.sp
                )
            }
            Surface(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { showList = !showList },
                color = Color(0xFF151926),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Menu, contentDescription = null, tint = Color(0xFFFFD60A), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (showList) "Reproductor" else "Canciones (${tracks.size})",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (!hasAudioPerm) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Button(
                    onClick = { audioLauncher.launch(audioPerm) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                ) {
                    Text("Conceder permiso de audio", color = Color.White)
                }
            }
        } else if (showList) {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(tracks) { idx, track ->
                    val sel = idx == currentIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) Color(0xFF1B2440) else Color(0xFF111520))
                            .clickable {
                                playAt(idx)
                                showList = false
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = Color(0xFF9AA3BD), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
            Text(current?.title ?: "Sin canción seleccionada", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(current?.artist ?: "Toca 'Canciones' para elegir un archivo", color = Color(0xFF94A3B8), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            if (!hasMicPerm) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF151926))
                ) {
                    Text("Activar audio en tiempo real", color = Color(0xFFFFD60A), fontSize = 12.sp)
                }
            }

            Spacer(Modifier.weight(1f))

            Slider(
                value = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { frac ->
                    val target = (frac * durMs).toLong()
                    posMs = target
                    try { player.seekTo(target.toInt()) } catch (_: Exception) {}
                },
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFFFFD60A),
                    activeTrackColor = Color(0xFF1D4ED8),
                    inactiveTrackColor = Color(0xFF1E2436)
                )
            )

            Spacer(Modifier.height(12.dp))

            PlayButtonWithLiveRing(
                isPlaying = isPlaying,
                hasLiveAudio = hasMicPerm,
                liveLevel = liveLevel,
                waveSamples = waveSamples,
                onClick = { togglePlay() }
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun PlayButtonWithLiveRing(
    isPlaying: Boolean,
    hasLiveAudio: Boolean,
    liveLevel: Float,
    waveSamples: FloatArray,
    onClick: () -> Unit
) {
    val tr = rememberInfiniteTransition(label = "pulse_ring")
    val spinAngle by tr.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "spin"
    )
    val fallbackBreath by tr.animateFloat(
        initialValue = 0.2f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )

    val useRealAudio = isPlaying && hasLiveAudio
    val amp = when {
        useRealAudio -> liveLevel.coerceIn(0.05f, 1f)
        isPlaying -> fallbackBreath
        else -> 0.04f
    }

    Box(modifier = Modifier.size(196.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseR = size.minDimension * 0.245f
            val waveAmp = size.minDimension * 0.045f * amp

            // Halo suave tricolor que late con el nivel de audio
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2563EB).copy(alpha = (0.14f + 0.24f * amp).coerceAtMost(0.42f)),
                        Color(0xFFEF4444).copy(alpha = (0.08f + 0.16f * amp).coerceAtMost(0.28f)),
                        Color(0xFFFFD60A).copy(alpha = (0.05f + 0.12f * amp).coerceAtMost(0.20f)),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseR * (1.85f + 0.35f * amp)
                ),
                radius = baseR * (1.85f + 0.35f * amp),
                center = center
            )

            // Anillo principal suave de onda senoidal continua (sin picos angulosos)
            val steps = 180
            val path = Path()
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val angle = t * (2.0 * PI).toFloat()
                val sampleIdx = (t * waveSamples.size).toInt().coerceIn(0, waveSamples.lastIndex)
                val audioWave = if (useRealAudio) abs(waveSamples[sampleIdx]) else 0.5f

                val phase = if (isPlaying) spinAngle else 0f
                val smoothWave = sin(angle * 3f + phase) * 0.6f + cos(angle * 2f - phase * 0.5f) * 0.4f
                val r = baseR + waveAmp * (0.65f + 0.35f * audioWave) * smoothWave

                val x = center.x + cos(angle) * r
                val y = center.y + sin(angle) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()

            drawPath(
                path = path,
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFFFFD60A),
                        Color(0xFFEF4444),
                        Color(0xFF2563EB),
                        Color(0xFFFFD60A)
                    ),
                    center = center
                ),
                style = Stroke(
                    width = (3.5.dp.toPx() + 2.5.dp.toPx() * amp),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Segundo anillo exterior sutil que se abre suavemente con el pulso
            if (isPlaying) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFFFFD60A).copy(alpha = 0.45f),
                            Color(0xFFEF4444).copy(alpha = 0.45f),
                            Color(0xFF2563EB).copy(alpha = 0.45f),
                            Color(0xFFFFD60A).copy(alpha = 0.45f)
                        ),
                        center = center
                    ),
                    radius = baseR * (1.28f + 0.14f * amp),
                    center = center,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
        }

        Box(
            modifier = Modifier.size(78.dp).clip(CircleShape).background(Color(0xFF1D4ED8)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (isPlaying) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(7.dp).height(22.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
                    Box(Modifier.width(7.dp).height(22.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
                }
            } else {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = Color.White, modifier = Modifier.size(40.dp))
            }
        }
    }
}

private fun loadTracks(context: Context): List<AudioTrack> {
    val out = mutableListOf<AudioTrack>()
    val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val proj = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
    context.contentResolver.query(uri, proj, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} ASC")?.use { c ->
        val idC = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val tC = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val aC = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        while (c.moveToNext()) {
            val id = c.getLong(idC)
            out.add(AudioTrack(id, c.getString(tC) ?: "Pista desconocida", c.getString(aC) ?: "Artista desconocido", ContentUris.withAppendedId(uri, id)))
        }
    }
    return out
}
