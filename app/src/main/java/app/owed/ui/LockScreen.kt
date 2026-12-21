package app.owed.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withStateAtLeast
import app.owed.R
import app.owed.security.AppLock
import app.owed.security.Passcode
import app.owed.ui.theme.Owed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A simple fingerprint drawn here (no icon library needed). */
val FingerprintIcon: ImageVector = strokeIcon("fingerprint") {
    moveTo(4.6f, 9.6f); arcTo(8.2f, 8.2f, 0f, false, true, 19.4f, 9.6f)
    moveTo(6.6f, 16.5f); lineTo(6.6f, 13f); arcTo(5.4f, 5.4f, 0f, false, true, 17.4f, 13f); lineTo(17.4f, 15.5f)
    moveTo(9.3f, 20f); lineTo(9.3f, 13f); arcTo(2.7f, 2.7f, 0f, false, true, 14.7f, 13f); lineTo(14.7f, 17.5f)
    moveTo(12f, 13f); lineTo(12f, 21f)
}

/**
 * iPhone-style passcode entry: title, message, dots and a round number pad.
 * Shakes when [shake] changes; the typed digits are cleared on every shake or new [title].
 */
@Composable
fun PasscodePad(
    title: String,
    message: String?,
    error: Boolean,
    length: Int,
    shake: Int,
    enabled: Boolean,
    onComplete: (String) -> Unit,
    onBiometric: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    top: @Composable () -> Unit = {},
    bottom: @Composable () -> Unit = {},
) {
    val c = Owed.colors
    val haptics = rememberHaptics()
    var entered by remember(shake, title, length) { mutableStateOf("") }
    val offset = remember { Animatable(0f) }
    LaunchedEffect(shake) {
        if (shake > 0) for (x in listOf(-18f, 16f, -12f, 9f, -5f, 2f, 0f)) offset.animateTo(x, tween(42))
    }

    Column(
        Modifier.fillMaxSize().background(c.bg).systemBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        KermaMark(52.dp)
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            message ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) c.red else c.secondary,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
        top()
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.offset { IntOffset(offset.value.dp.roundToPx(), 0) },
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            repeat(length) { i ->
                val filled = i < entered.length
                val fill by animateColorAsState(if (filled) c.label else c.label.copy(alpha = 0f), tween(90), label = "dot")
                Box(Modifier.size(13.dp).clip(CircleShape).background(fill).border(1.4.dp, c.label, CircleShape))
            }
        }
        Spacer(Modifier.weight(1f))

        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("bio", "0", "del"))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    row.forEach { key ->
                        when (key) {
                            "bio" -> if (onBiometric != null) {
                                PadKey(enabled = enabled, round = false, onClick = onBiometric) {
                                    Icon(FingerprintIcon, stringResource(R.string.unlock_biometric), tint = c.blue, modifier = Modifier.size(34.dp))
                                }
                            } else Spacer(Modifier.size(78.dp))
                            "del" -> when {
                                entered.isNotEmpty() -> PadKey(enabled = enabled, round = false, onClick = { entered = entered.dropLast(1) }) {
                                    Icon(BackspaceIcon, stringResource(R.string.delete), tint = c.label, modifier = Modifier.size(28.dp))
                                }
                                onCancel != null -> PadKey(enabled = true, round = false, onClick = onCancel) {
                                    Text(stringResource(R.string.cancel), style = MaterialTheme.typography.bodyLarge, color = c.label)
                                }
                                else -> Spacer(Modifier.size(78.dp))
                            }
                            else -> PadKey(enabled = enabled && entered.length < length, onClick = {
                                haptics.tick()
                                entered += key
                                if (entered.length == length) onComplete(entered)
                            }) {
                                Text(key, fontSize = 32.sp, fontWeight = FontWeight.Light, color = c.label)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) { bottom() }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PadKey(enabled: Boolean, round: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = Owed.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bg by animateColorAsState(
        when {
            !round -> c.bg.copy(alpha = 0f)
            pressed -> c.label.copy(alpha = 0.28f)
            else -> c.fill
        },
        tween(if (pressed) 0 else 260), label = "key",
    )
    Box(
        Modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun mmss(ms: Long): String {
    val s = ((ms + 999) / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

/** Eye, to show or hide a typed password. */
val EyeIcon: ImageVector = strokeIcon("eye") {
    moveTo(2.5f, 12f); quadTo(12f, 3.5f, 21.5f, 12f); quadTo(12f, 20.5f, 2.5f, 12f); close()
    moveTo(15f, 12f); arcTo(3f, 3f, 0f, true, true, 9f, 12f); arcTo(3f, 3f, 0f, true, true, 15f, 12f)
}

/**
 * Password typed with the keyboard: same look as [PasscodePad], with a field and a button.
 * Sits in the upper half of the screen so the keyboard never covers it.
 */
@Composable
fun PasswordPad(
    title: String,
    message: String?,
    error: Boolean,
    shake: Int,
    enabled: Boolean,
    submitLabel: String,
    minLength: Int,
    onSubmit: (String) -> Unit,
    onBiometric: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    autoFocus: Boolean = true,
    placeholder: String? = null,
    top: @Composable () -> Unit = {},
) {
    val c = Owed.colors
    var text by remember(shake, title) { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val offset = remember { Animatable(0f) }
    LaunchedEffect(shake) {
        if (shake > 0) for (x in listOf(-18f, 16f, -12f, 9f, -5f, 2f, 0f)) offset.animateTo(x, tween(42))
    }
    LaunchedEffect(title, shake) { if (autoFocus) runCatching { focus.requestFocus() } }
    val canSubmit = enabled && text.length >= minLength
    fun submit() { if (canSubmit) onSubmit(text) }
    val shape = RoundedCornerShape(14.dp)

    Column(
        Modifier.fillMaxSize().background(c.bg).systemBarsPadding().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(64.dp))
        KermaMark(52.dp)
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            message ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) c.red else c.secondary,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
        top()
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier
                .offset { IntOffset(offset.value.dp.roundToPx(), 0) }
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(c.card)
                .border(1.dp, if (error) c.red.copy(alpha = 0.6f) else c.separator, shape)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty() && placeholder != null) {
                Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.tertiary, maxLines = 1)
            }
            BasicTextField(
                value = text,
                onValueChange = { if (it.length <= Passcode.MAX_LENGTH) text = it },
                singleLine = true,
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.label),
                cursorBrush = SolidColor(c.blue),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable { visible = !visible },
                contentAlignment = Alignment.Center,
            ) {
                Icon(EyeIcon, null, tint = if (visible) c.blue else c.tertiary, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(shape)
                .background(if (canSubmit) c.green else c.fill)
                .clickable(enabled = canSubmit) { submit() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                submitLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (canSubmit) Color.White else c.tertiary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBiometric != null) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onBiometric),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FingerprintIcon, stringResource(R.string.unlock_biometric), tint = c.blue, modifier = Modifier.size(30.dp))
                }
            }
            if (onCancel != null) {
                Text(
                    stringResource(R.string.cancel),
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.blue,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onCancel).padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Shown instead of the app while it is locked. There is deliberately no "forgot": nothing can reset it. */
@Composable
fun LockScreen() {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var shake by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    var wait by remember { mutableLongStateOf(Passcode.waitMillis(ctx)) }
    val bio = remember { Passcode.biometricOn(ctx) }
    val text = remember { Passcode.isText(ctx) }

    LaunchedEffect(wait > 0) {
        while (wait > 0) { delay(250); wait = Passcode.waitMillis(ctx) }
    }

    fun promptBiometric() {
        val a = activity ?: return
        val prompt = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                haptics.success()
                AppLock.locked = false
            }
        })
        runCatching {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(a.getString(R.string.unlock_title))
                    .setNegativeButtonText(a.getString(R.string.use_passcode))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .build()
            )
        }
    }

    // Offer the fingerprint as soon as the screen is really visible
    LaunchedEffect(Unit) {
        lifecycle.withStateAtLeast(Lifecycle.State.RESUMED) { if (bio && Passcode.waitMillis(ctx) == 0L) promptBiometric() }
    }
    // Back leaves the app instead of revealing anything behind the lock
    BackHandler { activity?.moveTaskToBack(true) }

    val left = Passcode.triesLeft(ctx)
    val message = when {
        wait > 0 -> stringResource(R.string.try_again_in, mmss(wait))
        wrong -> pluralStringResource(R.plurals.wrong_passcode_left, left, left)
        else -> null
    }
    fun check(pin: String) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { Passcode.check(ctx, pin) }
            busy = false
            when (r) {
                Passcode.Result.OK -> { haptics.success(); AppLock.locked = false }
                else -> { wrong = true; shake++; wait = Passcode.waitMillis(ctx) }
            }
        }
    }

    if (text) {
        PasswordPad(
            title = stringResource(R.string.enter_passcode),
            message = message,
            error = wait > 0 || wrong,
            shake = shake,
            enabled = !busy && wait == 0L,
            submitLabel = stringResource(R.string.unlock),
            minLength = 1,
            onSubmit = ::check,
            onBiometric = if (bio) ({ promptBiometric() }) else null,
            autoFocus = !bio,
        )
    } else {
        PasscodePad(
            title = stringResource(R.string.enter_passcode),
            message = message,
            error = wait > 0 || wrong,
            length = Passcode.length(ctx),
            shake = shake,
            enabled = !busy && wait == 0L,
            onComplete = ::check,
            onBiometric = if (bio) ({ promptBiometric() }) else null,
        )
    }
}

