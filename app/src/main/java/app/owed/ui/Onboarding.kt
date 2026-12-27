package app.owed.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.owed.R
import app.owed.UiPrefs
import app.owed.data.Money
import app.owed.data.keypadInput
import app.owed.ui.theme.OwedTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sin

// ---------------------------------------------------------------- the first launch, as a short film

private val Ink = Color(0xFF040606)
private val Mint = Color(0xFF42E695)
private val Green = Color(0xFF0EA371)
private val Gold = Color(0xFFF5C04A)
private val Soft = Color.White.copy(alpha = 0.72f)

/** The 36 frames of the 3D coin turning once (rendered in Blender), listed so the build keeps them. */
private val COIN_FRAMES = intArrayOf(
        R.drawable.coin_spin_00,
        R.drawable.coin_spin_01,
        R.drawable.coin_spin_02,
        R.drawable.coin_spin_03,
        R.drawable.coin_spin_04,
        R.drawable.coin_spin_05,
        R.drawable.coin_spin_06,
        R.drawable.coin_spin_07,
        R.drawable.coin_spin_08,
        R.drawable.coin_spin_09,
        R.drawable.coin_spin_10,
        R.drawable.coin_spin_11,
        R.drawable.coin_spin_12,
        R.drawable.coin_spin_13,
        R.drawable.coin_spin_14,
        R.drawable.coin_spin_15,
        R.drawable.coin_spin_16,
        R.drawable.coin_spin_17,
        R.drawable.coin_spin_18,
        R.drawable.coin_spin_19,
        R.drawable.coin_spin_20,
        R.drawable.coin_spin_21,
        R.drawable.coin_spin_22,
        R.drawable.coin_spin_23,
        R.drawable.coin_spin_24,
        R.drawable.coin_spin_25,
        R.drawable.coin_spin_26,
        R.drawable.coin_spin_27,
        R.drawable.coin_spin_28,
        R.drawable.coin_spin_29,
        R.drawable.coin_spin_30,
        R.drawable.coin_spin_31,
        R.drawable.coin_spin_32,
        R.drawable.coin_spin_33,
        R.drawable.coin_spin_34,
        R.drawable.coin_spin_35,
)

/** Loads the coin frames once, off the main thread (in graphics memory where the phone allows it). */
@Composable
private fun rememberCoinFrames(): List<ImageBitmap> {
    val ctx = LocalContext.current
    val frames by produceState(emptyList<ImageBitmap>()) {
        value = withContext(Dispatchers.IO) {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                if (android.os.Build.VERSION.SDK_INT >= 26) inPreferredConfig = Bitmap.Config.HARDWARE
            }
            COIN_FRAMES.toList().mapNotNull { id -> runCatching { BitmapFactory.decodeResource(ctx.resources, id, opts)?.asImageBitmap() }.getOrNull() }
        }
    }
    return frames
}

/** The 3D coin: [turn] in frames (any number, wraps around), floating gently, with a glow behind. */
@Composable
private fun Coin(frames: List<ImageBitmap>, turn: Float, size: Dp, modifier: Modifier = Modifier) {
    val float = rememberInfiniteTransition(label = "float")
    val bob by float.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "bob")
    Box(modifier.size(size * 1.6f), contentAlignment = Alignment.Center) {
        // warm glow behind, breathing with the float
        Canvas(Modifier.matchParentSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.32f), Mint.copy(alpha = 0.10f), Color.Transparent), center, r), r)
        }
        if (frames.isNotEmpty()) {
            val n = frames.size
            val i = (((turn % n) + n) % n).toInt().coerceIn(0, n - 1)
            Image(
                frames[i], null,
                modifier = Modifier.size(size).graphicsLayer {
                    translationY = sin(bob * 2 * Math.PI).toFloat() * 6.dp.toPx()
                },
            )
        }
    }
}

/**
 * First launch: three short cinematic pages (privacy, open source, what Kerma does) with 3D page
 * turns and the spinning coin, then language, starting amount and Simple / Business.
 * With [introOnly] (Settings → Watch the intro again) it plays the three pages and closes.
 */
