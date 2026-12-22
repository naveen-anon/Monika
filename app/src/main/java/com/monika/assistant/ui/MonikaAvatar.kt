package com.monika.assistant.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ContentScale
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import com.monika.assistant.R
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Expressions Monika can show while she listens, thinks and replies. */
enum class MonikaMood { IDLE, LISTENING, THINKING, HAPPY, SURPRISED }

@Composable
fun MonikaAvatar(
    modifier: Modifier = Modifier,
    mood: MonikaMood = MonikaMood.IDLE
) {
    val transition = rememberInfiniteTransition(label = "monika-avatar")

    val breathe by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.005f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = -2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )

    var blinking by remember { mutableStateOf(false) }
    var gesture by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextInt(3000, 6000).toLong())
            blinking = true
            delay(100)
            blinking = false
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(8000)
            gesture = R.drawable.monika_talk
            delay(1100)
            gesture = R.drawable.monika_happy
            delay(1000)
            gesture = null
            delay(5000)
        }
    }

    val faceResource = when {
        mood == MonikaMood.LISTENING -> R.drawable.monika_listen
        mood == MonikaMood.SURPRISED -> R.drawable.monika_surprise
        mood == MonikaMood.HAPPY -> R.drawable.monika_happy
        mood == MonikaMood.THINKING -> R.drawable.monika_talk
        gesture != null -> gesture!!
        blinking -> R.drawable.monika_blink
        else -> R.drawable.monika_neutral
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(300.dp)
                .align(Alignment.BottomCenter)
                .offset(y = (10 + bob).dp)
                .graphicsLayer {
                    scaleX = breathe
                    alpha = 0.45f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.55f),
                            Color.Black.copy(alpha = 0.0f)
                        ),
                    )
                )
        )

        Box(
            Modifier
                .size(470.dp)
                .offset(y = (bob - 8).dp)
                .graphicsLayer {
                    scaleX = breathe * 1.03f
                    scaleY = breathe * 1.03f
                    alpha = 0.20f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF00D4FF).copy(alpha = 0.40f),
                            Color.Transparent
                        ),
                    )
                )
        )

        AnimatedContent(
            targetState = faceResource,
            transitionSpec = {
                ContentTransform(
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(120))
                )
            },
            label = "monika-expression"
        ) { resource ->
            Image(
                painter = painterResource(resource),
                contentDescription = "Monika anime character",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(400.dp)
                    .offset(y = bob.dp)
                    .graphicsLayer {
                        scaleX = breathe
                        scaleY = breathe
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
            )
        }
    }
}
