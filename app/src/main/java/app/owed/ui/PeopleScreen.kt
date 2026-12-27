package app.owed.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import app.owed.data.GroupOwe
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.owed.R
import app.owed.data.DebtStatus
import app.owed.data.PersonFilter
import app.owed.data.PersonSort
import app.owed.data.PersonUi
import app.owed.data.query
import app.owed.data.sumMaps
import app.owed.ui.theme.Owed
import app.owed.ui.theme.directionTint
import app.owed.ui.theme.tint

/** "Who Owes Me" (theyOweMe = true) and "I Owe" (false) share this screen. */
@Composable
fun PeopleScreen(
    theyOweMe: Boolean,
    people: List<PersonUi>?,
    contentPadding: PaddingValues,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onSettleAll: (PersonUi) -> Unit,
    onDeleteSide: (PersonUi) -> Unit,
    groupOwes: List<GroupOwe> = emptyList(),
    onOpenGroup: (Long) -> Unit = {},
    onMoveOwe: (GroupOwe) -> Unit = {},
) {
    val listState = rememberLazyListState()
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(PersonFilter.ACTIVE) }
    var sort by rememberSaveable { mutableStateOf(PersonSort.OUTSTANDING) }
    val all = people.orEmpty()
    val shown = remember(all, search, filter, sort) { all.query(search, filter, sort) }
    val title = stringResource(if (theyOweMe) R.string.tab_owed_to_me else R.string.tab_i_owe)

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        state = listState,
        contentPadding = contentPadding,
    ) {
        item {
            LargeTitle(title) {
                CircleIconButton(PlusIcon, stringResource(R.string.add), onAdd)
            }
        }
        item { TotalCard(theyOweMe, all, groupOwes) }
        if (all.isNotEmpty()) item { Spacer(Modifier.height(12.dp)); TipBubble("people", stringResource(R.string.tip_people)) }

        if (all.isNotEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                SearchField(search, { search = it })
                Spacer(Modifier.height(12.dp))
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.filter_all),
                        stringResource(R.string.filter_active),
                        stringResource(R.string.filter_partial),
                        stringResource(R.string.filter_paid),
                    ),
                    selected = filter.ordinal,
                    onSelect = { filter = PersonFilter.entries[it] },
                    compact = true,
                )
                SortRow(sort) { sort = it }
            }
        }

        when {
            people == null -> Unit
            all.isEmpty() && groupOwes.isEmpty() -> item {
                EmptyState(
                    stringResource(if (theyOweMe) R.string.empty_owed_title else R.string.empty_i_owe_title),
                    stringResource(R.string.empty_body),
                )
            }
            all.isEmpty() -> Unit
            shown.isEmpty() -> item { EmptyState(stringResource(R.string.empty_filter), null) }
            else -> item {
                GroupedCard {
                    shown.forEachIndexed { i, p ->
                        key(p.person.id) {
                            // Swipe right = paid in full, swipe left = delete (both can be undone)
                            SwipeRow(
                                startLabel = stringResource(R.string.mark_settled),
                                onStart = if (p.open.isNotEmpty()) ({ onSettleAll(p) }) else null,
                                endLabel = stringResource(R.string.delete),
                                onEnd = { onDeleteSide(p) },
                            ) {
                                PersonRow(p) { onOpen(p.person.id) }
                            }
                        }
                        if (i < shown.lastIndex) RowSeparator(startIndent = 68.dp)
                    }
                }
                SectionFooter(stringResource(R.string.swipe_hint))
            }
        }
        // money from groups: counted in the total above; one tap moves it into this list
        if (groupOwes.isNotEmpty()) {
            item {
                SectionHeader(stringResource(R.string.from_groups))
                GroupedCard {
                    groupOwes.forEachIndexed { i, o ->
                        key("g${o.groupId}:${o.memberId}") {
                            var taps by remember { mutableIntStateOf(0) }
                            Row(
                                Modifier.fillMaxWidth().clickable { taps++; onOpenGroup(o.groupId) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(o.name, directionTint(theyOweMe), size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(o.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(GroupIcon, null, tint = Owed.colors.secondary, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(o.groupName, style = MaterialTheme.typography.labelMedium, color = Owed.colors.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text(money(o.cents, o.currency), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = directionTint(theyOweMe))
                                Spacer(Modifier.width(4.dp))
                                CompositionLocalProvider(LocalRelay provides taps) { Chevron(Owed.colors.tertiary) }
                            }
                            Box(Modifier.padding(start = 68.dp, end = 16.dp, bottom = 12.dp)) {
                                TintButton(stringResource(if (theyOweMe) R.string.group_move_owed else R.string.group_move_i_owe), directionTint(theyOweMe),
                                    Modifier.fillMaxWidth(), confirm = true) { onMoveOwe(o) }
                            }
                        }
                        if (i < groupOwes.lastIndex) RowSeparator(startIndent = 68.dp)
                    }
                }
                SectionFooter(stringResource(R.string.from_groups_footer))
            }
        }
    }
    CollapsingTitleBar(title, listState) {
        CircleIconButton(PlusIcon, stringResource(R.string.add), onAdd)
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TotalCard(theyOweMe: Boolean, all: List<PersonUi>, owes: List<GroupOwe> = emptyList()) {
    val c = Owed.colors
    // people and group amounts together: what you are owed (or owe) everywhere
    val total = remember(all, owes) { sumMaps(all.map { it.remaining } + owes.map { mapOf(it.currency to it.cents) }) }
    val open = remember(all) { all.flatMap { it.open } }
    val tint = directionTint(theyOweMe)
    GroupedCard(sheen = true) {
        Column(Modifier.padding(20.dp)) {
            Text(
                stringResource(if (theyOweMe) R.string.outstanding_to_me else R.string.outstanding_i_owe),
                style = MaterialTheme.typography.bodyMedium,
                color = c.secondary,
            )
            Text(
                moneyAll(total),
                fontSize = if (total.size > 1) 26.sp else 34.sp,
                fontWeight = FontWeight.Bold,
                color = if (total.isEmpty()) c.secondary else tint,
            )
            if (open.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Stat(open.count { it.status == DebtStatus.OVERDUE }, c.red, R.plurals.stat_overdue)
                    Stat(open.count { it.status == DebtStatus.DUE_SOON }, c.orange, R.plurals.stat_due_soon)
                    Stat(open.count { it.isPartial }, c.blue, R.plurals.stat_partial)
                }
            }
        }
    }
}

@Composable
private fun Stat(n: Int, color: Color, res: Int) {
    val c = Owed.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(if (n > 0) color else c.tertiary)
        Spacer(Modifier.width(6.dp))
        Text(
            pluralStringResource(res, n, n),
            style = MaterialTheme.typography.labelLarge,
            color = if (n > 0) c.label else c.secondary,
        )
    }
}

@Composable
private fun SortRow(sort: PersonSort, onSort: (PersonSort) -> Unit) {
    val c = Owed.colors
    var open by remember { mutableStateOf(false) }
    val labels = mapOf(
        PersonSort.OUTSTANDING to stringResource(R.string.sort_outstanding),
        PersonSort.AMOUNT to stringResource(R.string.sort_amount),
        PersonSort.DATE to stringResource(R.string.sort_date),
    )
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Box {
            Row(
                Modifier
                    .clip(CircleShape)
                    .clickable { open = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.sort_by, labels.getValue(sort)),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.blue,
                )
                Spacer(Modifier.width(4.dp))
                Icon(UpDownIcon, null, tint = c.blue, modifier = Modifier.size(13.dp))
            }
            IosMenu(expanded = open, onDismiss = { open = false }) {
                PersonSort.entries.forEach { s ->
                    MenuChoice(labels.getValue(s), selected = s == sort) { onSort(s); open = false }
                }
            }
        }
    }
}

@Composable
private fun PersonRow(p: PersonUi, onClick: () -> Unit) {
    val c = Owed.colors
    val settled = p.status == DebtStatus.SETTLED
    val dirTint = directionTint(p.theyOweMe)
    val urgent = p.status == DebtStatus.OVERDUE || p.status == DebtStatus.DUE_SOON
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(p.person.name, if (settled) c.gray else dirTint, overdue = p.status == DebtStatus.OVERDUE, photoId = p.person.id, modifier = Modifier.sharedAvatar(p.person.id))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                p.person.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                personSubtitle(p),
                style = MaterialTheme.typography.bodyMedium,
                color = if (urgent) p.status.tint() else c.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (settled) moneyAll(p.original) else moneyAll(p.remaining),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (settled) c.secondary else dirTint,
            maxLines = 1,
        )
        Chevron(c.tertiary)
    }
}

@Composable
private fun personSubtitle(p: PersonUi): String = when (p.status) {
    DebtStatus.SETTLED -> p.reliability?.let { reliabilityLabel(it) } ?: stringResource(R.string.status_settled)
    DebtStatus.OVERDUE, DebtStatus.DUE_SOON -> {
        val worst = p.open.filter { it.status == p.status }.minByOrNull { it.daysToDue ?: 0L }!!
        statusLabel(worst)
    }
    DebtStatus.OPEN -> p.nearestDue?.let { statusLabel(it) }
        ?: if (p.hasPartial) stringResource(R.string.status_partial)
        else pluralStringResource(R.plurals.open_items, p.open.size, p.open.size)
}

@Composable
fun EmptyState(title: String, body: String?) {
    val c = Owed.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(c.green.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.CheckCircle, null, tint = c.green, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = c.secondary, textAlign = TextAlign.Center)
        }
    }
}