@Composable
fun Onboarding(
    introOnly: Boolean,
    appDark: Boolean,
    onFinish: (currency: String, openingCents: Long, mode: Int) -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    // light status bar icons on the dark film; the app's own style comes back afterwards
    DisposableEffect(Unit) {
        val a = ctx as? ComponentActivity
        a?.enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        onDispose {
            val style = if (appDark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            a?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }
    // the step survives the restart that changing the language causes
    var step by rememberSaveable { mutableIntStateOf(0) }
    val region = remember { android.content.res.Resources.getSystem().configuration.locales[0] }
    var currency by rememberSaveable { mutableStateOf(guessCurrency(region)) }
    var amount by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableIntStateOf(UiPrefs.MODE_SIMPLE) }
    val frames = rememberCoinFrames()

    OwedTheme(dark = true) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    // a slow camera push: the next scene comes in from slightly closer, the last one drifts back
                    (fadeIn(tween(520, delayMillis = 90)) + scaleIn(tween(620, easing = FastOutSlowInEasing), initialScale = 1.08f)) togetherWith
                        (fadeOut(tween(380)) + scaleOut(tween(520), targetScale = 0.94f))
                },
                label = "film",
            ) { s ->
                when (s) {
                    0 -> IntroPages(frames, last = if (introOnly) R.string.done else R.string.get_started,
                        onSkip = { if (introOnly) onClose() else step = 1 },
                        onDone = { if (introOnly) onClose() else step = 1 })
                    1 -> LanguageScene(frames) { step = 2 }
                    2 -> AmountScene(frames, currency, amount, onCurrency = { currency = it }, onAmount = { amount = it },
                        onBack = { step = 1 }, onNext = { step = 3 })
                    else -> ModeScene(mode, onMode = { mode = it }, onBack = { step = 2 }) {
                        onFinish(currency, Money.parse(amount, currency) ?: 0L, mode)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the three pages

@Composable
private fun IntroPages(frames: List<ImageBitmap>, last: Int, onSkip: () -> Unit, onDone: () -> Unit) {
    val pages = listOf(
        Triple(R.drawable.intro_bg1, R.string.intro_1_title, R.string.intro_1_body),
        Triple(R.drawable.intro_bg2, R.string.intro_2_title, R.string.intro_2_body),
        Triple(R.drawable.intro_bg3, R.string.intro_3_title, R.string.intro_3_body),
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val pos = pager.currentPage + pager.currentPageOffsetFraction
    val spin = rememberInfiniteTransition(label = "spin")
    val turn by spin.animateFloat(0f, 36f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "turn")
    val drift = rememberInfiniteTransition(label = "drift")
    val zoom by drift.animateFloat(1.06f, 1.16f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")

    Box(Modifier.fillMaxSize()) {
        // backgrounds: slow Ken Burns zoom, parallax against the swipe, cross-fading between scenes
        pages.forEachIndexed { i, (bg, _, _) ->
            val a = (1f - abs(pos - i)).coerceIn(0f, 1f)
            if (a > 0f) {
                Image(
                    painterResource(bg), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = a
                        scaleX = zoom; scaleY = zoom
                        translationX = -(pos - i) * size.width * 0.18f
                    },
                )
            }
        }
        // a soft dark floor so the words always read
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Transparent, 1f to Ink.copy(alpha = 0.92f))))

        // the coin: always spinning, and turning further as you swipe (it follows your finger)
        Coin(frames, turn + pos * 18f, 150.dp, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp))

        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val o = (pager.currentPage - page) + pager.currentPageOffsetFraction
            val shown = pager.settledPage == page
            val rise by animateFloatAsState(if (shown) 0f else 1f, tween(520, easing = FastOutSlowInEasing), label = "rise")
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    // 3D turn: each page hinges on its edge like the face of a cube
                    val k = o.coerceIn(-1f, 1f)
                    cameraDistance = 14f * density
                    transformOrigin = TransformOrigin(if (k > 0f) 1f else 0f, 0.5f)
                    rotationY = -k * 70f
                    alpha = 1f - abs(k) * 0.55f
                },
                contentAlignment = Alignment.BottomStart,
            ) {
                Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 150.dp).navigationBarsPadding()) {
                    Text(
                        stringResource(pages[page].second),
                        style = TextStyle(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
                        color = Color.White,
                        modifier = Modifier.graphicsLayer { translationY = rise * 40.dp.toPx(); alpha = 1f - rise },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(pages[page].third),
                        style = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
                        color = Soft,
                        modifier = Modifier.graphicsLayer { translationY = rise * 64.dp.toPx(); alpha = 1f - rise * 1.2f },
                    )
                }
            }
        }

        // top: skip
        Text(
            stringResource(R.string.skip), color = Soft, style = TextStyle(fontSize = 16.sp),
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp).clip(CircleShape)
                .clickable(onClick = onSkip).padding(horizontal = 12.dp, vertical = 8.dp),
        )
        // bottom: dots and the button
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 28.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                pages.indices.forEach { i ->
                    val w by animateFloatAsState(if (pager.currentPage == i) 26f else 8f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "dot")
                    Box(Modifier.padding(horizontal = 4.dp).height(8.dp).width(w.dp).clip(CircleShape)
                        .background(if (pager.currentPage == i) Mint else Color.White.copy(alpha = 0.3f)))
                }
            }
            Spacer(Modifier.height(22.dp))
            val isLast = pager.currentPage == pages.lastIndex
            GlowButton(stringResource(if (isLast) last else R.string.next)) {
                if (isLast) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(650, easing = FastOutSlowInEasing)) }
            }
        }
    }
}

