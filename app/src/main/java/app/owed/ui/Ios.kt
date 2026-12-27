package app.owed.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.heightIn
import app.owed.data.Money
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.owed.R
import app.owed.Sounds
import app.owed.data.keypadInput
import app.owed.ui.theme.Owed
import java.text.DecimalFormatSymbols
import java.util.Currency
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- icons

/** ⌫ */
val BackspaceIcon: ImageVector = strokeIcon("backspace") {
    moveTo(9f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(9f, 19f); lineTo(3f, 12f); close()
    moveTo(12.5f, 9.5f); lineTo(17.5f, 14.5f)
    moveTo(17.5f, 9.5f); lineTo(12.5f, 14.5f)
}

// ---------------------------------------------------------------- haptics

/** Light tap feedback. Uses the view's haptics, which need no VIBRATE permission. */
@Composable
fun rememberHaptics(): Haptics {
    val h = LocalHapticFeedback.current
    val prefs = LocalContext.current.getSharedPreferences(Sounds.PREFS, Context.MODE_PRIVATE)
    return remember(h, prefs) {
        // Checked at tap time, so the Settings switch applies immediately.
        fun on() = prefs.getBoolean(Sounds.KEY_HAPTICS, true)
        Haptics(
            tick = { if (on()) h.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
            success = { if (on()) h.performHapticFeedback(HapticFeedbackType.LongPress) },
        )
    }
}

class Haptics(val tick: () -> Unit, val success: () -> Unit)

// ---------------------------------------------------------------- switch

@Composable
fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Owed.colors
    val track by animateColorAsState(if (checked) c.green else c.fill, label = "track")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, label = "knob")
    Box(
        Modifier
            .size(51.dp, 31.dp)
            .clip(CircleShape)
            .background(track)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!checked) }
            .padding(2.dp)
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(27.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

// ---------------------------------------------------------------- alert

/** iOS-style alert: centred title, hairline-separated buttons. */
@Composable
fun IosAlert(
    title: String,
    message: String?,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    wide: Boolean = false,
    content: (@Composable () -> Unit)? = null,
) {
    val c = Owed.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = !wide)) {
        Column(
            Modifier
                .width(if (wide) 340.dp else 280.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.alert)
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (message != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
                content?.invoke()
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.separator))
            Row(Modifier.fillMaxWidth().height(46.dp)) {
                AlertButton(stringResource(R.string.cancel), c.blue, FontWeight.Normal, true, Modifier.weight(1f), onDismiss)
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(c.separator))
                AlertButton(
                    confirmText,
                    if (destructive) c.red else c.blue,
                    FontWeight.SemiBold,
                    confirmEnabled,
                    Modifier.weight(1f),
                    onConfirm,
                )
            }
        }
    }
}

@Composable
private fun AlertButton(text: String, color: Color, weight: FontWeight, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight().clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) color else Owed.colors.tertiary,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = weight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Small rounded text field for use inside [IosAlert]. */
@Composable
fun AlertField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    password: Boolean = false,
) {
    val c = Owed.colors
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(c.card)
            .border(0.5.dp, c.separator, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        if (value.isEmpty()) Text(placeholder, color = c.tertiary, style = MaterialTheme.typography.bodyMedium)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            keyboardOptions = keyboard,
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.label),
            cursorBrush = SolidColor(c.blue),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------- collapsing large title

/** The small centred title that fades in once the large title has scrolled away (iOS behaviour). */
@Composable
fun CollapsingTitleBar(title: String, listState: LazyListState, actions: @Composable RowScope.() -> Unit = {}) {
    val c = Owed.colors
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 90 }
    }
    AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut()) {
        Column(Modifier.fillMaxWidth().background(c.bar)) {
            // same height and margins as the pushed screens' bar, so buttons never jump
            Box(Modifier.fillMaxWidth().statusBarsPadding().height(NavBarHeight)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 72.dp),
                )
                Row(
                    Modifier.align(Alignment.CenterEnd).padding(end = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.separator))
        }
    }
}

// ---------------------------------------------------------------- amount + keypad

