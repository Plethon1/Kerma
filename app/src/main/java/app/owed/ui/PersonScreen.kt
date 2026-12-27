package app.owed.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.pluralStringResource
import app.owed.data.PersonStats
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.owed.R
import app.owed.data.Amounts
import app.owed.data.Debt
import app.owed.data.DebtStatus
import app.owed.data.DebtUi
import app.owed.data.Payment
import app.owed.data.PersonUi
import app.owed.data.millisToEpochDay
import app.owed.ui.theme.Owed
import app.owed.ui.theme.directionTint
import app.owed.ui.theme.tint

@Composable
fun PersonScreen(
    p: PersonUi,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onPayment: (DebtUi) -> Unit,
    onSettle: (DebtUi) -> Unit,
    onEditDebt: (DebtUi) -> Unit,
    onDeleteDebt: (Debt) -> Unit,
    onEditPayment: (DebtUi, Payment) -> Unit,
    onDeletePayment: (Payment) -> Unit,
    onDeletePerson: () -> Unit,
    onRename: (String) -> Unit,
    stats: PersonStats? = null,
    onOffset: (String) -> Unit = {},
) {
    val c = Owed.colors
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var shareMenu by remember { mutableStateOf(false) }
    var sent by remember { mutableIntStateOf(0) }
    val settled = p.debts.filter { it.status == DebtStatus.SETTLED }
    val ctx = LocalContext.current
    // ready-made messages in three tones; you pick, your messaging app sends
    val reminders = if (p.theyOweMe && p.remaining.isNotEmpty()) listOf(
        R.string.tone_friendly to reminderText(p, R.string.reminder_text, R.string.reminder_thanks),
        R.string.tone_polite to reminderText(p, R.string.reminder_polite, R.string.reminder_polite_end),
        R.string.tone_firm to reminderText(p, R.string.reminder_firm, R.string.reminder_firm_end),
    ) else emptyList()

    Column(Modifier.fillMaxSize()) {
        NavBar(title = "", onBack = onBack) {
            // share · rename · delete in one capsule, add on its own (iOS toolbar grouping)
            ButtonGroup {
                if (p.open.isNotEmpty()) {
                    // share: a friendly text reminder, or a clean statement picture
                    Box {
                        GroupButton(ShareIcon, stringResource(R.string.share), iconModifier = Modifier.sendAway(sent)) { shareMenu = true }
                        IosMenu(expanded = shareMenu, onDismiss = { shareMenu = false }) {
                            reminders.forEach { (tone, text) ->
                                MenuChoice(stringResource(tone), false) {
                                    shareMenu = false; sent++
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    app.owed.security.AppLock.expectReturn()
                                    runCatching { ctx.startActivity(Intent.createChooser(send, null)) }.onFailure { app.owed.security.AppLock.cancelReturn() }
                                }
                            }
                            MenuChoice(stringResource(R.string.share_statement), false) {
                                shareMenu = false; sent++
                                Statement.share(ctx, p)
                            }
                            MenuChoice(stringResource(R.string.statement_pdf), false) {
                                shareMenu = false; sent++
                                Statement.sharePdf(ctx, p)
                            }
                        }
                    }
                }
                GroupButton(PencilIcon, stringResource(R.string.rename)) { renaming = true }
                GroupButton(TrashIcon, stringResource(R.string.delete), tint = c.red) { confirmDelete = true }
            }
            CircleIconButton(PlusIcon, stringResource(R.string.add), onAdd)
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = WindowInsets.navigationBars.add(WindowInsets(bottom = 24.dp)).asPaddingValues(),
        ) {
            item { Header(p) }
            item { TipBubble("person", stringResource(R.string.tip_person)) }
            if (stats != null && (stats.loans > 1 || stats.canOffset)) {
                item { WithPerson(p, stats, onOffset) }
            }
            if (p.open.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.filter_active)) }
                items(p.open, key = { it.debt.id }) { d ->
                    DebtCard(d, onPayment, onSettle, onEditDebt, onDeleteDebt, onEditPayment, onDeletePayment)
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (settled.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.history)) }
                items(settled, key = { it.debt.id }) { d ->
                    DebtCard(d, onPayment, onSettle, onEditDebt, onDeleteDebt, onEditPayment, onDeletePayment)
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }

    if (confirmDelete) {
        IosAlert(
            title = stringResource(R.string.delete_person_title, p.person.name),
            message = stringResource(R.string.delete_person_body),
            confirmText = stringResource(R.string.delete),
            destructive = true,
            onConfirm = { confirmDelete = false; onDeletePerson() },
            onDismiss = { confirmDelete = false },
        )
    }

    if (renaming) {
        var name by rememberSaveable { mutableStateOf(p.person.name) }
        IosAlert(
            title = stringResource(R.string.rename),
            message = null,
            confirmText = stringResource(R.string.save),
            confirmEnabled = name.isNotBlank(),
            onConfirm = { renaming = false; onRename(name) },
            onDismiss = { renaming = false },
        ) {
            AlertField(
                value = name,
                onChange = { name = it },
                placeholder = stringResource(R.string.person_name),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
        }
    }
}