/** The main button of the film: Kerma green, a soft glow, letters that roll when tapped. */
@Composable
private fun GlowButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    var taps by remember { mutableIntStateOf(0) }
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(if (enabled) 18.dp else 0.dp, CircleShape, ambientColor = Mint, spotColor = Mint)
            .clip(CircleShape)
            .background(if (enabled) Brush.horizontalGradient(listOf(Mint, Green)) else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))))
            .clickable(enabled = enabled) { taps++; onClick() },
        contentAlignment = Alignment.Center,
    ) {
        LetterRoll(text, taps, color = if (enabled) Color.White else Soft, style = TextStyle(fontSize = 18.sp), fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- language

@Composable
private fun LanguageScene(frames: List<ImageBitmap>, onNext: () -> Unit) {
    val current = remember { androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag().orEmpty() }
    val device = remember { android.content.res.Resources.getSystem().configuration.locales[0].language }
    // starts on the app's language, or the phone's, or English
    var chosen by rememberSaveable {
        mutableStateOf(LANGUAGES.firstOrNull { it.first == current }?.first
            ?: LANGUAGES.firstOrNull { it.first.substringBefore('-') == device }?.first ?: "en")
    }
    val glow = rememberInfiniteTransition(label = "glow")
    val pulse by glow.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    val wave by glow.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "wave")
    val list = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        // the same world as the film, deeper and quieter
        Image(painterResource(R.drawable.intro_bg2), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f; scaleX = 1.25f; scaleY = 1.25f })
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0.55f), Ink.copy(alpha = 0.92f)))))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Coin(frames, wave * 36f / (2 * Math.PI).toFloat(), 44.dp)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.choose_language), color = Color.White,
                    style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp))
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.weight(1f), state = list) {
                itemsIndexed(LANGUAGES) { _, (tag, name) ->
                    val on = tag == chosen
                    val lift by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 420f), label = "lift")
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .graphicsLayer { scaleX = 1f + lift * 0.02f; scaleY = 1f + lift * 0.02f }
                            .then(if (on) Modifier.shadow((10 + pulse * 10).dp, RoundedCornerShape(18.dp), ambientColor = Mint, spotColor = Mint) else Modifier)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (on) Brush.horizontalGradient(listOf(Mint.copy(alpha = 0.22f), Gold.copy(alpha = 0.12f)))
                                else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.05f))))
                            .border(1.dp, if (on) Brush.horizontalGradient(listOf(Mint.copy(alpha = 0.5f + pulse * 0.4f), Gold.copy(alpha = 0.6f)))
                                else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.06f))), RoundedCornerShape(18.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { chosen = tag }
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                    ) {
                        if (on) WavyText(name, wave, Color.White, TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold))
                        else Text(name, color = Soft, style = TextStyle(fontSize = 18.sp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            GlowButton(stringResource(R.string.continue_btn)) {
                if (chosen != current) {
                    androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(androidx.core.os.LocaleListCompat.forLanguageTags(chosen))
                }
                onNext()
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** The chosen language's letters rise and fall in a slow wave, glowing (whole word for joined scripts). */
@Composable
private fun WavyText(text: String, phase: Float, color: Color, style: TextStyle) {
    val separate = remember(text) { Regex("^[\\p{IsLatin}\\p{IsGreek}\\p{IsCyrillic}\\s]+$").matches(text) }
    val glowStyle = style.copy(shadow = androidx.compose.ui.graphics.Shadow(Mint.copy(alpha = 0.9f), Offset.Zero, 18f))
    if (!separate) {
        Text(text, color = color, style = glowStyle, modifier = Modifier.graphicsLayer {
            val s = 1f + sin(phase.toDouble()).toFloat() * 0.03f; scaleX = s; scaleY = s
        })
        return
    }
    Row {
        text.forEachIndexed { i, ch ->
            Text(ch.toString(), color = color, style = glowStyle, modifier = Modifier.graphicsLayer {
                translationY = sin((phase - i * 0.45f).toDouble()).toFloat() * 3.dp.toPx()
            })
        }
    }
}

// ---------------------------------------------------------------- starting amount

@Composable
private fun AmountScene(
    frames: List<ImageBitmap>,
    currency: String,
    amount: String,
    onCurrency: (String) -> Unit,
    onAmount: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val sep = decimalSeparator()
    val dec = Money.digits(currency)
    val spin = rememberInfiniteTransition(label = "spin2")
    val turn by spin.animateFloat(0f, 36f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "t")
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.intro_bg3), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f })
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0.4f), Ink.copy(alpha = 0.96f)))))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            BackLink(onBack)
            Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Coin(frames, turn, 90.dp)
                Text(stringResource(R.string.welcome_balance), color = Color.White, textAlign = TextAlign.Center,
                    style = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.welcome_balance_hint), color = Soft, textAlign = TextAlign.Center, style = TextStyle(fontSize = 15.sp))
                AmountDisplay(input = amount, currency = currency, color = Color.White, onCurrency = onCurrency, onClick = {})
            }
            // just the numbers here (no + − =): it's the very first thing people type
            androidx.compose.runtime.CompositionLocalProvider(LocalSimple provides true) {
                Keypad(dec) { onAmount(keypadInput(amount, it, sep, dec)) }
            }
            Box(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                GlowButton(stringResource(R.string.continue_btn), onClick = onNext)
            }
        }
    }
}

