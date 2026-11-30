package com.example.poweramppulseplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val RoyalBlueStrong = Color(0xFF0038FF)
val VividRed = Color(0xFFFF1E38)
val BrightYellow = Color(0xFFFFD600)
val DeepDarkBg = Color(0xFF07080D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PulsePlayerScreen()
        }
    }
}

@Composable
fun PulsePlayerScreen() {
    var isPlaying by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0.35f) }

    val infiniteTransition = rememberInfiniteTransition(label = "pulseAnim")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    val pulseFactor by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val activePulse = if (isPlaying) pulseFactor else 0.92f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepDarkBg)
    ) {
        // Fondo tipo portada a pantalla casi completa con bordes difuminados
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 24.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            RoyalBlueStrong.copy(alpha = 0.55f),
                            VividRed.copy(alpha = 0.35f),
                            DeepDarkBg.copy(alpha = 0.92f),
                            DeepDarkBg
                        )
                    )
                )
        )

        // Difuminado vertical superior e inferior para fundir los bordes con el oscuro
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to DeepDarkBg,
                        0.18f to Color.Transparent,
                        0.78f to Color.Transparent,
                        1.0f to DeepDarkBg
                    )
                )
        )

        // Onda circular pulsante con azul rey fuerte, rojo intenso y amarillo
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 20.dp, bottom = 90.dp)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (size.minDimension * 0.28f) * activePulse

            val sweepBrush = Brush.sweepGradient(
                colors = listOf(
                    RoyalBlueStrong,
                    VividRed,
                    BrightYellow,
                    VividRed,
                    RoyalBlueStrong
                ),
                center = center
            )

            // Halo suave detrás de la onda
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        VividRed.copy(alpha = 0.22f * activePulse),
                        RoyalBlueStrong.copy(alpha = 0.16f * activePulse),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.45f
                ),
                radius = baseRadius * 1.45f,
                center = center
            )

            // Curva circular ondulante
            val wavePath = Path()
            val points = 120
            val rotRad = (rotationAngle * PI / 180.0).toFloat()

            for (i in 0..points) {
                val theta = (i.toFloat() / points) * (2.0 * PI).toFloat()
                val waveOffset = if (isPlaying) {
                    sin(theta * 8f + rotRad * 2f) * (14f * activePulse) +
                        cos(theta * 4f - rotRad) * (8f * activePulse)
                } else {
                    sin(theta * 6f) * 3f
                }
                val r = baseRadius + waveOffset
                val x = center.x + r * cos(theta)
                val y = center.y + r * sin(theta)
                if (i == 0) {
                    wavePath.moveTo(x, y)
                } else {
                    wavePath.lineTo(x, y)
                }
            }
            wavePath.close()

            drawPath(
                path = wavePath,
                brush = sweepBrush,
                style = Stroke(width = 10f, cap = StrokeCap.Round)
            )
        }

        // Controles inferiores limpios y llamativos
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "POWERAMP PULSE",
                color = BrightYellow,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Motor de audio • Visualizador tricolor activo",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(14.dp))

            Slider(
                value = progress,
                onValueChange = { progress = it },
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = BrightYellow,
                    activeTrackColor = VividRed,
                    inactiveTrackColor = RoyalBlueStrong.copy(alpha = 0.45f)
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { isPlaying = !isPlaying },
                    shape = CircleShape,
                    modifier = Modifier.size(68.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalBlueStrong,
                        contentColor = BrightYellow
                    )
                ) {
                    Text(
                        text = if (isPlaying) "II" else "▶",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
