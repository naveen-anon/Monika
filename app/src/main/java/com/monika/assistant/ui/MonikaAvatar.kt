package com.monika.assistant.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ContentScale
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.RoundedCornerShape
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

/**
 * Data-driven avatar asset set. Maps each mood to a drawable resource name.
 *
 * To swap the avatar art without code changes, provide a different [AvatarAssetSet]
 * with your own resource names. All resources must live in app/src/main/res/drawable-nodpi/.
 */
data class AvatarAssetSet(
    val neutral: Int,
    val blink: Int,
    val smile: Int,
    val wink: Int,
    val talk: Int,
    val happy: Int,
    val surprise: Int,
    val listen: Int
)

/** Default avatar set — uses the existing third-party-rendered frames (kept in git history). */
val DEFAULT_AVATAR_ASSETS = AvatarAssetSet(
    neutral = R.drawable.monika_neutral,
    blink = R.drawable.monika_blink,
    smile = R.drawable.monika_smile,
    wink = R.drawable.monika_wink,
    talk = R.drawable.monika_talk,
    happy = R.drawable.monika_happy,
    surprise = R.drawable.monika_surprise,
    listen = R.drawable.monika_listen
)

/**
 * Real 3D Anime Monika Avatar.
 *
 * Liquid glass + iPhone-style UX:
 *   * Multi-layer depth: outline stroke, cel shadow, rim glow, ground contact
 *   * Semi-transparent glass container behind character
 *   * Anime-style floating + breathing with subtle parallax
 *   * Smooth expression cross-fades without layout jumps
 *
 * Avatar art is data-driven via [AvatarAssetSet]. The default set uses the
 * existing monika_*.png frames. Per THIRD_PARTY_ASSETS.md, these frames are
 * derived from a non-redistributable MMD model — do not ship a new avatar
 * made from that model in any public or commercial build.
 *
 * Before deleting any old frame, decide which new art source to use:
 *   1. Original commission
 *   2. AI-generated art with a clear license
 *   3. Personal-only render
 *
 * Keep old frames in git history until the new set is approved.
 */
@Composable
fun MonikaAvatar(
    modifier: Modifier = Modifier,
    mood: MonikaMood = MonikaMood.IDLE,
    assets: AvatarAssetSet = DEFAULT_AVATAR_ASSETS
) {
    val transition = rememberInfiniteTransition(label = "monika-avatar")

    // Subtle breathing (scale up/down slowly)
    val breathe by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    // Gentle floating bob
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )

    var blinking by remember { mutableStateOf(false) }
    var gesture by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextInt(3000, 7000).toLong())
            blinking = true
            delay(120)
            blinking = false
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(9000)
            gesture = assets.talk
            delay(1200)
            gesture = assets.happy
            delay(1000)
            gesture = null
            delay(6000)
        }
    }

    val faceResource = when {
        mood == MonikaMood.LISTENING -> assets.listen
        mood == MonikaMood.SURPRISED -> assets.surprise
        mood == MonikaMood.HAPPY -> assets.happy
        mood == MonikaMood.THINKING -> assets.talk
        gesture != null -> gesture!!
        blinking -> assets.blink
        else -> assets.neutral
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // -----------------------------------------------------------
        // Layer 0: Liquid glass background container (iPhone-style)
        // -----------------------------------------------------------
        Box(
            Modifier
                .size(520.dp)
                .offset(y = (bob - 10).dp)
                .graphicsLayer {
                    scaleX = breathe * 0.98f
                    scaleY = breathe * 0.98f
                    alpha = 0.85f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.12f),
                            Color.White.copy(alpha = 0.04f)
                        )
                    )
                )
                .border(
                    1.5.dp,
                    Color.White.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(40.dp)
                )
        )

        // -----------------------------------------------------------
        // Layer 1: Deep ground-contact shadow (3D anchor)
        // -----------------------------------------------------------
        Box(
            Modifier
                .size(320.dp)
                .align(Alignment.BottomCenter)
                .offset(y = (14 + bob).dp)
                .graphicsLayer {
                    scaleX = breathe
                    alpha = 0.50f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.60f),
                            Color.Black.copy(alpha = 0.0f)
                        ),
                    )
                )
        )

        // -----------------------------------------------------------
        // Layer 2: Anime cel shadow behind character (depth)
        // -----------------------------------------------------------
        Box(
            Modifier
                .size(420.dp)
                .offset(y = (bob - 4).dp)
                .graphicsLayer {
                    scaleX = breathe * 1.01f
                    scaleY = breathe * 1.01f
                    alpha = 0.35f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF000000).copy(alpha = 0.45f),
                            Color.Transparent
                        ),
                    )
                )
        )

        // -----------------------------------------------------------
        // Layer 3: Strong anime rim glow (cyan/pink)
        // -----------------------------------------------------------
        Box(
            Modifier
                .size(480.dp)
                .offset(y = (bob - 12).dp)
                .graphicsLayer {
                    scaleX = breathe * 1.05f
                    scaleY = breathe * 1.05f
                    alpha = 0.30f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(
                    Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFF00D4FF).copy(alpha = 0.50f),
                            Color(0xFFFF00FF).copy(alpha = 0.35f),
                            Color(0xFF00D4FF).copy(alpha = 0.50f)
                        ),
                    )
                )
        )

        // -----------------------------------------------------------
        // Layer 4: Main anime character sprite (fixed size, no layout jump)
        // -----------------------------------------------------------
        AnimatedContent(
            targetState = faceResource,
            transitionSpec = {
                fadeIn(tween(200)).togetherWith(fadeOut(tween(140)))
            },
            label = "monika-expression"
        ) { resource ->
            Image(
                painter = painterResource(resource),
                contentDescription = "Monika real anime character",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(420.dp)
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