enum class PasscodeMode { SET, CHANGE, TURN_OFF }
private enum class SecretKind { PIN6, PIN4, TEXT }

/**
 * Full-screen passcode flows from Settings: choose (twice), change (current, then new twice), or turn off (current).
 * The new secret can be a 6 or 4-digit PIN, or a keyboard password. [onDone] runs after the change is saved.
 */
@Composable
fun PasscodeFlow(mode: PasscodeMode, onDone: () -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    // 0 = current, 1 = choose, 2 = repeat
    var step by remember { mutableIntStateOf(if (mode == PasscodeMode.SET) 1 else 0) }
    var kind by remember { mutableStateOf(SecretKind.PIN6) }
    val currentText = remember { Passcode.isText(ctx) }
    val currentLength = remember { Passcode.length(ctx) }
    var first by remember { mutableStateOf("") }
    var shake by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var wait by remember { mutableLongStateOf(Passcode.waitMillis(ctx)) }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(250); wait = Passcode.waitMillis(ctx) } }

    fun entered(pin: String) {
        when (step) {
            0 -> {
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.Default) { Passcode.check(ctx, pin) }
                    busy = false
                    if (r == Passcode.Result.OK) {
                        message = null
                        if (mode == PasscodeMode.TURN_OFF) {
                            Passcode.turnOff(ctx); haptics.success(); onDone()
                        } else {
                            kind = SecretKind.PIN6; step = 1
                        }
                    } else {
                        message = R.string.wrong_passcode; shake++; wait = Passcode.waitMillis(ctx)
                    }
                }
            }
            1 -> { first = pin; message = null; step = 2 }
            else -> if (pin == first) {
                busy = true
                scope.launch {
                    withContext(Dispatchers.Default) { Passcode.set(ctx, pin, text = kind == SecretKind.TEXT) }
                    AppLock.locked = false
                    haptics.success()
                    onDone()
                }
            } else {
                message = R.string.passcodes_differ; first = ""; step = 1; shake++
            }
        }
    }

    val title = stringResource(
        when (step) {
            0 -> R.string.current_passcode
            1 -> R.string.choose_passcode
            else -> R.string.repeat_passcode
        }
    )
    val shownMessage = when {
        step == 0 && wait > 0 -> stringResource(R.string.try_again_in, mmss(wait))
        message != null -> stringResource(message!!)
        // Said plainly while choosing: there is no way back except a backup
        step == 1 -> stringResource(R.string.passcode_no_recovery)
        else -> null
    }
    val isError = message != null || (step == 0 && wait > 0)
    val enabled = !busy && !(step == 0 && wait > 0)
    val useText = if (step == 0) currentText else kind == SecretKind.TEXT

    // 6 digits · 4 digits · letters & numbers: chosen right under the title, only while choosing
    val options: @Composable () -> Unit = {
        if (step == 1) {
            Spacer(Modifier.height(10.dp))
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.opt_6_digits),
                    stringResource(R.string.opt_4_digits),
                    stringResource(R.string.opt_password),
                ),
                selected = kind.ordinal,
                onSelect = { kind = SecretKind.entries[it]; message = null },
                compact = true,
            )
        }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        if (useText) {
            PasswordPad(
                title = title,
                message = shownMessage,
                error = isError,
                shake = shake,
                enabled = enabled,
                submitLabel = stringResource(if (step == 0) R.string.continue_btn else if (step == 1) R.string.continue_btn else R.string.save),
                minLength = if (step == 1) 4 else 1,
                placeholder = if (step == 1) stringResource(R.string.password_hint) else null,
                onSubmit = ::entered,
                onCancel = onCancel,
                top = options,
            )
        } else {
            PasscodePad(
                title = title,
                message = shownMessage,
                error = isError,
                length = if (step == 0) currentLength else if (kind == SecretKind.PIN4) 4 else 6,
                shake = shake,
                enabled = enabled,
                onCancel = onCancel,
                onComplete = ::entered,
                top = options,
            )
        }
    }
}

/** Plain background for the few milliseconds it takes to open the database at start. */
@Composable
fun SecuringScreen() {
    Box(Modifier.fillMaxSize().background(Owed.colors.bg))
}

/** The data file can't be read (encrypted by a 2.5.0–2.5.1 test build): offer a clean start. */
@Composable
fun LockedOutScreen(onErase: () -> Unit) {
    val c = Owed.colors
    var confirm by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(c.bg).systemBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        KermaMark(56.dp)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.locked_out_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.locked_out_msg), style = MaterialTheme.typography.bodyMedium, color = c.secondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(R.string.erase_and_restart),
            color = c.red,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).clickable { confirm = true }.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
    if (confirm) {
        IosAlert(
            title = stringResource(R.string.erase_confirm_title),
            message = stringResource(R.string.erase_confirm_msg),
            confirmText = stringResource(R.string.erase_go),
            destructive = true,
            onConfirm = { confirm = false; onErase() },
            onDismiss = { confirm = false },
        )
    }
}