/** Big amount like the iOS Wallet/Cash screens. Tap the currency to pick another. */
@Composable
fun AmountDisplay(
    input: String,
    currency: String,
    color: Color,
    onCurrency: ((String) -> Unit)?,
    onClick: () -> Unit,
) {
    val c = Owed.colors
    val locale = currentLocale()
    val symbol = remember(currency, locale) {
        runCatching { Currency.getInstance(currency).getSymbol(locale) }.getOrDefault(currency)
    }
    var picking by remember { mutableStateOf(false) }
    // Read here (inside the sheet), so it controls the sheet's own text fields.
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                focus.clearFocus(force = true)
                keyboard?.hide()
                onClick()
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // typing roll: new digits rise into place, changed ones roll over
        val big = TextStyle(
            fontSize = if (input.length > 8) 44.sp else 56.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1.5).sp,
        )
        val tone by androidx.compose.animation.animateColorAsState(if (input.isEmpty()) c.tertiary else color, label = "amount")
        val sep = decimalSeparator()
        val isSum = input.drop(1).any { it == '+' || it == '-' }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(symbol, style = big, color = tone, maxLines = 1)
            if (isSum) {
                // each number grouped on its own: "1.250 + 45,5"
                val shown = Regex("[+-]|[^+-]+").findAll(input).joinToString("") { m ->
                    when (m.value) { "+" -> " + "; "-" -> " − "; else -> groupDigits(m.value, sep, locale) }
                }
                OdometerText(shown, big.copy(fontSize = if (shown.length > 12) 30.sp else 40.sp), tone)
            } else {
                OdometerText(groupDigits(input.ifEmpty { "0" }, sep, locale), big, tone)
            }
        }
        if (isSum) {
            val total = app.owed.data.Money.parse(input, currency, allowZeroOrNegative = true)
            Text(
                "= " + (total?.let { app.owed.data.Money.format(it, currency, locale) } ?: "…"),
                style = MaterialTheme.typography.titleMedium, color = c.secondary,
            )
        }
        Box {
            Row(
                Modifier
                    .clip(CircleShape)
                    .then(if (onCurrency != null) Modifier.clickable { picking = true } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    currency,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (onCurrency != null) c.blue else c.secondary,
                )
                if (onCurrency != null) {
                    Spacer(Modifier.width(3.dp))
                    Icon(UpDownIcon, null, tint = c.blue, modifier = Modifier.size(14.dp))
                }
            }
            if (onCurrency != null) {
                CurrencyMenu(picking, currency, onDismiss = { picking = false }) { onCurrency(it); picking = false }
            }
        }
    }
}

/** "1234567,5" -> "1.234.567,5" while typing (grouping by the language's rules). */
fun groupDigits(input: String, sep: Char, locale: java.util.Locale): String {
    val group = DecimalFormatSymbols.getInstance(locale).groupingSeparator.let { if (it == sep) ' ' else it }
    val intPart = input.substringBefore(sep)
    val rest = if (input.contains(sep)) sep + input.substringAfter(sep) else ""
    val grouped = intPart.reversed().chunked(3).joinToString(group.toString()).reversed()
    return grouped + rest
}

/** Pop-up menu with the app's look: rounded like a card, on the raised surface colour, with a hairline rim. */
@Composable
fun IosMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val c = Owed.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = c.cardElevated,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, c.rim),
        content = content,
    )
}

/** One choice in an [IosMenu], with a check mark on the current one. */
@Composable
fun MenuChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = Owed.colors
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = c.label) },
        onClick = onClick,
        trailingIcon = { if (selected) Icon(Icons.Default.Check, null, tint = c.blue) },
    )
}

/** "Value ⌃⌄": the label of a pop-up button, in the tint colour. */
@Composable
fun PopUpLabel(text: String, color: Color = Owed.colors.blue) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Icon(UpDownIcon, null, tint = color, modifier = Modifier.size(14.dp))
    }
}

