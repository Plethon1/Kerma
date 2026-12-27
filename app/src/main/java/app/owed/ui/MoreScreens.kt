package app.owed.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.owed.R
import app.owed.data.GroupExpense
import app.owed.data.Txn
import app.owed.data.matches
import app.owed.data.millisToEpochDay
import app.owed.data.parseTags
import app.owed.ui.theme.Owed
import app.owed.ui.theme.directionTint

// ---------------------------------------------------------------- search everything

/** One search box across people, debts, income and expenses, groups and tags. */
@Composable
fun SearchScreen(
    state: AppState,
    onBack: () -> Unit,
    onOpenPerson: (personId: Long, theyOweMe: Boolean) -> Unit,
    onOpenTxn: (Txn) -> Unit,
    onOpenGroup: (Long) -> Unit,
) {
    val c = Owed.colors
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }

    val names = remember(state.people) { state.people.associate { it.id to it.name } }
    val people = remember(q, state) { if (q.isBlank()) emptyList() else (state.owedToMe + state.iOwe).filter { matches(it.person.name, q) }.distinctBy { it.person.id to it.theyOweMe } }
    val debts = remember(q, state) {
        if (q.isBlank()) emptyList() else state.debts.filter { d -> matches(d.title, q) || matches(d.note, q) || parseTags(d.tags).any { matches(it, q) } }
    }
    val txns = remember(q, state) {
        if (q.isBlank()) emptyList() else state.txns.filter { t -> matches(t.note, q) || matches(categoryName(ctx, t.category), q) || parseTags(t.tags).any { matches(it, q) } }
            .sortedByDescending { it.date }.take(40)
    }
    val groups = remember(q, state) {
        if (q.isBlank()) emptyList() else state.groups.filter { g -> matches(g.group.name, q) || g.expenses.any { matches(it.title, q) } }
    }
    val nothing = q.isNotBlank() && people.isEmpty() && debts.isEmpty() && txns.isEmpty() && groups.isEmpty()

    Column(Modifier.fillMaxSize()) {
        NavBar(title = stringResource(R.string.search_all), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = WindowInsets.navigationBars.add(WindowInsets(bottom = 24.dp)).asPaddingValues(),
        ) {
            item {
                SearchField(q, { q = it })
                // your tags, one tap to search by them
                if (state.tags.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.tags.take(20).forEach { t -> Chip("#$t", q.equals(t, ignoreCase = true), c.blue) { q = t } }
                    }
                }
            }
            if (q.isBlank()) item {
                Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, color = c.secondary, modifier = Modifier.padding(top = 20.dp))
            }
            if (nothing) item { EmptyState(stringResource(R.string.empty_filter), null) }
            if (people.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.search_people)) }
                item {
                    GroupedCard {
                        people.forEachIndexed { i, p ->
                            ResultRow(p.person.name, stringResource(if (p.theyOweMe) R.string.tab_owed_to_me else R.string.tab_i_owe),
                                moneyAll(p.remaining), directionTint(p.theyOweMe), p.person.id) { onOpenPerson(p.person.id, p.theyOweMe) }
                            if (i < people.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
            if (debts.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.search_debts)) }
                item {
                    GroupedCard {
                        debts.forEachIndexed { i, d ->
                            ResultRow(d.title.ifBlank { stringResource(R.string.untitled) },
                                names[d.personId].orEmpty() + " · " + dateText(millisToEpochDay(d.createdAt)) + tagsText(d.tags),
                                money(d.amountCents, d.currency), directionTint(d.theyOweMe), d.personId) { onOpenPerson(d.personId, d.theyOweMe) }
                            if (i < debts.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
            if (txns.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.tab_transactions)) }
                item {
                    GroupedCard {
                        txns.forEachIndexed { i, t ->
                            ResultRow(t.note.ifBlank { categoryName(ctx, t.category) }, categoryName(ctx, t.category) + " · " + dateText(t.date) + tagsText(t.tags),
                                (if (t.isIncome) "+" else "−") + money(t.amountCents, t.currency), if (t.isIncome) c.income else c.expense, null) { onOpenTxn(t) }
                            if (i < txns.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
            if (groups.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.tab_groups)) }
                item {
                    GroupedCard {
                        groups.forEachIndexed { i, g ->
                            val hit: GroupExpense? = g.expenses.firstOrNull { matches(it.title, q) }
                            ResultRow(g.group.name, hit?.title ?: stringResource(R.string.group_spent, money(g.total, g.group.currency)),
                                money(g.total, g.group.currency), c.blue, null) { onOpenGroup(g.group.id) }
                            if (i < groups.lastIndex) RowSeparator(startIndent = 64.dp)
                        }
                    }
                }
            }
        }
    }
}

private fun tagsText(tags: String) = parseTags(tags).takeIf { it.isNotEmpty() }?.joinToString(" ", prefix = " · ") { "#$it" } ?: ""

@Composable
private fun ResultRow(title: String, sub: String, amount: String, tint: androidx.compose.ui.graphics.Color, photoId: Long?, onClick: () -> Unit) {
    val c = Owed.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(title, tint, size = 36.dp, photoId = photoId)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.labelMedium, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(amount, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

// ---------------------------------------------------------------- help, offline

/** "How do I…?": short answers in plain words, no internet needed. */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    val items = listOf(
        R.string.help_q1 to R.string.help_a1, R.string.help_q2 to R.string.help_a2, R.string.help_q3 to R.string.help_a3,
        R.string.help_q4 to R.string.help_a4, R.string.help_q5 to R.string.help_a5, R.string.help_q6 to R.string.help_a6,
        R.string.help_q7 to R.string.help_a7, R.string.help_q8 to R.string.help_a8,
    )
    Column(Modifier.fillMaxSize()) {
        NavBar(title = stringResource(R.string.help_title), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = WindowInsets.navigationBars.add(WindowInsets(bottom = 24.dp)).asPaddingValues(),
        ) {
            item { Spacer(Modifier.height(8.dp)) }
            item {
                GroupedCard {
                    items.forEachIndexed { i, (q, a) ->
                        HelpItem(stringResource(q), stringResource(a))
                        if (i < items.lastIndex) RowSeparator()
                    }
                }
                SectionFooter(stringResource(R.string.help_footer))
            }
        }
    }
}

@Composable
private fun HelpItem(q: String, a: String) {
    val c = Owed.colors
    var open by rememberSaveable(q) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "help")
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(q, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.tertiary, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn })
        }
        AnimatedVisibility(open) {
            Text(a, style = MaterialTheme.typography.bodyMedium, color = c.secondary, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
