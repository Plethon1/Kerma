package app.owed.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import app.owed.Reminders
import app.owed.data.RemindLead
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.owed.Contacts
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.owed.R
import app.owed.data.Categories
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.Debt
import app.owed.data.DebtUi
import app.owed.data.Money
import app.owed.data.Payment
import app.owed.data.Repeat
import app.owed.data.Person
import app.owed.data.Txn
import app.owed.data.epochDayToMillis
import app.owed.data.keypadInput
import app.owed.data.millisToEpochDay
import app.owed.ui.theme.LocalOwed
import app.owed.ui.theme.Owed
import app.owed.ui.theme.directionTint
import java.time.LocalDate

private const val DAY_MS = 86_400_000L
internal const val SHEET_PREFS = "ui"
private const val PREFS = SHEET_PREFS
internal const val LAST_CURRENCY = "last_currency"

/** Keeps digits and decimal separators (and a leading minus when allowed). */
private fun cleanAmount(s: String, allowMinus: Boolean = false): String {
    val body = s.filter { it.isDigit() || it == '.' || it == ',' }
    return if (allowMinus && s.trimStart().startsWith("-")) "-$body" else body
}

/** Cents → keypad text in the current language ("12,5" in Greek, "12.5" in English). */
internal fun keypadText(cents: Long, cur: String, sep: Char): String = Money.plain(cents, cur).replace('.', sep)

// ---------------------------------------------------------------- shared pieces

/** iOS sheet header: Cancel · Title · Save */
@Composable
internal fun SheetHeader(
    title: String,
    canSave: Boolean,
    onCancel: () -> Unit,
    beforeSave: ((proceed: () -> Unit) -> Unit)? = null,
    onSave: () -> Unit,
) {
    val c = Owed.colors
    // "Save" becomes a green "✓ Saved" for a moment, then the sheet closes
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { kotlinx.coroutines.delay(380); onSave() } }
    Box(Modifier.fillMaxWidth().height(44.dp)) {
        Text(
            stringResource(R.string.cancel),
            color = c.blue,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.align(Alignment.CenterStart).clickable(enabled = !done, onClick = onCancel),
        )
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.Center))
        androidx.compose.animation.AnimatedContent(
            targetState = done,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 520f), initialScale = 0.6f) +
                    androidx.compose.animation.fadeIn()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
            },
            label = "save",
            modifier = Modifier.align(Alignment.CenterEnd),
        ) { isDone ->
            if (isDone) {
                Row(
                    Modifier.clip(CircleShape).background(c.green).padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DrawnCheck(Color.White, 16.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.saved), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Text(
                    stringResource(R.string.save),
                    color = if (canSave) c.blue else c.tertiary,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(enabled = canSave) { if (beforeSave != null) beforeSave { done = true } else done = true },
                )
            }
        }
    }
}

/**
 * Full-height sheet: scrolling form on top, optional fixed [bottom] (the keypad).
 * When [dirty], swiping it away, tapping outside, Back or Cancel first ask "Discard this entry?".
 * The content gets a `close` action that goes through the same check.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SheetFrame(
    onDismiss: () -> Unit,
    dirty: Boolean = false,
    bottom: @Composable () -> Unit = {},
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val base = Owed.colors
    val elevated = base.raised()
    var askDiscard by remember { mutableStateOf(false) }
    val isDirty by rememberUpdatedState(dirty)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { v ->
            if (v == SheetValue.Hidden && isDirty) {
                askDiscard = true
                false
            } else true
        },
    )
    val close: () -> Unit = { if (isDirty) askDiscard = true else onDismiss() }
    TrackSheetOpen() // the + buttons turn into × while this is open
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = elevated.bg,
    ) {
      CompositionLocalProvider(LocalOwed provides elevated) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().imePadding()) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) { content(close) }
            bottom()
        }
      }
    }
    if (askDiscard) {
        IosAlert(
            title = stringResource(R.string.discard_title),
            message = null,
            confirmText = stringResource(R.string.discard),
            destructive = true,
            onConfirm = { askDiscard = false; onDismiss() },
            onDismiss = { askDiscard = false },
        )
    }
}

@Composable
internal fun DateRow(label: String, day: Long?, onClick: () -> Unit, onClear: (() -> Unit)?) {
    val c = Owed.colors
    ListRow(label, onClick = onClick) {
        if (day != null) {
            Text(dateText(day), color = c.blue, style = MaterialTheme.typography.bodyLarge)
            if (onClear != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Default.Close,
                    null,
                    tint = c.tertiary,
                    modifier = Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onClear),
                )
            }
        } else {
            Text(stringResource(R.string.no_due_date), color = c.tertiary, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatePick(initialDay: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialDay * DAY_MS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(it / DAY_MS) }
                onDismiss()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
internal fun ErrorText(text: String) {
    Text(
        text,
        color = Owed.colors.red,
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
    )
}

/** "More options ›" disclosure row. */
@Composable
private fun Disclosure(text: String, open: Boolean, onToggle: () -> Unit) {
    val c = Owed.colors
    val angle by animateFloatAsState(if (open) 90f else 0f, label = "chevron")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = c.blue, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.blue, modifier = Modifier.rotate(angle))
    }
}