/** Friendly reminder text for the share sheet, in the app's language. */
@Composable
private fun reminderText(p: PersonUi, opening: Int, closing: Int): String {
    val first = p.person.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
    val lines = p.open.map { d ->
        val what = d.debt.title.ifBlank { stringResource(R.string.untitled) }
        val due = d.debt.dueDate?.let { " (" + stringResource(R.string.due_on, dateText(it)) + ")" } ?: ""
        "• $what: ${money(d.remaining, d.debt.currency)}$due"
    }
    return stringResource(opening, first, moneyAll(p.remaining)) +
        "\n" + lines.joinToString("\n") +
        "\n\n" + stringResource(closing)
}

@Composable
private fun Header(p: PersonUi) {
    val c = Owed.colors
    val tint = directionTint(p.theyOweMe)
    val settled = p.status == DebtStatus.SETTLED
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PersonPhoto(p.person.id, p.person.name, if (settled) c.gray else tint, size = 84.dp, overdue = p.status == DebtStatus.OVERDUE, ring = c.bg)
        Spacer(Modifier.height(12.dp))
        Text(p.person.name, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        val balance = when {
            p.remaining.isEmpty() -> stringResource(R.string.balance_even)
            p.theyOweMe -> stringResource(R.string.balance_they_owe, moneyAll(p.remaining))
            else -> stringResource(R.string.you_owe, moneyAll(p.remaining))
        }
        Text(
            balance,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (settled) c.green else tint,
            textAlign = TextAlign.Center,
        )
        p.reliability?.let {
            Spacer(Modifier.height(10.dp))
            Pill(reliabilityLabel(it), it.tint())
        }
        Spacer(Modifier.height(16.dp))
        GroupedCard {
            Row(Modifier.padding(vertical = 14.dp)) {
                Figure(stringResource(R.string.original_total), p.original, c.label, Modifier.weight(1f))
                Figure(stringResource(R.string.repaid_total), p.repaid, c.green, Modifier.weight(1f))
                Figure(stringResource(R.string.remaining_total), p.remaining, if (settled) c.secondary else tint, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: Amounts, color: Color, modifier: Modifier) {
    Column(modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Owed.colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(
            moneyAll(value),
            fontSize = if (value.size > 1) 13.sp else 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DebtCard(
    d: DebtUi,
    onPayment: (DebtUi) -> Unit,
    onSettle: (DebtUi) -> Unit,
    onEdit: (DebtUi) -> Unit,
    onDelete: (Debt) -> Unit,
    onEditPayment: (DebtUi, Payment) -> Unit,
    onDeletePayment: (Payment) -> Unit,
) {
    val c = Owed.colors
    val dirTint = directionTint(d.debt.theyOweMe)
    val settled = d.status == DebtStatus.SETTLED
    val cur = d.debt.currency
    var expanded by rememberSaveable(d.debt.id) { mutableStateOf(false) }

    GroupedCard(onClick = { expanded = !expanded }) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (d.status == DebtStatus.OVERDUE) {
                    OverdueDot(size = 10.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    d.debt.title.ifBlank { stringResource(R.string.untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Pill(statusLabel(d), d.status.tint())
            }
            Spacer(Modifier.height(8.dp))
            Text(
                money(if (settled) d.debt.amountCents else d.remaining, cur),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = if (settled) c.secondary else dirTint,
            )
            Spacer(Modifier.height(10.dp))
            ProgressBar(d.progress, if (settled) c.green else dirTint)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.paid_of, money(d.paid, cur), money(d.debt.amountCents, cur)),
                style = MaterialTheme.typography.labelMedium,
                color = c.secondary,
            )
            Text(
                listOfNotNull(
                    dateText(millisToEpochDay(d.debt.createdAt)),
                    d.debt.dueDate?.let { stringResource(R.string.due_on, dateText(it)) },
                    if (d.debt.cashMoved) stringResource(if (d.debt.theyOweMe) R.string.tag_lent else R.string.tag_borrowed) else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = c.secondary,
            )
            // repeating and "remind until paid" show as small tags
            val ownLead = d.debt.dueDate != null && d.debt.remindLead != app.owed.data.RemindLead.SETTINGS
            if (!settled && (d.debt.repeat != 0 || d.debt.remindEvery > 0 || ownLead)) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (d.debt.repeat != 0) Pill(repeatLabel(d.debt.repeat), c.blue)
                    if (ownLead) Pill("🔔 " + stringResource(leadLabel(d.debt.remindLead)), if (d.debt.remindLead == app.owed.data.RemindLead.OFF) c.gray else c.blue)
                    if (d.debt.remindEvery > 0) Pill(stringResource(remindLabel(d.debt.remindEvery)), c.orange)
                }
            }
            if (d.debt.note.isNotBlank()) {
                Text(d.debt.note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }

            AnimatedVisibility(expanded) {
                Column {
                    if (d.payments.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.payments).uppercase(currentLocale()),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.secondary,
                        )
                        d.payments.forEach { pay ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onEditPayment(d, pay) }
                                    .padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(dateText(millisToEpochDay(pay.paidAt)), style = MaterialTheme.typography.bodyMedium)
                                    if (pay.note.isNotBlank()) {
                                        Text(pay.note, style = MaterialTheme.typography.labelMedium, color = c.secondary)
                                    }
                                }
                                Text(
                                    (if (d.debt.theyOweMe) "+" else "−") + money(pay.amountCents, cur),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = c.green,
                                )
                                IconButton(onClick = { onDeletePayment(pay) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Close, stringResource(R.string.delete), tint = c.tertiary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = { onEdit(d) }) { Text(stringResource(R.string.edit)) }
                        TextButton(onClick = { onDelete(d.debt) }) {
                            Text(stringResource(R.string.delete), color = c.red)
                        }
                    }
                }
            }

            if (!settled) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintButton(stringResource(R.string.add_payment), c.blue, Modifier.weight(1f)) { onPayment(d) }
                    TintButton(stringResource(R.string.mark_settled), c.green, Modifier.weight(1f), confirm = true) { onSettle(d) }
                }
            }
        }
    }
}

private fun leadLabel(lead: Int): Int = when (lead) {
    app.owed.data.RemindLead.OFF -> R.string.reminders_muted
    0 -> R.string.lead_0
    1 -> R.string.lead_1
    3 -> R.string.lead_3
    else -> R.string.lead_7
}

private fun remindLabel(every: Int): Int = when (every) {
    1 -> R.string.remind_daily
    7 -> R.string.remind_weekly
    else -> R.string.remind_monthly
}

/** "With Remali": both directions, all time, with habits and a small chart. */
@Composable
private fun WithPerson(p: PersonUi, s: PersonStats, onOffset: (String) -> Unit) {
    val c = Owed.colors
    SectionHeader(stringResource(R.string.with_person, p.person.name))
    GroupedCard(sheen = true) {
        Column(Modifier.padding(16.dp)) {
            val net = s.net
            val overall = when {
                net.isEmpty() -> stringResource(R.string.balance_even)
                net.values.all { it > 0 } -> stringResource(R.string.balance_they_owe, moneyAll(net))
                net.values.all { it < 0 } -> stringResource(R.string.you_owe, moneyAll(net.mapValues { -it.value }))
                else -> moneyAll(net)
            }
            Text(stringResource(R.string.overall), style = MaterialTheme.typography.labelMedium, color = c.secondary)
            RollingText(
                overall,
                style = MaterialTheme.typography.titleLarge,
                color = when {
                    net.isEmpty() -> c.green
                    net.values.all { it > 0 } -> c.receivable
                    net.values.all { it < 0 } -> c.payable
                    else -> c.label
                },
                fontWeight = FontWeight.Bold,
            )
            if (s.chart.size >= 2) {
                Spacer(Modifier.height(12.dp))
                StepChart(s.chart.map { it.second }, Modifier.fillMaxWidth().height(56.dp))
            }
            Spacer(Modifier.height(14.dp))
            StatLine(stringResource(R.string.stat_lent), moneyAll(s.lent), c.receivable)
            StatLine(stringResource(R.string.stat_borrowed), moneyAll(s.borrowed), c.payable)
            StatLine(stringResource(R.string.stat_repaid_to_you), moneyAll(s.repaidToMe), c.label)
            StatLine(stringResource(R.string.stat_you_repaid), moneyAll(s.repaidByMe), c.label)
            s.avgDaysToRepay?.let { StatLine(stringResource(R.string.stat_avg_days), pluralStringResource(R.plurals.days_count, it, it), c.label) }
            if (s.withDeadline > 0) StatLine(stringResource(R.string.stat_on_time), stringResource(R.string.stat_x_of_y, s.onTime, s.withDeadline), if (s.onTime == s.withDeadline) c.green else c.orange)
            s.longestDelay?.let { StatLine(stringResource(R.string.stat_longest_delay), pluralStringResource(R.plurals.days_count, it, it), c.red) }
            s.lastActivity?.let { StatLine(stringResource(R.string.stat_last_activity), dateText(millisToEpochDay(it)), c.label) }
            // You owe each other in the same currency: cancel the smaller side on both sides
            val cur = s.owedToMe.keys.firstOrNull { (s.iOwe[it] ?: 0) > 0 }
            if (cur != null) {
                Spacer(Modifier.height(14.dp))
                TintButton(stringResource(R.string.offset_button), c.blue, Modifier.fillMaxWidth(), confirm = true) { onOffset(cur) }
                Text(
                    stringResource(R.string.offset_hint, money(minOf(s.owedToMe[cur] ?: 0, s.iOwe[cur] ?: 0), cur)),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.secondary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Owed.colors.secondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color, textAlign = TextAlign.End)
    }
}

/** What they owed you over time, as honest steps (balances change on the day something happens). */
@Composable
private fun StepChart(values: List<Long>, modifier: Modifier) {
    val c = Owed.colors
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(values) { reveal.snapTo(0f); reveal.animateTo(1f, androidx.compose.animation.core.tween(700)) }
    androidx.compose.foundation.Canvas(modifier) {
        val lo = minOf(0L, values.min()).toFloat()
        val hi = maxOf(0L, values.max()).toFloat().let { if (it == lo) lo + 1 else it }
        fun y(v: Long) = size.height - (v - lo) / (hi - lo) * size.height
        val step = size.width / (values.size - 1).coerceAtLeast(1)
        val path = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { i, v ->
            val x = i * step
            if (i == 0) path.moveTo(x, y(v)) else { path.lineTo(x, y(values[i - 1])); path.lineTo(x, y(v)) }
        }
        path.lineTo(size.width, y(values.last()))
        val zero = y(0)
        drawLine(c.separator, androidx.compose.ui.geometry.Offset(0f, zero), androidx.compose.ui.geometry.Offset(size.width, zero), strokeWidth = 1f)
        val tint = if (values.last() >= 0) c.receivable else c.payable
        clipRect(right = size.width * reveal.value) {
            drawPath(path, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}