@Composable
private fun BackLink(onBack: () -> Unit) {
    Text(
        "‹  " + stringResource(R.string.back), color = Soft, style = TextStyle(fontSize = 16.sp),
        modifier = Modifier.padding(12.dp).clip(CircleShape).clickable(onClick = onBack).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

// ---------------------------------------------------------------- simple or business

@Composable
private fun ModeScene(mode: Int, onMode: (Int) -> Unit, onBack: () -> Unit, onStart: () -> Unit) {
    val glow = rememberInfiniteTransition(label = "mglow")
    val pulse by glow.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Reverse), label = "mp")
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.intro_bg1), null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.4f; scaleX = 1.2f; scaleY = 1.2f })
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0.5f), Ink.copy(alpha = 0.95f)))))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            BackLink(onBack)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.mode_question), color = Color.White,
                style = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp))
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.mode_question_hint), color = Soft, style = TextStyle(fontSize = 15.sp))
            Spacer(Modifier.height(22.dp))
            ModeCard(mode == UiPrefs.MODE_SIMPLE, pulse, "Aa", stringResource(R.string.mode_simple), stringResource(R.string.mode_simple_desc)) { onMode(UiPrefs.MODE_SIMPLE) }
            Spacer(Modifier.height(14.dp))
            ModeCard(mode == UiPrefs.MODE_BUSINESS, pulse, "▲▲", stringResource(R.string.mode_business), stringResource(R.string.mode_business_desc)) { onMode(UiPrefs.MODE_BUSINESS) }
            Spacer(Modifier.weight(1f))
            GlowButton(stringResource(R.string.start_btn), onClick = onStart)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ModeCard(on: Boolean, pulse: Float, glyph: String, title: String, body: String, onClick: () -> Unit) {
    val lift by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.65f, stiffness = 420f), label = "mlift")
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = 1f + lift * 0.02f; scaleY = 1f + lift * 0.02f; translationY = -lift * 2.dp.toPx() }
            .then(if (on) Modifier.shadow((12 + pulse * 10).dp, RoundedCornerShape(22.dp), ambientColor = Mint, spotColor = Mint) else Modifier)
            .clip(RoundedCornerShape(22.dp))
            .background(if (on) Brush.linearGradient(listOf(Mint.copy(alpha = 0.22f), Gold.copy(alpha = 0.10f)))
                else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.04f))))
            .border(1.dp, if (on) Mint.copy(alpha = 0.6f + pulse * 0.3f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(54.dp).clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(if (on) Mint else Color.White.copy(alpha = 0.15f), if (on) Green else Color.White.copy(alpha = 0.08f)))),
            contentAlignment = Alignment.Center,
        ) {
            Text(glyph, color = Color.White, style = TextStyle(fontSize = if (glyph.length > 2) 16.sp else 22.sp, fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(4.dp))
            Text(body, color = Soft, style = TextStyle(fontSize = 14.sp, lineHeight = 19.sp))
        }
        Spacer(Modifier.width(10.dp))
        FillCheck(on, Mint, Color.White.copy(alpha = 0.35f), 26.dp)
    }
}