/** Currency list: the home currency first, then the rest, each with its local name. */
@Composable
fun CurrencyMenu(expanded: Boolean, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = Owed.colors
    val locale = currentLocale()
    val main = LocalMainCurrency.current
    val codes = remember(main) { (listOf(main) + Money.currencies).distinct() }
    IosMenu(expanded = expanded, onDismiss = onDismiss, modifier = Modifier.heightIn(max = 380.dp)) {
        codes.forEach { code ->
            val cur = runCatching { Currency.getInstance(code) }.getOrNull()
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(code, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
                        Text(
                            cur?.getDisplayName(locale)?.replaceFirstChar { it.titlecase(locale) } ?: code,
                            color = c.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                onClick = { onPick(code) },
                trailingIcon = { if (code == selected) Icon(Icons.Default.Check, null, tint = c.blue) },
            )
        }
    }
}

/** 1-9, decimal separator (hidden for currencies without cents), 0, backspace. */
@Composable
fun Keypad(decimals: Int = 2, onKey: (Char) -> Unit) {
    val c = Owed.colors
    val haptics = rememberHaptics()
    val sep = decimalSeparator()
    // a small calculator column (+ − =) in Business mode; Simple mode keeps just the numbers
    val calc = LocalSimple.current.not()
    val rows = if (calc) listOf("123+", "456-", "789=", (if (decimals > 0) "$sep" else " ") + "0<")
        else listOf("123", "456", "789", (if (decimals > 0) "$sep" else " ") + "0<")
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    // in the calculator layout the backspace spans the last two columns
                    val w = if (calc && k == '<') 2f else 1f
                    val op = k == '+' || k == '-' || k == '='
                    Box(
                        Modifier
                            .weight(w)
                            .height(50.dp)
                            .then(
                                when (k) {
                                    ' ' -> Modifier
                                    // Hold backspace to clear the whole amount
                                    '<' -> Modifier.clip(ControlShape).pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = { haptics.tick(); onKey('<') },
                                            onLongPress = { haptics.success(); repeat(40) { onKey('<') } },
                                        )
                                    }
                                    // number keys are made of the card surface and press in like real keys
                                    else -> Modifier.kermaSurface(c, ControlShape, { haptics.tick(); onKey(k) }, shadow = 2.dp)
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (k) {
                            '<' -> Icon(BackspaceIcon, stringResource(R.string.delete), tint = c.label, modifier = Modifier.size(26.dp))
                            ' ' -> Unit
                            '-' -> Text("−", fontSize = 26.sp, fontWeight = FontWeight.Medium, color = c.blue)
                            else -> Text(k.toString(), fontSize = 26.sp, fontWeight = FontWeight.Medium, color = if (op) c.blue else c.label)
                        }
                    }
                }
            }
        }
    }
}

/** Decimal separator the keypad uses for the current language. */
@Composable
fun decimalSeparator(): Char {
    val sep = DecimalFormatSymbols.getInstance(currentLocale()).decimalSeparator
    return if (sep == ',' || sep == '.') sep else '.'
}

/** Horizontal row of one-tap suggestions. */
@Composable
fun ChipRow(items: List<String>, selected: String?, color: Color = Owed.colors.blue, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { Chip(it, selected == it, color) { onPick(it) } }
    }
}

// ---------------------------------------------------------------- swipe actions

/**
 * iOS-style swipe actions. Swipe right = primary (green), swipe left = delete (red).
 * The row springs back; the action runs once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeRow(
    startLabel: String?,
    onStart: (() -> Unit)?,
    endLabel: String,
    onEnd: () -> Unit,
    content: @Composable () -> Unit,
) {
    val c = Owed.colors
    val haptics = rememberHaptics()
    var lastFire by remember { mutableLongStateOf(0L) }
    // The swipe state is remembered once; read the latest callbacks so actions use current data.
    val start by rememberUpdatedState(onStart)
    val end by rememberUpdatedState(onEnd)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            val now = SystemClock.elapsedRealtime()
            if (v != SwipeToDismissBoxValue.Settled && now - lastFire < 700) return@rememberSwipeToDismissBoxState false
            if (v != SwipeToDismissBoxValue.Settled) lastFire = now
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> start?.let { haptics.success(); it() }
                SwipeToDismissBoxValue.EndToStart -> { haptics.success(); end() }
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false // always spring back
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = onStart != null,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val bg = if (toEnd) c.green else c.red
            // nothing behind the row until it actually moves, so the card's soft tone shows through
            if (state.dismissDirection != SwipeToDismissBoxValue.Settled) Box(
                Modifier.fillMaxSize().background(bg).padding(horizontal = 22.dp),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (toEnd) Icons.Default.Check else Icons.Default.Delete, null, tint = Color.White, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (toEnd) startLabel.orEmpty() else endLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    ) {
        // at rest the row is see-through (the card's gradient shows); while swiping it covers the action colour
        val moving = state.dismissDirection != SwipeToDismissBoxValue.Settled
        Box(Modifier.background(if (moving) c.cardMid else Color.Transparent)) { content() }
    }
}

// ---------------------------------------------------------------- undo bar & success check

/** Dark pill at the bottom: "Deleted · Undo". */
@Composable
fun UndoBar(message: String?, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    // Keep showing the last text while the bar slides out.
    val lastMessage = remember { mutableStateOf("") }
    if (message != null && lastMessage.value != message) lastMessage.value = message
    val last = lastMessage.value
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xF0222224))
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(last, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.undo),
                color = Color(0xFF0A84FF),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onUndo)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

/** Apple-Pay-style "done" check that pops in for a moment. [trigger] > 0 and changing shows it. */
@Composable
fun SuccessCheck(trigger: Int, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            visible = true
            delay(850)
            visible = false
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(initialScale = 0.6f) + fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Column(
            Modifier
                .size(150.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Owed.colors.alert.copy(alpha = 0.96f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Owed.colors.green),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.status_settled), style = MaterialTheme.typography.titleMedium)
        }
    }
}