// ---------------------------------------------------------------- debt: quick add / edit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtSheet(
    people: List<Person>,
    preset: Person?,
    initialTheyOweMe: Boolean,
    editing: DebtUi?,
    onDismiss: () -> Unit,
    onSave: (name: String, personId: Long?, debt: Debt, receipt: ByteArray?, removeReceipt: Boolean) -> Unit,
    knownTags: List<String> = emptyList(),
    history: List<Long> = emptyList(),
) {
    val c = Owed.colors
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val sep = decimalSeparator()
    val today = LocalDate.now()
    val e = editing?.debt

    var name by rememberSaveable { mutableStateOf(preset?.name ?: "") }
    var personId by rememberSaveable { mutableStateOf(preset?.id) }
    var direction by rememberSaveable { mutableIntStateOf(if (e?.theyOweMe ?: initialTheyOweMe) 0 else 1) }
    var amount by rememberSaveable { mutableStateOf(e?.let { keypadText(it.amountCents, it.currency, sep) } ?: "") }
    val main = LocalMainCurrency.current
    var currency by rememberSaveable {
        mutableStateOf(e?.currency ?: prefs.getString(LAST_CURRENCY, null) ?: main)
    }
    var title by rememberSaveable { mutableStateOf(e?.title ?: "") }
    var note by rememberSaveable { mutableStateOf(e?.note ?: "") }
    var day by rememberSaveable { mutableStateOf(e?.let { millisToEpochDay(it.createdAt) } ?: today.toEpochDay()) }
    var due by rememberSaveable { mutableStateOf(e?.dueDate) }
    // new entries count as cash from / into your balance; switch off for bills or services
    var cashMoved by rememberSaveable { mutableStateOf(e?.cashMoved ?: true) }
    var debtRepeat by rememberSaveable { mutableStateOf(e?.repeat?.let { Repeat.kind(it) } ?: Repeat.NONE) }
    var remindEvery by rememberSaveable { mutableStateOf(e?.remindEvery ?: 0) }
    var remindLead by rememberSaveable { mutableStateOf(e?.remindLead ?: RemindLead.SETTINGS) }
    var tags by rememberSaveable { mutableStateOf(e?.tags ?: "") }
    val business = !LocalSimple.current
    var newReceipt by remember { mutableStateOf<ByteArray?>(null) }
    var dropReceipt by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val picker = rememberReceiptPicker { newReceipt = it; dropReceipt = false; haptics.tick() }
    val receipt = rememberReceipt(if (dropReceipt || e == null) null else app.owed.Receipts.debtKey(e.id), newReceipt, max = 320)
    var leadOpen by remember { mutableStateOf(false) }
    var remindersOn by remember { mutableStateOf(Reminders.isOn(ctx) && !Reminders.needsPermission(ctx)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { Reminders.setOn(ctx, true); remindersOn = true; haptics.success() }
    }
    var repeatOpen by remember { mutableStateOf(false) }
    var remindOpen by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(editing != null) }
    var pickingDay by remember { mutableStateOf(false) }
    var pickingDue by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val focused = remember { mutableStateMapOf<String, Boolean>() }
    val keypadVisible = focused.values.none { it }

    // Optional contacts (Settings → Contacts): names only, read on this phone while typing or picking
    val askName = preset == null && editing == null
    val contactsOn = remember { askName && Contacts.isOn(ctx) }
    var contactHits by remember { mutableStateOf(emptyList<String>()) }
    val scope = rememberCoroutineScope()
    fun choose(picked: String) {
        // someone already in Kerma with this name: use them, so no duplicate is made
        val match = people.firstOrNull { it.name.trim().equals(picked.trim(), ignoreCase = true) }
        name = match?.name ?: picked
        personId = match?.id
        haptics.tick()
        focus.clearFocus()
    }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch {
            withContext(Dispatchers.IO) { Contacts.nameOf(ctx, uri) }?.let(::choose)
        }
    }
    if (contactsOn) {
        LaunchedEffect(name, personId) {
            val q = name.trim()
            if (q.isEmpty() || personId != null) {
                contactHits = emptyList()
                return@LaunchedEffect
            }
            delay(150) // wait for a pause in typing
            val known = people.map { it.name.trim().lowercase() }.toSet()
            contactHits = withContext(Dispatchers.IO) { Contacts.search(ctx, q) }
                .filter { it.lowercase() != q.lowercase() && it.lowercase() !in known }
        }
    }

    val theyOweMe = direction == 0
    val tint = directionTint(theyOweMe)
    val cents = Money.parse(amount, currency)
    val alreadyPaid = editing?.paid ?: 0L
    val belowPaid = cents != null && cents < alreadyPaid
    val canSave = !saved && (editing != null || name.isNotBlank()) && cents != null && !belowPaid
    val currencyLocked = editing != null && editing.payments.isNotEmpty()
    val (checkAmount, amountDialog) = rememberAmountCheck(cents, currency, history)

    val dirty = !saved && if (e == null) {
        amount.isNotEmpty() || title.isNotBlank() || note.isNotBlank() || (preset == null && name.isNotBlank())
    } else {
        cents != e.amountCents || title != e.title || note != e.note || due != e.dueDate || cashMoved != e.cashMoved ||
            debtRepeat != Repeat.kind(e.repeat) || remindEvery != e.remindEvery || remindLead != e.remindLead || tags != e.tags ||
            newReceipt != null || dropReceipt
    }
    SheetFrame(
        onDismiss = onDismiss,
        dirty = dirty,
        bottom = {
            if (keypadVisible) {
                val dec = Money.digits(currency)
                Keypad(dec) { amount = keypadInput(amount, it, sep, dec) }
            }
        },
    ) { close ->
        SheetHeader(
            title = stringResource(if (editing != null) R.string.edit_debt else R.string.add_debt),
            canSave = canSave,
            onCancel = close,
            beforeSave = checkAmount,
            onSave = {
                saved = true
                haptics.success()
                if (editing == null) prefs.edit().putString(LAST_CURRENCY, currency).apply()
                val createdAt = when {
                    e != null && millisToEpochDay(e.createdAt) == day -> e.createdAt
                    e == null && day == today.toEpochDay() -> System.currentTimeMillis()
                    else -> epochDayToMillis(day)
                }
                onSave(
                    name, personId,
                    Debt(
                        id = e?.id ?: 0,
                        personId = e?.personId ?: (personId ?: 0),
                        title = title.trim(),
                        amountCents = cents!!,
                        currency = currency,
                        theyOweMe = theyOweMe,
                        createdAt = createdAt,
                        dueDate = due,
                        note = note.trim(),
                        cashMoved = cashMoved,
                        repeat = Repeat.encode(debtRepeat, LocalDate.ofEpochDay(day).dayOfMonth),
                        remindEvery = remindEvery,
                        remindLead = remindLead,
                        tags = app.owed.data.parseTags(tags).joinToString(", "),
                    ),
                    newReceipt, dropReceipt && newReceipt == null,
                )
            },
        )
        Spacer(Modifier.height(10.dp))

        if (editing == null) {
            SegmentedControl(
                options = listOf(stringResource(R.string.direction_they_owe), stringResource(R.string.direction_i_owe)),
                selected = direction,
                onSelect = { direction = it },
            )
        }

        AmountDisplay(
            input = amount,
            currency = currency,
            color = tint,
            onCurrency = if (currencyLocked) null else ({ currency = it }),
            onClick = { focus.clearFocus() },
        )
        if (belowPaid) ErrorText(stringResource(R.string.error_below_paid, money(alreadyPaid, currency)))
        if (editing == null) {
            ChipRow(listOf("5", "10", "20", "50", "100"), selected = amount, color = tint) { amount = it }
        }
        Spacer(Modifier.height(14.dp))

        GroupedCard {
            if (preset == null && editing == null) {
                FormField(
                    value = name,
                    onChange = { name = it; personId = null },
                    placeholder = stringResource(if (theyOweMe) R.string.person_name else R.string.creditor_name),
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    onFocusChange = { focused["name"] = it },
                    trailing = if (contactsOn) ({
                        Icon(
                            ContactIcon,
                            stringResource(R.string.contacts_pick),
                            tint = c.blue,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    app.owed.security.AppLock.expectReturn()
                                    runCatching { pickContact.launch(null) }
                                        .onFailure { app.owed.security.AppLock.cancelReturn() }
                                }
                                .padding(8.dp),
                        )
                    }) else null,
                )
                RowSeparator()
            }
            FormField(
                value = title,
                onChange = { title = it },
                placeholder = stringResource(R.string.what_for),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onFocusChange = { focused["title"] = it },
                trailing = if (business) ({
                    ReceiptTrailing(receipt, picker.takePhoto, picker.choose, { viewing = true }, { newReceipt = null; dropReceipt = true })
                }) else null,
            )
        }

        // People you already have, as one-tap picks (filtered while typing)
        if (preset == null && editing == null) {
            val suggestions = people
                .filter { it.id != personId && (name.isBlank() || it.name.contains(name.trim(), ignoreCase = true)) }
                .take(12)
            val fromContacts = if (personId == null) contactHits else emptyList()
            if (suggestions.isNotEmpty() || fromContacts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    suggestions.forEach { p ->
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(c.card)
                                .clickable { name = p.name; personId = p.id; haptics.tick() }
                                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(p.name, tint, size = 26.dp, photoId = p.id)
                            Spacer(Modifier.width(6.dp))
                            Text(p.name, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    // from the phone's contacts: same chip, marked with the contacts sign instead of initials
                    fromContacts.forEach { n ->
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(c.card)
                                .clickable { choose(n) }
                                .padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(ContactIcon, null, tint = c.secondary, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(n, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // One-tap descriptions
        Spacer(Modifier.height(10.dp))
        ChipRow(stringArrayResource(R.array.quick_descriptions).toList(), selected = title) { title = it }

        // Cash from / into my balance: on by default, always in view (it changes the balance)
        Spacer(Modifier.height(14.dp))
        GroupedCard {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (theyOweMe) R.string.cash_lent else R.string.cash_borrowed),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                IosSwitch(cashMoved) { cashMoved = it; haptics.tick() }
            }
        }
        SectionFooter(stringResource(if (theyOweMe) R.string.cash_lent_hint else R.string.cash_borrowed_hint))

        Spacer(Modifier.height(4.dp))
        Disclosure(stringResource(R.string.more_options), more) { more = !more; focus.clearFocus() }

        AnimatedVisibility(more) {
            Column {
                GroupedCard {
                    DateRow(stringResource(R.string.date), day, { pickingDay = true }, null)
                    RowSeparator()
                    DateRow(stringResource(R.string.due_date), due, { pickingDue = true }, if (due != null) ({ due = null }) else null)
                    RowSeparator()
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            R.string.quick_1w to today.plusWeeks(1),
                            R.string.quick_2w to today.plusWeeks(2),
                            R.string.quick_1m to today.plusMonths(1),
                        ).forEach { (label, date) ->
                            Chip(stringResource(label), selected = due == date.toEpochDay()) { due = date.toEpochDay() }
                        }
                    }
                    RowSeparator()
                    // Repeat: a new entry on each date (rent you owe a friend every month)
                    ListRow(stringResource(R.string.repeat), onClick = { repeatOpen = true }) {
                        Box {
                            PopUpLabel(stringResource((REPEATS.firstOrNull { it.first == debtRepeat } ?: REPEATS[0]).second))
                            IosMenu(expanded = repeatOpen, onDismiss = { repeatOpen = false }) {
                                REPEATS.forEach { (k, label) ->
                                    MenuChoice(stringResource(label), selected = debtRepeat == k) { debtRepeat = k; repeatOpen = false; haptics.tick() }
                                }
                            }
                        }
                    }
                    RowSeparator()
                    FormField(
                        value = note,
                        onChange = { note = it },
                        placeholder = stringResource(R.string.note),
                        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        singleLine = false,
                        onFocusChange = { focused["note"] = it },
                    )
                    if (business) {
                        RowSeparator()
                        FormField(
                            value = tags,
                            onChange = { tags = it },
                            placeholder = stringResource(R.string.tags_hint),
                            onFocusChange = { focused["tags"] = it },
                        )
                    }
                }
                if (business) TagSuggestions(tags, knownTags, tint) { tags = it }

                // This debt's own reminders
                SectionHeader(stringResource(R.string.debt_reminders))
                GroupedCard {
                    if (due != null) {
                        // deadline: as in Settings, off, or its own lead time
                        ListRow(stringResource(R.string.deadline_reminder), onClick = { leadOpen = true }) {
                            Box {
                                PopUpLabel(stringResource((LEADS.firstOrNull { it.first == remindLead } ?: LEADS[0]).second))
                                IosMenu(expanded = leadOpen, onDismiss = { leadOpen = false }) {
                                    LEADS.forEach { (k, label) ->
                                        MenuChoice(stringResource(label), selected = remindLead == k) { remindLead = k; leadOpen = false; haptics.tick() }
                                    }
                                }
                            }
                        }
                        RowSeparator()
                    }
                    // Keep reminding until it is paid
                    ListRow(stringResource(R.string.remind_until_paid), onClick = { remindOpen = true }) {
                        Box {
                            PopUpLabel(stringResource((REMINDS.firstOrNull { it.first == remindEvery } ?: REMINDS[0]).second))
                            IosMenu(expanded = remindOpen, onDismiss = { remindOpen = false }) {
                                REMINDS.forEach { (k, label) ->
                                    MenuChoice(stringResource(label), selected = remindEvery == k) { remindEvery = k; remindOpen = false; haptics.tick() }
                                }
                            }
                        }
                    }
                }
                SectionFooter(
                    stringResource(if (due != null && remindLead >= 0) R.string.deadline_reminder_footer else R.string.remind_footer)
                )
                // a reminder was chosen but reminders are off in Settings: say so, and offer to turn them on here
                val wantsReminder = remindEvery > 0 || (due != null && remindLead >= 0)
                AnimatedVisibility(wantsReminder && !remindersOn) {
                    GroupedCard(Modifier.padding(top = 8.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.reminders_off_warning), style = MaterialTheme.typography.bodyMedium, color = c.orange)
                            Spacer(Modifier.height(10.dp))
                            TintButton(stringResource(R.string.reminders_turn_on), c.blue, Modifier.fillMaxWidth()) {
                                if (Reminders.needsPermission(ctx) && android.os.Build.VERSION.SDK_INT >= 33) {
                                    askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    Reminders.setOn(ctx, true); remindersOn = true; haptics.success()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickingDay) DatePick(day, { day = it }, { pickingDay = false })
    if (pickingDue) DatePick(due ?: today.plusWeeks(1).toEpochDay(), { due = it }, { pickingDue = false })
    if (viewing && receipt != null) {
        val full = rememberReceipt(if (dropReceipt || e == null) null else app.owed.Receipts.debtKey(e.id), newReceipt, max = 1600)
        ReceiptViewer(full ?: receipt) { viewing = false }
    }
    amountDialog()
}

// ---------------------------------------------------------------- repayment: add / edit

@Composable
fun PaymentSheet(
    d: DebtUi,
    personName: String,
    editing: Payment?,
    onDismiss: () -> Unit,
    onConfirm: (cents: Long, note: String) -> Unit,
) {
    val c = Owed.colors
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val sep = decimalSeparator()
    val cur = d.debt.currency
    // Overpayment guard: never more than what is still owed (plus this payment's own value when editing).
    val max = d.remaining + (editing?.amountCents ?: 0L)
    var amount by rememberSaveable { mutableStateOf(editing?.let { keypadText(it.amountCents, cur, sep) } ?: "") }
    var note by rememberSaveable { mutableStateOf(editing?.note ?: "") }
    var saved by remember { mutableStateOf(false) }
    var noteFocused by remember { mutableStateOf(false) }
    val cents = Money.parse(amount, cur)
    val tooMuch = cents != null && cents > max

    SheetFrame(
        onDismiss = onDismiss,
        dirty = !saved && (if (editing == null) amount.isNotEmpty() else cents != editing.amountCents || note != editing.note),
        bottom = {
            if (!noteFocused) {
                val dec = Money.digits(cur)
                Keypad(dec) { amount = keypadInput(amount, it, sep, dec) }
            }
        },
    ) { close ->
        SheetHeader(
            title = stringResource(if (editing != null) R.string.edit_payment else R.string.add_payment),
            canSave = !saved && cents != null && !tooMuch,
            onCancel = close,
            onSave = { saved = true; haptics.success(); onConfirm(cents!!, note) },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            listOf(personName, d.debt.title).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = c.secondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        AmountDisplay(amount, cur, c.green, null) { focus.clearFocus() }
        if (tooMuch) {
            ErrorText(stringResource(R.string.error_overpay, money(max, cur)))
        } else {
            Text(
                stringResource(R.string.remaining, money(d.remaining, cur)),
                style = MaterialTheme.typography.labelMedium,
                color = c.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        if (editing == null && d.remaining > 0) {
            val all = stringResource(R.string.pay_all, money(d.remaining, cur))
            val half = stringResource(R.string.pay_half, money(d.remaining / 2, cur))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Chip(all, selected = cents == d.remaining, color = c.green) {
                    amount = keypadText(d.remaining, cur, sep); haptics.tick()
                }
                if (d.remaining >= 2) {
                    Chip(half, selected = cents == d.remaining / 2, color = c.green) {
                        amount = keypadText(d.remaining / 2, cur, sep); haptics.tick()
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        GroupedCard {
            FormField(
                value = note,
                onChange = { note = it },
                placeholder = stringResource(R.string.note),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onFocusChange = { noteFocused = it },
            )
        }
    }
}

// ---------------------------------------------------------------- income / expense: add / edit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TxnSheet(
    editing: Txn?,
    initialIncome: Boolean,
    customIncome: List<String>,
    customExpense: List<String>,
    onDismiss: () -> Unit,
    onSave: (Txn, ByteArray?, Boolean) -> Unit,
    onDelete: (Txn) -> Unit,
    knownTags: List<String> = emptyList(),
    history: List<Long> = emptyList(),
) {
    val c = Owed.colors
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val sep = decimalSeparator()
    val today = LocalDate.now()
    var kind by rememberSaveable { mutableIntStateOf(if (editing?.isIncome ?: initialIncome) 0 else 1) }
    var amount by rememberSaveable { mutableStateOf(editing?.let { keypadText(it.amountCents, it.currency, sep) } ?: "") }
    val main = LocalMainCurrency.current
    var currency by rememberSaveable {
        mutableStateOf(editing?.currency ?: prefs.getString(LAST_CURRENCY, null) ?: main)
    }
    var category by rememberSaveable { mutableStateOf(editing?.category) }
    var repeatKind by rememberSaveable { mutableIntStateOf(Repeat.kind(editing?.repeat ?: 0)) }
    var day by rememberSaveable { mutableStateOf(editing?.date ?: today.toEpochDay()) }
    var note by rememberSaveable { mutableStateOf(editing?.note ?: "") }
    var tags by rememberSaveable { mutableStateOf(editing?.tags ?: "") }
    var tagsFocused by remember { mutableStateOf(false) }
    val business = !LocalSimple.current
    var newReceipt by remember { mutableStateOf<ByteArray?>(null) }
    var dropReceipt by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val picker = rememberReceiptPicker { newReceipt = it; dropReceipt = false; haptics.tick() }
    val receipt = rememberReceipt(if (dropReceipt || editing == null) null else app.owed.Receipts.txnKey(editing.id), newReceipt, max = 320)
    var picking by remember { mutableStateOf(false) }
    var repeatMenu by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var noteFocused by remember { mutableStateOf(false) }

    var typing by rememberSaveable { mutableStateOf(false) }
    var customText by rememberSaveable { mutableStateOf("") }
    var nameFocused by remember { mutableStateOf(false) }

    val kindKey = if (kind == 0) Txn.INCOME else Txn.EXPENSE
    val builtIn = Categories.forKind(kindKey)
    val otherBuiltIn = Categories.forKind(if (kind == 0) Txn.EXPENSE else Txn.INCOME)
    val customs = ((if (kind == 0) customIncome else customExpense) +
        listOfNotNull(category?.takeIf { !typing && it.isNotBlank() && categoryRes(it) == null }))
        .distinct().take(10)
    val cat = when {
        typing -> customText.trim()
        else -> category?.takeIf { it.isNotBlank() && it !in otherBuiltIn } ?: builtIn.last()
    }
    val cents = Money.parse(amount, currency)
    val canSave = !saved && cents != null && cat.isNotBlank()
    val tint = if (kind == 0) c.income else c.expense
    val (checkAmount, amountDialog) = rememberAmountCheck(cents, currency, history)

    SheetFrame(
        onDismiss = onDismiss,
        dirty = !saved && (newReceipt != null || dropReceipt || if (editing == null) amount.isNotEmpty() || note.isNotBlank()
            else cents != editing.amountCents || note != editing.note || day != editing.date || cat != editing.category || tags != editing.tags),
        bottom = {
            if (!noteFocused && !nameFocused && !tagsFocused) {
                val dec = Money.digits(currency)
                Keypad(dec) { amount = keypadInput(amount, it, sep, dec) }
            }
        },
    ) { close ->
        SheetHeader(
            title = stringResource(if (editing != null) R.string.edit_transaction else R.string.add_transaction),
            canSave = canSave,
            onCancel = close,
            beforeSave = checkAmount,
            onSave = {
                saved = true
                haptics.success()
                if (editing == null) prefs.edit().putString(LAST_CURRENCY, currency).apply()
                onSave(
                    Txn(
                        id = editing?.id ?: 0,
                        kind = kindKey,
                        amountCents = cents!!,
                        currency = currency,
                        category = cat,
                        date = day,
                        note = note,
                        createdAt = editing?.createdAt ?: System.currentTimeMillis(),
                        repeat = Repeat.encode(repeatKind, LocalDate.ofEpochDay(day).dayOfMonth),
                        book = editing?.book ?: 0,
                        tags = tags,
                    ),
                    newReceipt, dropReceipt && newReceipt == null,
                )
            },
        )
        Spacer(Modifier.height(10.dp))
        SegmentedControl(
            options = listOf(stringResource(R.string.income), stringResource(R.string.expense)),
            selected = kind,
            onSelect = { kind = it },
        )
        AmountDisplay(amount, currency, tint, { currency = it }) { focus.clearFocus() }

        SectionHeader(stringResource(R.string.category), Modifier.padding(bottom = 0.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            builtIn.forEach { key ->
                Chip(
                    (categoryEmoji(key)?.let { "$it " } ?: "") + categoryLabel(key),
                    selected = !typing && key == cat,
                    color = tint,
                ) { category = key; typing = false; haptics.tick() }
            }
            customs.forEach { name ->
                Chip(name, selected = !typing && name == cat, color = tint) { category = name; typing = false; haptics.tick() }
            }
            Chip("＋ " + stringResource(R.string.custom_category), selected = typing, color = tint) {
                typing = true; haptics.tick()
            }
        }
        if (typing) {
            Spacer(Modifier.height(10.dp))
            GroupedCard {
                FormField(
                    value = customText,
                    onChange = { customText = it.take(40) },
                    placeholder = stringResource(R.string.category_name),
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    onFocusChange = { nameFocused = it },
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // date · repeat · description: one card, like an iOS Calendar event
        GroupedCard {
            DateRow(stringResource(R.string.date), day, { picking = true }, null)
            RowSeparator()
            ListRow(stringResource(R.string.repeat), onClick = { repeatMenu = true }) {
                Box {
                    PopUpLabel(stringResource((REPEATS.firstOrNull { it.first == repeatKind } ?: REPEATS[0]).second))
                    IosMenu(expanded = repeatMenu, onDismiss = { repeatMenu = false }) {
                        REPEATS.forEach { (k, label) ->
                            MenuChoice(stringResource(label), selected = repeatKind == k) {
                                repeatKind = k; repeatMenu = false; haptics.tick()
                            }
                        }
                    }
                }
            }
            RowSeparator()
            FormField(
                value = note,
                onChange = { note = it },
                placeholder = stringResource(R.string.description),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onFocusChange = { noteFocused = it },
                trailing = if (business) ({
                    ReceiptTrailing(receipt, picker.takePhoto, picker.choose, { viewing = true }, { newReceipt = null; dropReceipt = true })
                }) else null,
            )
            if (business) {
                RowSeparator()
                FormField(
                    value = tags,
                    onChange = { tags = it },
                    placeholder = stringResource(R.string.tags_hint),
                    onFocusChange = { tagsFocused = it },
                )
            }
        }
        if (business) TagSuggestions(tags, knownTags, tint) { tags = it }
        if (repeatKind != Repeat.NONE) SectionFooter(stringResource(R.string.repeat_hint))
        if (day > today.toEpochDay()) {
            SectionFooter(
                stringResource(
                    if (kind == 0) R.string.scheduled_income_hint else R.string.scheduled_expense_hint,
                    dateText(day),
                )
            )
        }

        if (editing != null) {
            Spacer(Modifier.height(16.dp))
            GroupedCard {
                ListRow(stringResource(R.string.delete), onClick = { onDelete(editing) }, color = c.red)
            }
        }
    }

    if (picking) DatePick(day, { day = it }, { picking = false })
    if (viewing && receipt != null) {
        val full = rememberReceipt(if (dropReceipt || editing == null) null else app.owed.Receipts.txnKey(editing.id), newReceipt, max = 1600)
        ReceiptViewer(full ?: receipt) { viewing = false }
    }
    amountDialog()
}

private val LEADS = listOf(
    RemindLead.SETTINGS to R.string.lead_settings,
    RemindLead.OFF to R.string.remind_off,
    0 to R.string.lead_0,
    1 to R.string.lead_1,
    3 to R.string.lead_3,
    7 to R.string.lead_7,
)

private val REMINDS = listOf(
    0 to R.string.remind_off,
    1 to R.string.remind_daily,
    7 to R.string.remind_weekly,
    30 to R.string.remind_monthly,
)

private val REPEATS = listOf(
    Repeat.NONE to R.string.repeat_never,
    Repeat.WEEKLY to R.string.repeat_weekly,
    Repeat.MONTHLY to R.string.repeat_monthly,
    Repeat.YEARLY to R.string.repeat_yearly,
)

// ---------------------------------------------------------------- starting balance

@Composable
fun OpeningDialog(current: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    val main = LocalMainCurrency.current
    var text by rememberSaveable { mutableStateOf(Money.plain(current, main)) }
    val cents = Money.parse(text, main, allowZeroOrNegative = true)
    IosAlert(
        title = stringResource(R.string.opening_balance),
        message = stringResource(R.string.opening_balance_hint),
        confirmText = stringResource(R.string.save),
        confirmEnabled = cents != null,
        onConfirm = { onSave(cents!!); onDismiss() },
        onDismiss = onDismiss,
    ) {
        AlertField(
            value = text,
            onChange = { text = cleanAmount(it, allowMinus = true) },
            placeholder = "0",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
    }
}

// ---------------------------------------------------------------- first launch

/** Guess the home currency from the phone's region (falls back to euro). */
fun guessCurrency(locale: java.util.Locale): String =
    runCatching { java.util.Currency.getInstance(locale).currencyCode }.getOrNull()
        ?.takeIf { it in Money.currencies } ?: DEFAULT_CURRENCY

@Composable
fun WelcomeSheet(onDone: (currency: String, openingCents: Long) -> Unit, onSkip: () -> Unit) {
    val c = Owed.colors
    val sep = decimalSeparator()
    // Step survives the restart that changing the language causes
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Currency from the phone's region (e.g. Greece -> EUR), not from the app language
    val region = remember { android.content.res.Resources.getSystem().configuration.locales[0] }
    var currency by rememberSaveable { mutableStateOf(guessCurrency(region)) }
    var amount by rememberSaveable { mutableStateOf("") }
    val dec = Money.digits(currency)
    val currentLang = remember { androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag().orEmpty() }

    SheetFrame(
        onDismiss = onSkip,
        bottom = {
            if (step == 1) {
                Column {
                    Keypad(dec) { amount = keypadInput(amount, it, sep, dec) }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TintButton(stringResource(R.string.skip), c.gray, Modifier.weight(1f), onClick = onSkip)
                        Box(
                            Modifier
                                .weight(2f)
                                .height(48.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                                .background(c.blue)
                                .clickable { onDone(currency, Money.parse(amount, currency) ?: 0L) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.get_started),
                                color = androidx.compose.ui.graphics.Color.White,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
        },
    ) { _ ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            KermaMark(72.dp)
            Spacer(Modifier.height(14.dp))
            if (step == 0) {
                Text("🌐", style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.choose_language),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                GroupedCard {
                    (listOf("" to stringResource(R.string.lang_system)) + LANGUAGES).forEachIndexed { i, (tag, label) ->
                        if (i > 0) RowSeparator()
                        ListRow(label, onClick = {
                            step = 1
                            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                                if (tag.isEmpty()) androidx.core.os.LocaleListCompat.getEmptyLocaleList()
                                else androidx.core.os.LocaleListCompat.forLanguageTags(tag)
                            )
                        }) {
                            if (currentLang == tag) Icon(Icons.Default.Check, null, tint = c.blue)
                        }
                    }
                }
            } else {
                Text(
                    stringResource(R.string.welcome_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(R.string.tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.secondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                GroupedCard {
                    listOf(
                        "🤝" to R.string.welcome_point_debts,
                        "📅" to R.string.welcome_point_money,
                        "🔒" to R.string.welcome_point_private,
                    ).forEachIndexed { i, (emoji, text) ->
                        if (i > 0) RowSeparator(startIndent = 56.dp)
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(emoji, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(14.dp))
                            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.welcome_balance), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                AmountDisplay(amount, currency, c.label, { currency = it }) {}
            }
        }
    }
}

// ---------------------------------------------------------------- shared: tags, receipt, unusual amounts

/** Tags or projects for an entry ("work, trip"), with one-tap suggestions from tags used before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagSuggestions(tags: String, known: List<String>, color: Color, onChange: (String) -> Unit) {
    val have = app.owed.data.parseTags(tags).map { it.lowercase() }.toSet()
    val more = known.filter { it.lowercase() !in have }.take(8)
    if (more.isEmpty()) return
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        more.forEach { t ->
            Chip("#$t", false, color) {
                onChange((app.owed.data.parseTags(tags) + t).joinToString(", "))
            }
        }
    }
}

/** The receipt button at the end of a field: a camera sign, or the picture itself once there is one. */
@Composable
internal fun ReceiptTrailing(
    receipt: androidx.compose.ui.graphics.ImageBitmap?,
    onTake: () -> Unit,
    onChoose: () -> Unit,
    onView: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = Owed.colors
    var menu by remember { mutableStateOf(false) }
    Box {
        if (receipt != null) {
            androidx.compose.foundation.Image(receipt, stringResource(R.string.receipt), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).clickable { menu = true })
        } else {
            Icon(ReceiptIcon, stringResource(R.string.receipt_add), tint = c.blue,
                modifier = Modifier.size(36.dp).clip(CircleShape).clickable { menu = true }.padding(7.dp))
        }
        IosMenu(menu, onDismiss = { menu = false }) {
            if (receipt != null) MenuChoice(stringResource(R.string.receipt), false) { menu = false; onView() }
            MenuChoice(stringResource(R.string.photo_take), false) { menu = false; onTake() }
            MenuChoice(stringResource(R.string.photo_choose), false) { menu = false; onChoose() }
            if (receipt != null) MenuChoice(stringResource(R.string.receipt_remove), false) { menu = false; onRemove() }
        }
    }
}

/** "€5,000.00 – is that right?" before saving an amount far above what you usually enter. */
@Composable
internal fun rememberAmountCheck(cents: Long?, currency: String, history: List<Long>): Pair<((() -> Unit) -> Unit), @Composable () -> Unit> {
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val check: (() -> Unit) -> Unit = { go -> if (cents != null && app.owed.data.isUnusual(cents, history)) pending = go else go() }
    val dialog: @Composable () -> Unit = {
        pending?.let { go ->
            IosAlert(
                title = stringResource(R.string.big_amount_title, money(cents ?: 0, currency)),
                message = stringResource(R.string.big_amount_body),
                confirmText = stringResource(R.string.big_amount_yes),
                onConfirm = { pending = null; go() },
                onDismiss = { pending = null },
            )
        }
    }
    return check to dialog
}
