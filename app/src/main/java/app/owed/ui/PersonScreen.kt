package app.owed.ui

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
) {
    val c = Owed.colors
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val settled = p.debts.filter { it.status == DebtStatus.SETTLED }
    val ctx = LocalContext.current
    val reminder = if (p.theyOweMe && p.remaining.isNotEmpty()) reminderText(p) else null

    Column(Modifier.fillMaxSize()) {
        NavBar(title = "", onBack = onBack) {
            // share · rename · delete in one capsule, add on its own (iOS toolbar grouping)
            ButtonGroup {
                if (reminder != null) {
                    GroupButton(ShareIcon, stringResource(R.string.send_reminder)) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, reminder)
                        }
                        app.owed.security.AppLock.expectReturn()
                        ctx.startActivity(Intent.createChooser(send, null))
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
private fun reminderText(p: PersonUi): String {
    val first = p.person.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
    val lines = p.open.map { d ->
        val what = d.debt.title.ifBlank { stringResource(R.string.untitled) }
        val due = d.debt.dueDate?.let { " (" + stringResource(R.string.due_on, dateText(it)) + ")" } ?: ""
        "• $what: ${money(d.remaining, d.debt.currency)}$due"
    }
    return stringResource(R.string.reminder_text, first, moneyAll(p.remaining)) +
        "\n" + lines.joinToString("\n") +
        "\n\n" + stringResource(R.string.reminder_thanks)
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
        Avatar(p.person.name, if (settled) c.gray else tint, size = 84.dp, overdue = p.status == DebtStatus.OVERDUE, ring = c.bg)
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
                    TintButton(stringResource(R.string.mark_settled), c.green, Modifier.weight(1f)) { onSettle(d) }
                }
            }
        }
    }
}
