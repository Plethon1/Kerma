package app.owed.ui


import app.owed.data.groupOwes
import app.owed.data.GroupOwe
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.content.FileProvider
import android.net.Uri
import android.graphics.BitmapFactory
import java.io.File
import app.owed.Receipts
import app.owed.data.GroupPayer
import androidx.compose.foundation.layout.widthIn
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.owed.Contacts
import app.owed.R
import app.owed.Sounds
import app.owed.data.Amounts
import app.owed.data.Categories
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.Debt
import app.owed.data.DebtStatus
import app.owed.data.DebtUi
import app.owed.data.FeedItem
import app.owed.data.FeedType
import app.owed.data.Group
import app.owed.data.GroupExpense
import app.owed.data.GroupMember
import app.owed.data.GroupSettlement
import app.owed.data.GroupShare
import app.owed.data.GroupUi
import app.owed.data.Money
import app.owed.data.Payment
import app.owed.data.Person
import app.owed.data.PersonFilter
import app.owed.data.PersonSort
import app.owed.data.PersonStats
import app.owed.data.PersonUi
import app.owed.data.Reliability
import app.owed.data.Repeat
import app.owed.data.Split
import app.owed.data.Transfer
import app.owed.data.Txn
import app.owed.data.allocate
import app.owed.data.payersOf
import app.owed.data.epochDayToMillis
import app.owed.data.keypadInput
import app.owed.data.millisToEpochDay
import app.owed.data.query
import app.owed.data.shareOf
import app.owed.data.sumMaps
import app.owed.ui.theme.LocalOwed
import app.owed.ui.theme.Owed
import app.owed.ui.theme.OwedColors
import app.owed.ui.theme.directionTint
import app.owed.ui.theme.tint
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------- Groups: split bills with friends

/** A member's name as shown: "You" for yourself, in the current language. */
@Composable
fun GroupUi.who(id: Long): String {
    val m = members.firstOrNull { it.id == id } ?: return ""
    return if (m.isMe) stringResource(R.string.group_you) else m.name
}

/** Plain-language summary of a group, for the share sheet (works in any messaging app). */
@Composable
private fun groupSummary(g: GroupUi): String {
    val lines = mutableListOf(
        "${g.group.name} · Kerma",
        stringResource(R.string.group_share_total, money(g.total, g.group.currency)),
        "",
    )
    if (g.transfers.isEmpty()) lines += stringResource(R.string.group_all_settled)
    g.transfers.forEach { t -> lines += "${g.who(t.from)} → ${g.who(t.to)}: ${money(t.cents, g.group.currency)}" }
    return lines.joinToString("\n")
}

@Composable
fun GroupsScreen(
    groups: List<GroupUi>?,
    contentPadding: PaddingValues,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    val c = Owed.colors
    val everything = groups.orEmpty().sortedWith(compareBy<GroupUi> { it.settled }.thenByDescending { it.lastActivity })
    val all = everything.filter { !it.group.archived }
    val archived = everything.filter { it.group.archived }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = contentPadding,
    ) {
        item {
            LargeTitle(stringResource(R.string.tab_groups)) {
                CircleIconButton(PlusIcon, stringResource(R.string.new_group), onAdd)
            }
        }
        if (all.isNotEmpty()) item { GroupsTotal(all) }
        if (everything.isNotEmpty()) item { Spacer(Modifier.height(12.dp)); TipBubble("groups", stringResource(R.string.tip_groups)) }
        when {
            groups == null -> Unit
            everything.isEmpty() -> item { GroupsEmpty(onAdd) }
            else -> {
                if (all.isNotEmpty()) item {
                    Spacer(Modifier.height(16.dp))
                    GroupedCard {
                        all.forEachIndexed { i, g ->
                            key(g.group.id) { GroupRow(g) { onOpen(g.group.id) } }
                            if (i < all.lastIndex) RowSeparator(startIndent = 68.dp)
                        }
                    }
                }
                // settled groups you tucked away, folded until you want them
                if (archived.isNotEmpty()) item {
                    Spacer(Modifier.height(12.dp))
                    GroupedCard {
                        ListRow(stringResource(R.string.group_archived_count, archived.size), onClick = { showArchived = !showArchived }) {
                            val turn by androidx.compose.animation.core.animateFloatAsState(if (showArchived) 90f else 0f, label = "fold")
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.tertiary, modifier = Modifier.graphicsLayer { rotationZ = turn })
                        }
                        androidx.compose.animation.AnimatedVisibility(showArchived) {
                            Column {
                                archived.forEach { g ->
                                    key(g.group.id) {
                                        RowSeparator(startIndent = 68.dp)
                                        GroupRow(g) { onOpen(g.group.id) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupsTotal(all: List<GroupUi>) {
    val c = Owed.colors
    val get = all.filter { it.myBalance > 0 }.groupBy { it.group.currency }.mapValues { e -> e.value.sumOf { it.myBalance } }
    val owe = all.filter { it.myBalance < 0 }.groupBy { it.group.currency }.mapValues { e -> e.value.sumOf { -it.myBalance } }
    GroupedCard(sheen = true) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.groups_you_get), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                RollingText(moneyAll(get), style = MaterialTheme.typography.titleLarge, color = if (get.isEmpty()) c.secondary else c.receivable, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.groups_you_owe), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                RollingText(moneyAll(owe), style = MaterialTheme.typography.titleLarge, color = if (owe.isEmpty()) c.secondary else c.payable, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GroupsEmpty(onAdd: () -> Unit) {
    val c = Owed.colors
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(c.green.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) { Icon(GroupIcon, null, tint = c.green, modifier = Modifier.size(38.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.groups_empty_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.groups_empty_body), style = MaterialTheme.typography.bodyMedium, color = c.secondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        TintButton(stringResource(R.string.group_create), c.green, Modifier.fillMaxWidth(0.7f), onClick = onAdd)
    }
}

@Composable
private fun GroupRow(g: GroupUi, onClick: () -> Unit) {
    val c = Owed.colors
    var taps by remember { mutableIntStateOf(0) }
    CompositionLocalProvider(LocalRelay provides taps) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { taps++; onClick() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GroupBadge(g.group.name, if (g.settled) c.gray else c.blue, 40.dp, photoKey = -g.group.id)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(g.group.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    pluralStringResource(R.plurals.members_count, g.members.size, g.members.size) + " · " +
                        stringResource(R.string.group_spent, money(g.total, g.group.currency)),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.secondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            MyPosition(g)
            Spacer(Modifier.width(4.dp))
            Chevron(c.tertiary)
        }
    }
}

@Composable
private fun MyPosition(g: GroupUi, big: Boolean = false) {
    val c = Owed.colors
    val b = g.myBalance
    when {
        b > 0 -> Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(R.string.groups_you_get), style = MaterialTheme.typography.labelSmall, color = c.secondary)
            Text(money(b, g.group.currency), style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge, color = c.receivable, fontWeight = FontWeight.SemiBold)
        }
        b < 0 -> Column(horizontalAlignment = Alignment.End) {
            Text(stringResource(R.string.groups_you_owe), style = MaterialTheme.typography.labelSmall, color = c.secondary)
            Text(money(-b, g.group.currency), style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge, color = c.payable, fontWeight = FontWeight.SemiBold)
        }
        else -> Pill(stringResource(R.string.group_settled), c.green)
    }
}

/** A rounded-square tile with the group's picture, or its initials (people get circles, groups get tiles). */
@Composable
fun GroupBadge(name: String, color: Color, size: Dp, photoKey: Long? = null) {
    val photo = rememberPhoto(photoKey)
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "#" }
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.16f)))),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        } else {
            Text(initials, color = color, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp)
        }
    }
}

/** Which Kerma person each group member is (same name), so their photo shows in the group too. */
@Composable
private fun memberPhotos(g: GroupUi, people: List<Person>): Map<Long, Long?> = remember(g.members, people) {
    g.members.associate { m ->
        m.id to if (m.isMe) null else people.firstOrNull { it.name.trim().equals(m.name.trim(), ignoreCase = true) }?.id
    }
}

// ---------------------------------------------------------------- one group

@Composable
fun GroupScreen(
    g: GroupUi,
    people: List<Person>,
    onBack: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (GroupExpense) -> Unit,
    onDeleteExpense: (GroupExpense) -> Unit,
    onRecord: (Transfer, Long) -> Unit,
    onDeleteSettlement: (GroupSettlement) -> Unit,
    onRename: (String) -> Unit,
    onAddMember: (String) -> Unit,
    onRemoveMember: (Long) -> Unit,
    onDelete: () -> Unit,
    onMove: (List<GroupOwe>) -> Unit = {},
    onArchive: (Boolean) -> Unit = {},
) {
    val c = Owed.colors
    val ctx = LocalContext.current
    val cur = g.group.currency
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var sent by remember { mutableIntStateOf(0) }
    var shareMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf<Transfer?>(null) }
    val owes = remember(g) { groupOwes(listOf(g)) }
    val summary = groupSummary(g)
    val photos = memberPhotos(g, people)
    val receiptRev = Receipts.revision.intValue
    val withReceipt = remember(g.expenses, receiptRev) { g.expenses.filter { Receipts.has(ctx, it.id) }.map { it.id }.toSet() }

    Column(Modifier.fillMaxSize()) {
        NavBar(title = "", onBack = onBack) {
            ButtonGroup {
                // share: the who-pays-whom picture for the group chat, or plain text
                Box {
                    GroupButton(ShareIcon, stringResource(R.string.share), iconModifier = Modifier.sendAway(sent)) { shareMenu = true }
                    IosMenu(expanded = shareMenu, onDismiss = { shareMenu = false }) {
                        MenuChoice(stringResource(R.string.group_share_picture), false) {
                            shareMenu = false; sent++
                            Statement.shareGroup(ctx, g) { id -> g.whoPlain(ctx, id) }
                        }
                        MenuChoice(stringResource(R.string.group_share_text), false) {
                            shareMenu = false; sent++
                            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, summary) }
                            app.owed.security.AppLock.expectReturn()
                            runCatching { ctx.startActivity(Intent.createChooser(send, null)) }.onFailure { app.owed.security.AppLock.cancelReturn() }
                        }
                    }
                }
                Box {
                    GroupButton(PencilIcon, stringResource(R.string.edit)) { moreMenu = true }
                    IosMenu(expanded = moreMenu, onDismiss = { moreMenu = false }) {
                        MenuChoice(stringResource(R.string.rename), false) { moreMenu = false; renaming = true }
                        MenuChoice(stringResource(if (g.group.archived) R.string.group_unarchive else R.string.group_archive), false) {
                            moreMenu = false; onArchive(!g.group.archived)
                        }
                    }
                }
                GroupButton(TrashIcon, stringResource(R.string.delete), tint = c.red) { confirmDelete = true }
            }
            CircleIconButton(PlusIcon, stringResource(R.string.add_expense), onAddExpense)
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = WindowInsets.navigationBars.add(WindowInsets(bottom = 24.dp)).asPaddingValues(),
        ) {
            // header: the group's picture (tap to change it), name and where you stand
            item {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GroupPhoto(g.group.id, g.group.name, if (g.settled) c.gray else c.blue, 80.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(g.group.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(
                        pluralStringResource(R.plurals.members_count, g.members.size, g.members.size) + " · " +
                            stringResource(R.string.group_spent, money(g.total, cur)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.secondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    MyPosition(g, big = true)
                }
            }

            // who pays whom: mark paid (all or part), move it to your lists, or send a reminder
            if (g.transfers.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.group_settle_up)) }
                item {
                    GroupedCard(sheen = true) {
                        g.transfers.forEachIndexed { i, t ->
                            key(t.from, t.to) {
                                val mine = owes.firstOrNull { it.transfer == t }
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Avatar(g.who(t.from), c.payable, size = 32.dp, photoId = photos[t.from])
                                        RelayIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, c.tertiary, Modifier.size(18.dp), trigger = i)
                                        Avatar(g.who(t.to), c.receivable, size = 32.dp, photoId = photos[t.to])
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("${g.who(t.from)} → ${g.who(t.to)}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            RollingText(money(t.cents, cur), style = MaterialTheme.typography.bodyLarge, color = c.label, fontWeight = FontWeight.SemiBold)
                                        }
                                        // a friendly message to the person who pays, with just their amount
                                        var reminded by remember { mutableIntStateOf(0) }
                                        Icon(
                                            ShareIcon, stringResource(R.string.group_remind),
                                            tint = c.blue,
                                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                                reminded++
                                                val text = groupReminder(ctx, g, t)
                                                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                                                app.owed.security.AppLock.expectReturn()
                                                runCatching { ctx.startActivity(Intent.createChooser(send, null)) }.onFailure { app.owed.security.AppLock.cancelReturn() }
                                            }.padding(10.dp).sendAway(reminded),
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TintButton(stringResource(R.string.group_record), c.green, Modifier.weight(1f)) { settling = t }
                                        if (mine != null) {
                                            TintButton(
                                                stringResource(if (mine.theyOweMe) R.string.group_move_owed else R.string.group_move_i_owe),
                                                if (mine.theyOweMe) c.receivable else c.payable, Modifier.weight(1.4f), confirm = true,
                                            ) { onMove(listOf(mine)) }
                                        }
                                    }
                                }
                            }
                            if (i < g.transfers.lastIndex) RowSeparator(startIndent = 16.dp)
                        }
                        if (owes.size > 1) {
                            RowSeparator(startIndent = 16.dp)
                            Box(Modifier.padding(16.dp)) {
                                TintButton(stringResource(R.string.group_move_all), c.blue, Modifier.fillMaxWidth(), confirm = true) { onMove(owes) }
                            }
                        }
                    }
                    SectionFooter(stringResource(R.string.group_settle_footer))
                }
            }

            // people and their balances
            item { SectionHeader(stringResource(R.string.group_balances)) }
            item {
                GroupedCard {
                    val sorted = g.members.sortedWith(compareByDescending<GroupMember> { it.isMe }.thenBy { it.name.lowercase() })
                    sorted.forEach { m ->
                        val b = g.balances[m.id] ?: 0L
                        val removable = !m.isMe && b == 0L && g.expenses.none { it.paidBy == m.id } &&
                            g.payers.none { it.memberId == m.id } &&
                            g.shares.none { it.memberId == m.id && it.value > 0 } &&
                            g.settlements.none { it.fromMember == m.id || it.toMember == m.id }
                        val row: @Composable () -> Unit = {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(g.who(m.id), if (m.isMe) c.blue else c.gray, size = 36.dp, photoId = photos[m.id])
                                Spacer(Modifier.width(12.dp))
                                Text(g.who(m.id), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                when {
                                    b > 0 -> RollingText(stringResource(R.string.group_gets, money(b, cur)), color = c.receivable, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    b < 0 -> RollingText(stringResource(R.string.group_owes, money(-b, cur)), color = c.payable, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    else -> RollingText(stringResource(R.string.group_even), color = c.secondary, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        key(m.id) {
                            if (removable) SwipeRow(null, null, stringResource(R.string.group_remove), { onRemoveMember(m.id) }) { row() } else row()
                        }
                        RowSeparator(startIndent = 64.dp)
                    }
                    ListRow(stringResource(R.string.group_add_person), onClick = { adding = true }, color = c.blue) {
                        Icon(PlusIcon, null, tint = c.blue, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // expenses and payments, newest first, with the total at the end
            item { SectionHeader(stringResource(R.string.group_activity)) }
            val activity: List<Pair<Long, Any>> = (g.expenses.map { (it.date * 100_000_000L + (it.createdAt % 100_000_000L)) to it } +
                g.settlements.map { (it.date * 100_000_000L + it.id) to it }).sortedByDescending { it.first }
            if (activity.isEmpty()) {
                item {
                    GroupedCard {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.group_no_expenses), style = MaterialTheme.typography.bodyMedium, color = c.secondary, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            TintButton(stringResource(R.string.add_expense), c.blue, Modifier.fillMaxWidth(0.7f), onClick = onAddExpense)
                        }
                    }
                }
            } else item {
                GroupedCard {
                    activity.forEach { (_, any) ->
                        when (any) {
                            is GroupExpense -> key("e${any.id}") {
                                SwipeRow(null, null, stringResource(R.string.delete), { onDeleteExpense(any) }) {
                                    ExpenseRow(g, any, any.id in withReceipt, photos) { onOpenExpense(any) }
                                }
                            }
                            is GroupSettlement -> key("s${any.id}") {
                                SwipeRow(null, null, stringResource(R.string.delete), { onDeleteSettlement(any) }) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(36.dp).clip(CircleShape).background(c.green.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Check, null, tint = c.green, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(if (any.debtId != null) R.string.group_moved_row else R.string.group_payment), style = MaterialTheme.typography.bodyLarge)
                                            Text("${g.who(any.fromMember)} → ${g.who(any.toMember)} · ${dateText(any.date)}", style = MaterialTheme.typography.labelMedium, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(money(any.amountCents, cur), style = MaterialTheme.typography.bodyLarge, color = c.green, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                        RowSeparator(startIndent = 64.dp)
                    }
                    // the sum, like a receipt's last line
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.group_total), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        RollingText(money(g.total, cur), style = MaterialTheme.typography.bodyLarge, color = c.label, fontWeight = FontWeight.Bold)
                    }
                }
                SectionFooter(stringResource(R.string.swipe_delete_hint))
            }
        }
    }

    settling?.let { t ->
        SettleSheet(g, t, onDismiss = { settling = null }) { cents -> settling = null; onRecord(t, cents) }
    }
    if (confirmDelete) {
        IosAlert(
            title = stringResource(R.string.delete_group_title, g.group.name),
            message = stringResource(R.string.delete_group_body),
            confirmText = stringResource(R.string.delete),
            destructive = true,
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
    if (renaming) {
        var name by rememberSaveable { mutableStateOf(g.group.name) }
        IosAlert(
            title = stringResource(R.string.rename),
            message = null,
            confirmText = stringResource(R.string.save),
            confirmEnabled = name.isNotBlank(),
            onConfirm = { renaming = false; onRename(name) },
            onDismiss = { renaming = false },
        ) {
            AlertField(name, { name = it }, stringResource(R.string.group_name_hint), KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        }
    }
    if (adding) {
        var name by rememberSaveable { mutableStateOf("") }
        val taken = g.members.any { it.name.trim().equals(name.trim(), ignoreCase = true) }
        IosAlert(
            title = stringResource(R.string.group_add_person),
            message = null,
            confirmText = stringResource(R.string.add),
            confirmEnabled = name.isNotBlank() && !taken,
            onConfirm = { adding = false; onAddMember(name) },
            onDismiss = { adding = false },
        ) {
            AlertField(name, { name = it }, stringResource(R.string.person_name), KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        }
    }
}

/** "Paid by Marie" or "Paid by Marie +1" when several people paid. */
@Composable
private fun paidByText(g: GroupUi, e: GroupExpense): String {
    val payers = g.payersOf(e)
    val first = payers.keys.firstOrNull() ?: e.paidBy
    return if (payers.size > 1) stringResource(R.string.group_paid_by_more, g.who(first), payers.size - 1)
    else stringResource(R.string.group_paid_by, g.who(first))
}

@Composable
private fun ExpenseRow(g: GroupUi, e: GroupExpense, hasReceipt: Boolean, photos: Map<Long, Long?>, onClick: () -> Unit) {
    val c = Owed.colors
    val cur = g.group.currency
    val mine = g.myShareOf(e)
    var taps by remember { mutableIntStateOf(0) }
    Row(
        Modifier.fillMaxWidth().clickable { taps++; onClick() }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(c.blue.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Text(e.title.trim().firstOrNull()?.uppercase() ?: "€", color = c.blue, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.title.ifBlank { stringResource(R.string.untitled) }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (hasReceipt) {
                    Spacer(Modifier.width(6.dp))
                    Icon(ReceiptIcon, stringResource(R.string.receipt), tint = c.secondary, modifier = Modifier.size(15.dp))
                }
            }
            Text(
                paidByText(g, e) + " · " + dateText(e.date),
                style = MaterialTheme.typography.labelMedium,
                color = c.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(money(e.amountCents, cur), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (mine > 0) Text(stringResource(R.string.group_your_share, money(mine, cur)), style = MaterialTheme.typography.labelSmall, color = c.secondary)
        }
        Spacer(Modifier.width(4.dp))
        CompositionLocalProvider(LocalRelay provides taps) { Chevron(c.tertiary) }
    }
}

// ---------------------------------------------------------------- receipts

/** Opens the camera or the photo picker and hands back the receipt, ready to keep. */
class ReceiptPicker(val takePhoto: () -> Unit, val choose: () -> Unit)

@Composable
fun rememberReceiptPicker(onPicked: (ByteArray) -> Unit): ReceiptPicker {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onPicked)
    val shot = remember { File(ctx.cacheDir, "camera/receipt.jpg").also { it.parentFile?.mkdirs() } }
    val shotUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shot) }
    fun take(uri: Uri) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { Receipts.encode(ctx, uri).also { if (uri == shotUri) shot.delete() } }
            if (bytes != null) latest(bytes)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) take(shotUri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::take) }
    return remember {
        ReceiptPicker(
            takePhoto = {
                app.owed.security.AppLock.expectReturn()
                runCatching { camera.launch(shotUri) }.onFailure { app.owed.security.AppLock.cancelReturn() }
            },
            choose = {
                app.owed.security.AppLock.expectReturn()
                runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    .onFailure { app.owed.security.AppLock.cancelReturn() }
            },
        )
    }
}

/** A saved receipt (or new [bytes] not saved yet), scaled for showing. */
@Composable
fun rememberReceipt(expenseId: Long?, bytes: ByteArray? = null, max: Int = 640): ImageBitmap? {
    val ctx = LocalContext.current
    val rev = Receipts.revision.intValue
    val bmp by produceState<ImageBitmap?>(null, expenseId, bytes, rev, max) {
        value = withContext(Dispatchers.IO) {
            when {
                bytes != null -> runCatching {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                    var sample = 1
                    while (o.outWidth / (sample * 2) >= max && o.outHeight / (sample * 2) >= max) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                }.getOrNull()
                expenseId != null && expenseId > 0 -> Receipts.load(ctx, expenseId, max)?.asImageBitmap()
                else -> null
            }
        }
    }
    return bmp
}

/** Full-screen receipt: pinch to zoom, drag to look around. */
@Composable
fun ReceiptViewer(image: ImageBitmap, onClose: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Image(
                image, stringResource(R.string.receipt),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(1f, 5f)
                            off = if (zoom == 1f) Offset.Zero else off + pan
                        }
                    }
                    .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = off.x; translationY = off.y },
            )
            Text(
                stringResource(R.string.close), color = Color.White, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- expense detail

/** One expense at a glance: who paid how much, who shares it, the receipt. Edit and delete from here. */
@Composable
fun ExpenseDetailSheet(
    g: GroupUi,
    e: GroupExpense,
    people: List<Person>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReceipt: (ByteArray?) -> Unit,
) {
    val c = Owed.colors
    val cur = g.group.currency
    val photos = memberPhotos(g, people)
    val payers = g.payersOf(e)
    val parts = shareOf(e, g.shares)
    val weights = g.shares.filter { it.expenseId == e.id }.associate { it.memberId to it.value }
    val receipt = rememberReceipt(e.id)
    var viewing by remember { mutableStateOf(false) }
    var receiptMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val picker = rememberReceiptPicker { onReceipt(it) }

    SheetFrame(onDismiss = onDismiss) { close ->
        // Close · title · Edit
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            Text(stringResource(R.string.close), color = c.blue, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.CenterStart).clickable(onClick = close))
            Text(stringResource(R.string.group_expense), style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.Center))
            Text(stringResource(R.string.edit), color = c.blue, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.CenterEnd).clickable(onClick = onEdit))
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(e.title.ifBlank { stringResource(R.string.untitled) }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(money(e.amountCents, cur), fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, color = c.label)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dateText(e.date), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                Spacer(Modifier.width(8.dp))
                Pill(stringResource(when (e.split) { Split.EXACT -> R.string.split_exact; Split.SHARES -> R.string.split_shares; else -> R.string.split_equal }), c.blue)
            }
        }

        // the receipt
        if (receipt != null) {
            Box {
                Image(
                    receipt, stringResource(R.string.receipt),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(170.dp).clip(CardShape).clickable { viewing = true },
                )
                Text(
                    stringResource(R.string.receipt_change), color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f)).clickable { receiptMenu = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                )
                Box(Modifier.align(Alignment.BottomEnd)) {
                    IosMenu(receiptMenu, onDismiss = { receiptMenu = false }) {
                        MenuChoice(stringResource(R.string.photo_take), false) { receiptMenu = false; picker.takePhoto() }
                        MenuChoice(stringResource(R.string.photo_choose), false) { receiptMenu = false; picker.choose() }
                        MenuChoice(stringResource(R.string.receipt_remove), false) { receiptMenu = false; onReceipt(null) }
                    }
                }
            }
        } else {
            GroupedCard {
                Box {
                    ListRow(stringResource(R.string.receipt_add), onClick = { receiptMenu = true }, color = c.blue) {
                        Icon(ReceiptIcon, null, tint = c.blue, modifier = Modifier.size(20.dp))
                    }
                    Box(Modifier.align(Alignment.BottomEnd)) {
                        IosMenu(receiptMenu, onDismiss = { receiptMenu = false }) {
                            MenuChoice(stringResource(R.string.photo_take), false) { receiptMenu = false; picker.takePhoto() }
                            MenuChoice(stringResource(R.string.photo_choose), false) { receiptMenu = false; picker.choose() }
                        }
                    }
                }
            }
        }

        SectionHeader(stringResource(R.string.paid_by))
        GroupedCard {
            payers.entries.forEachIndexed { i, (m, cents) ->
                PersonAmountRow(g.who(m), photos[m], if (g.members.firstOrNull { it.id == m }?.isMe == true) c.blue else c.gray, money(cents, cur), c.receivable)
                if (i < payers.size - 1) RowSeparator(startIndent = 60.dp)
            }
        }
        SectionHeader(stringResource(R.string.split_for))
        GroupedCard {
            val list = parts.entries.toList()
            list.forEachIndexed { i, (m, cents) ->
                val extra = if (e.split == Split.SHARES) "  ×${weights[m] ?: 1}" else ""
                PersonAmountRow(g.who(m) + extra, photos[m], if (g.members.firstOrNull { it.id == m }?.isMe == true) c.blue else c.gray, money(cents, cur), c.payable)
                if (i < list.lastIndex) RowSeparator(startIndent = 60.dp)
            }
        }
        Spacer(Modifier.height(20.dp))
        TintButton(stringResource(R.string.delete_expense), c.red, Modifier.fillMaxWidth()) { confirmDelete = true }
    }
    if (viewing && receipt != null) {
        val full = rememberReceipt(e.id, max = 1600)
        ReceiptViewer(full ?: receipt) { viewing = false }
    }
    if (confirmDelete) {
        IosAlert(
            title = stringResource(R.string.delete_expense),
            message = null,
            confirmText = stringResource(R.string.delete),
            destructive = true,
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun PersonAmountRow(name: String, photoId: Long?, tint: Color, amount: String, amountColor: Color) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(name, tint, size = 32.dp, photoId = photoId)
        Spacer(Modifier.width(12.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(amount, style = MaterialTheme.typography.bodyLarge, color = amountColor, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- sheets

/** New group: a name, its currency and who is in it (you are always in it). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateGroupSheet(
    knownNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, currency: String, others: List<String>) -> Unit,
) {
    val c = Owed.colors
    val ctx = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val main = LocalMainCurrency.current
    var name by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf(main) }
    var picking by remember { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    val people = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var saved by remember { mutableStateOf(false) }
    val contactsOn = remember { Contacts.isOn(ctx) }
    var contactHits by remember { mutableStateOf(emptyList<String>()) }

    fun add(n: String) {
        val t = n.trim()
        if (t.isEmpty() || people.any { it.equals(t, ignoreCase = true) }) return
        people += t; typed = ""; haptics.tick()
    }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { Contacts.nameOf(ctx, uri) }?.let(::add) }
    }
    if (contactsOn) {
        LaunchedEffect(typed) {
            val q = typed.trim()
            if (q.isEmpty()) { contactHits = emptyList(); return@LaunchedEffect }
            delay(150)
            contactHits = withContext(Dispatchers.IO) { Contacts.search(ctx, q) }.filter { h -> people.none { it.equals(h, true) } }.take(4)
        }
    }
    val suggestions = knownNames.filter { k -> people.none { it.equals(k, true) } && (typed.isBlank() || k.contains(typed.trim(), true)) }.take(8)
    val canSave = !saved && name.isNotBlank() && (people.isNotEmpty() || typed.isNotBlank())
    val dirty = !saved && (name.isNotBlank() || people.isNotEmpty())

    SheetFrame(onDismiss = onDismiss, dirty = dirty) { close ->
        SheetHeader(stringResource(R.string.new_group), canSave, onCancel = close) {
            saved = true
            haptics.success()
            onSave(name.trim(), currency, (people + listOf(typed.trim())).filter { it.isNotBlank() }.distinctBy { it.lowercase() })
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            GroupBadge(name.ifBlank { "?" }, c.blue, 72.dp)
        }
        Spacer(Modifier.height(14.dp))
        GroupedCard {
            FormField(name, { name = it }, stringResource(R.string.group_name_hint), KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            RowSeparator()
            Box {
                ListRow(stringResource(R.string.group_currency), onClick = { picking = true }) { PopUpLabel(currency) }
                CurrencyMenu(picking, currency, onDismiss = { picking = false }) { currency = it; picking = false }
            }
        }
        SectionHeader(stringResource(R.string.group_people))
        GroupedCard {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(stringResource(R.string.group_you), c.blue, size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.group_you), style = MaterialTheme.typography.bodyLarge)
            }
            people.forEach { p ->
                key(p) {
                    RowSeparator(startIndent = 60.dp)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p, c.gray, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(p, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Default.Close, stringResource(R.string.group_remove), tint = c.tertiary,
                            modifier = Modifier.size(28.dp).clip(CircleShape).clickable { people.remove(p); haptics.tick() }.padding(4.dp),
                        )
                    }
                }
            }
            RowSeparator()
            FormField(
                value = typed,
                onChange = { typed = it },
                placeholder = stringResource(R.string.group_add_person),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (typed.isNotBlank()) {
                            Icon(PlusIcon, stringResource(R.string.add), tint = c.blue, modifier = Modifier.size(36.dp).clip(CircleShape).clickable { add(typed) }.padding(8.dp))
                        }
                        if (contactsOn) {
                            Icon(
                                ContactIcon, stringResource(R.string.contacts_pick), tint = c.blue,
                                modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                                    app.owed.security.AppLock.expectReturn()
                                    runCatching { pickContact.launch(null) }.onFailure { app.owed.security.AppLock.cancelReturn() }
                                }.padding(8.dp),
                            )
                        }
                    }
                },
            )
        }
        val chips = (suggestions + contactHits).distinctBy { it.lowercase() }
        if (chips.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { n -> Chip(n, false, c.blue) { add(n) } }
            }
        }
        SectionFooter(stringResource(R.string.group_people_footer))
    }
}

/**
 * Add or edit one shared expense: who paid (one person, or several with their amounts),
 * how it is split (equally, exact amounts, or shares) and an optional receipt photo.
 */
@Composable
fun GroupExpenseSheet(
    g: GroupUi,
    editing: GroupExpense?,
    people: List<Person>,
    onDismiss: () -> Unit,
    onSave: (GroupExpense, List<GroupShare>, List<GroupPayer>, ByteArray?, Boolean) -> Unit,
    onDelete: (GroupExpense) -> Unit,
) {
    val c = Owed.colors
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val sep = decimalSeparator()
    val cur = g.group.currency
    val dec = Money.digits(cur)
    val today = LocalDate.now().toEpochDay()
    val photos = memberPhotos(g, people)
    val old = editing?.let { e -> g.shares.filter { it.expenseId == e.id } }.orEmpty()
    val oldPayers = editing?.let { e -> g.payers.filter { it.expenseId == e.id } }.orEmpty()

    var amount by rememberSaveable { mutableStateOf(editing?.let { keypadText(it.amountCents, cur, sep) } ?: "") }
    var tipBase by rememberSaveable { mutableStateOf<Long?>(null) }
    var tipPct by rememberSaveable { mutableIntStateOf(0) }
    var presetMenu by remember { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf(editing?.title ?: "") }
    val firstPayer = editing?.paidBy ?: g.me?.id ?: g.members.first().id
    var split by rememberSaveable { mutableIntStateOf(editing?.split ?: Split.EQUAL) }
    var day by rememberSaveable { mutableLongStateOf(editing?.date ?: today) }
    var pickingDay by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    // receipt: new picture, or the old one taken away
    var newReceipt by remember { mutableStateOf<ByteArray?>(null) }
    var dropReceipt by remember { mutableStateOf(false) }
    var receiptMenu by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val picker = rememberReceiptPicker { newReceipt = it; dropReceipt = false; haptics.tick() }
    val receipt = rememberReceipt(if (dropReceipt) null else editing?.id, newReceipt, max = 320)

    // who paid: tap one face or more. Two or more share the bill equally unless amounts are typed
    val payOn = remember {
        mutableStateMapOf<Long, Boolean>().apply {
            g.members.forEach { m -> put(m.id, if (oldPayers.size > 1) oldPayers.any { it.memberId == m.id } else m.id == firstPayer) }
        }
    }
    val payAmt = remember {
        mutableStateMapOf<Long, String>().apply {
            g.members.forEach { m -> put(m.id, oldPayers.firstOrNull { it.memberId == m.id }?.let { keypadText(it.amountCents, cur, sep) } ?: "") }
        }
    }
    var fillEqualAfter by remember { mutableStateOf(false) }
    var payTyped by rememberSaveable {
        mutableStateOf(oldPayers.size > 1 && editing != null &&
            allocate(editing.amountCents, oldPayers.map { 1L }).sorted() != oldPayers.map { it.amountCents }.sorted())
    }
    // per member: included (equal), typed amount (exact), and share count (shares)
    val included = remember {
        mutableStateMapOf<Long, Boolean>().apply {
            g.members.forEach { m -> put(m.id, editing == null || old.any { it.memberId == m.id && it.value > 0 }) }
        }
    }
    val exact = remember {
        mutableStateMapOf<Long, String>().apply {
            g.members.forEach { m -> put(m.id, if (editing?.split == Split.EXACT) old.firstOrNull { it.memberId == m.id }?.value?.let { keypadText(it, cur, sep) } ?: "" else "") }
        }
    }
    val counts = remember {
        mutableStateMapOf<Long, Int>().apply {
            g.members.forEach { m -> put(m.id, if (editing?.split == Split.SHARES) (old.firstOrNull { it.memberId == m.id }?.value ?: 0L).toInt() else 1) }
        }
    }
    val focused = remember { mutableStateMapOf<String, Boolean>() }
    val keypadVisible = focused.values.none { it }

    val cents = Money.parse(amount, cur)?.takeIf { it > 0 }
    val members = g.members.sortedWith(compareByDescending<GroupMember> { it.isMe }.thenBy { it.name.lowercase() })
    fun parsed(s: String) = Money.parse(s, cur) ?: 0L
    val payerIds = members.filter { payOn[it.id] == true }.map { it.id }
    val several = payerIds.size > 1
    fun equalPay(total: Long): Map<Long, Long> = if (payerIds.isEmpty()) emptyMap() else allocate(total, payerIds.map { 1L }).let { a -> payerIds.indices.associate { payerIds[it] to a[it] } }
    val payers: Map<Long, Long> = when {
        payerIds.isEmpty() || cents == null -> emptyMap()
        !several -> mapOf(payerIds[0] to cents)
        payTyped -> payerIds.associateWith { parsed(payAmt[it].orEmpty()) }.filterValues { it > 0 }
        else -> equalPay(cents)
    }
    val paidSum = payers.values.sum()
    val payersOk = cents != null && payers.isNotEmpty() && paidSum == cents
    // typed amounts start from the equal split
    fun fillEqual() { cents?.let { t -> equalPay(t).forEach { (m, v) -> payAmt[m] = keypadText(v, cur, sep) } } }
    LaunchedEffect(payerIds) { if (fillEqualAfter) { fillEqual(); fillEqualAfter = false } }
    // the parts as they would be saved
    val parts: Map<Long, Long> = when (split) {
        Split.EXACT -> members.associate { it.id to parsed(exact[it.id].orEmpty()) }.filterValues { it > 0 }
        Split.SHARES -> {
            val ws = members.filter { (counts[it.id] ?: 0) > 0 }
            if (cents == null || ws.isEmpty()) emptyMap() else {
                val a = allocate(cents, ws.map { (counts[it.id] ?: 0).toLong() }); ws.indices.associate { ws[it].id to a[it] }
            }
        }
        else -> {
            val ws = members.filter { included[it.id] == true }
            if (cents == null || ws.isEmpty()) emptyMap() else {
                val a = allocate(cents, ws.map { 1L }); ws.indices.associate { ws[it].id to a[it] }
            }
        }
    }
    val assigned = parts.values.sum()
    val exactOk = split != Split.EXACT || (cents != null && assigned == cents)
    val canSave = !saved && cents != null && parts.isNotEmpty() && exactOk && payersOk
    val (checkAmount, amountDialog) = rememberAmountCheck(cents, cur, g.expenses.filter { it.id != editing?.id }.map { it.amountCents })
    val dirty = !saved && (newReceipt != null || dropReceipt || if (editing == null) amount.isNotEmpty() || title.isNotBlank() else
        cents != editing.amountCents || title != editing.title || payerIds.toSet() != (if (oldPayers.size > 1) oldPayers.map { it.memberId }.toSet() else setOf(editing.paidBy)) ||
            payers != payersOf(editing, oldPayers) || split != editing.split || day != editing.date)

    SheetFrame(
        onDismiss = onDismiss,
        dirty = dirty,
        bottom = { if (keypadVisible) Keypad(dec) { amount = keypadInput(amount, it, sep, dec) } },
    ) { close ->
        SheetHeader(stringResource(if (editing != null) R.string.edit_expense else R.string.add_expense), canSave, onCancel = close, beforeSave = checkAmount) {
            saved = true
            haptics.success()
            val mainPayer = payers.maxByOrNull { it.value }!!.key
            val e = GroupExpense(
                id = editing?.id ?: 0,
                groupId = g.group.id,
                title = title.trim(),
                amountCents = cents!!,
                paidBy = mainPayer,
                date = day,
                split = split,
                createdAt = editing?.createdAt ?: System.currentTimeMillis(),
            )
            val shares = when (split) {
                Split.EXACT -> parts.map { (m, v) -> GroupShare(expenseId = e.id, memberId = m, value = v) }
                Split.SHARES -> members.filter { (counts[it.id] ?: 0) > 0 }.map { GroupShare(expenseId = e.id, memberId = it.id, value = (counts[it.id] ?: 0).toLong()) }
                else -> members.filter { included[it.id] == true }.map { GroupShare(expenseId = e.id, memberId = it.id, value = 1) }
            }
            val payerRows = if (payers.size > 1) payers.map { (m, v) -> GroupPayer(expenseId = e.id, memberId = m, amountCents = v) } else emptyList()
            onSave(e, shares, payerRows, newReceipt, dropReceipt && newReceipt == null)
        }
        Spacer(Modifier.height(6.dp))
        AmountDisplay(input = amount, currency = cur, color = c.label, onCurrency = null, onClick = { focus.clearFocus() })
        // tip helper: adds 5, 10 or 15 % to the bill (tap again to take it off)
        if (tipBase != null || cents != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tip), style = MaterialTheme.typography.labelLarge, color = c.secondary)
                listOf(5, 10, 15).forEach { pct ->
                    Chip("+$pct%", tipPct == pct, c.blue) {
                        val base = tipBase ?: cents ?: return@Chip
                        if (tipPct == pct) { amount = keypadText(base, cur, sep); tipPct = 0; tipBase = null }
                        else { tipBase = base; tipPct = pct; amount = keypadText(Math.round(base * (100 + pct) / 100.0), cur, sep) }
                        haptics.tick()
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        GroupedCard {
            FormField(
                value = title, onChange = { title = it }, placeholder = stringResource(R.string.expense_what),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onFocusChange = { focused["title"] = it },
                trailing = {
                    // receipt: a camera button, or the picture itself once there is one
                    Box {
                        if (receipt != null) {
                            Image(receipt, stringResource(R.string.receipt), contentScale = ContentScale.Crop,
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).clickable { receiptMenu = true })
                        } else {
                            Icon(ReceiptIcon, stringResource(R.string.receipt_add), tint = c.blue,
                                modifier = Modifier.size(36.dp).clip(CircleShape).clickable { receiptMenu = true }.padding(7.dp))
                        }
                        IosMenu(receiptMenu, onDismiss = { receiptMenu = false }) {
                            if (receipt != null) MenuChoice(stringResource(R.string.receipt), false) { receiptMenu = false; viewing = true }
                            MenuChoice(stringResource(R.string.photo_take), false) { receiptMenu = false; picker.takePhoto() }
                            MenuChoice(stringResource(R.string.photo_choose), false) { receiptMenu = false; picker.choose() }
                            if (receipt != null) MenuChoice(stringResource(R.string.receipt_remove), false) {
                                receiptMenu = false; newReceipt = null; dropReceipt = true
                            }
                        }
                    }
                },
            )
            RowSeparator()
            DateRow(stringResource(R.string.date), day, onClick = { pickingDay = true }, onClear = null)
        }

        // who paid: tap one face, or two or more when the bill was shared
        SectionHeader(stringResource(R.string.paid_by))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            members.forEach { m ->
                val on = payOn[m.id] == true
                val bg by animateColorAsState(if (on) c.blue else c.card, label = "payer")
                val fg by animateColorAsState(if (on) Color.White else c.label, label = "payerText")
                Row(
                    Modifier
                        .hop(on)
                        .clip(CircleShape)
                        .background(bg)
                        .clickable {
                            // someone always paid: the last chosen face stays on
                            if (!on || payerIds.size > 1) {
                                payOn[m.id] = !on
                                if (payTyped) { payAmt[m.id] = ""; fillEqualAfter = true }
                                haptics.tick()
                            }
                        }
                        .padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(g.who(m.id), if (on) Color.White else c.gray, size = 30.dp, photoId = photos[m.id])
                    Spacer(Modifier.width(8.dp))
                    Text(g.who(m.id), color = fg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (several) {
            Spacer(Modifier.height(10.dp))
            SegmentedControl(
                options = listOf(stringResource(R.string.split_equal), stringResource(R.string.split_exact)),
                selected = if (payTyped) 1 else 0,
                onSelect = { payTyped = it == 1; if (payTyped) fillEqual(); haptics.tick() },
                compact = true,
            )
            Spacer(Modifier.height(10.dp))
            GroupedCard {
                val shown = members.filter { payOn[it.id] == true }
                shown.forEachIndexed { i, m ->
                    key("p${m.id}") {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(g.who(m.id), if (m.isMe) c.blue else c.gray, size = 30.dp, photoId = photos[m.id])
                            Spacer(Modifier.width(10.dp))
                            Text(g.who(m.id), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (payTyped) {
                                Box(Modifier.width(112.dp)) {
                                    FormField(
                                        value = payAmt[m.id].orEmpty(),
                                        onChange = { v -> payAmt[m.id] = v.filter { it.isDigit() || it == '.' || it == ',' }.replace('.', sep).replace(',', sep) },
                                        placeholder = money(0, cur),
                                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End, color = c.receivable),
                                        onFocusChange = { focused["pay${m.id}"] = it },
                                    )
                                }
                            } else {
                                Text(cents?.let { money(payers[m.id] ?: 0L, cur) } ?: "–", style = MaterialTheme.typography.bodyLarge, color = c.receivable)
                            }
                        }
                    }
                    if (i < shown.lastIndex) RowSeparator(startIndent = 56.dp)
                }
            }
            if (payTyped && cents != null && paidSum != cents) {
                val diff = cents - paidSum
                ErrorText(stringResource(if (diff > 0) R.string.payers_left else R.string.split_over, money(kotlin.math.abs(diff), cur)))
            }
        }

        // how it is split
        SectionHeader(stringResource(R.string.split_between))
        SegmentedControl(
            options = listOf(stringResource(R.string.split_equal), stringResource(R.string.split_exact), stringResource(R.string.split_shares)),
            selected = split,
            onSelect = { split = it; haptics.tick() },
            compact = true,
        )
        // presets: everyone, or just you and one other person
        if (split == Split.EQUAL && members.size > 2) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val everyone = members.all { included[it.id] == true }
                Chip(stringResource(R.string.split_everyone), everyone, c.blue) { members.forEach { included[it.id] = true }; haptics.tick() }
                Box {
                    val pair = members.count { included[it.id] == true } == 2 && g.me?.let { included[it.id] } == true
                    Chip(stringResource(R.string.split_me_and), pair, c.blue) { presetMenu = true }
                    IosMenu(presetMenu, onDismiss = { presetMenu = false }) {
                        members.filter { !it.isMe }.forEach { m ->
                            MenuChoice(m.name, false) {
                                presetMenu = false
                                members.forEach { included[it.id] = it.isMe || it.id == m.id }
                                haptics.tick()
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        GroupedCard {
            members.forEachIndexed { i, m ->
                key(m.id) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(if (split == Split.EQUAL) Modifier.clickable { included[m.id] = included[m.id] != true; haptics.tick() } else Modifier)
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (split == Split.EQUAL) {
                            FillCheck(included[m.id] == true, c.green, c.tertiary)
                            Spacer(Modifier.width(12.dp))
                        }
                        Avatar(g.who(m.id), if (m.isMe) c.blue else c.gray, size = 30.dp, photoId = photos[m.id])
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.who(m.id), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (split != Split.EXACT) {
                                val part = parts[m.id]
                                RollingText(if (part != null) money(part, cur) else "—", style = MaterialTheme.typography.labelMedium, color = if (part != null) c.payable else c.tertiary)
                            }
                        }
                        when (split) {
                            Split.SHARES -> {
                                val n = counts[m.id] ?: 0
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StepButton("−", n > 0) { counts[m.id] = n - 1; haptics.tick() }
                                    RollingText("$n", style = MaterialTheme.typography.titleMedium, color = c.label, modifier = Modifier.widthIn(min = 32.dp))
                                    StepButton("+", n < 99) { counts[m.id] = n + 1; haptics.tick() }
                                }
                            }
                            Split.EXACT -> {
                                Box(Modifier.width(112.dp)) {
                                    FormField(
                                        value = exact[m.id].orEmpty(),
                                        onChange = { v -> exact[m.id] = v.filter { it.isDigit() || it == '.' || it == ',' }.replace('.', sep).replace(',', sep) },
                                        placeholder = money(0, cur),
                                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
                                        onFocusChange = { focused["x${m.id}"] = it },
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                }
                if (i < members.lastIndex) RowSeparator(startIndent = 60.dp)
            }
        }
        if (split == Split.EXACT && cents != null && assigned != cents) {
            val diff = cents - assigned
            ErrorText(stringResource(if (diff > 0) R.string.split_left else R.string.split_over, money(kotlin.math.abs(diff), cur)))
        }
        if (editing != null) {
            Spacer(Modifier.height(20.dp))
            TintButton(stringResource(R.string.delete_expense), c.red, Modifier.fillMaxWidth()) { confirmDelete = true }
        }
    }
    amountDialog()
    if (pickingDay) DatePick(day, onPick = { day = it; pickingDay = false }, onDismiss = { pickingDay = false })
    if (viewing && receipt != null) {
        val full = rememberReceipt(if (dropReceipt) null else editing?.id, newReceipt, max = 1600)
        ReceiptViewer(full ?: receipt) { viewing = false }
    }
    if (confirmDelete && editing != null) {
        IosAlert(
            title = stringResource(R.string.delete_expense),
            message = null,
            confirmText = stringResource(R.string.delete),
            destructive = true,
            onConfirm = { confirmDelete = false; onDelete(editing) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Owed.colors
    var taps by remember { mutableIntStateOf(0) }
    Box(
        Modifier
            .size(32.dp)
            .hop(taps % 2 == 1)
            .clip(CircleShape)
            .background(c.blue.copy(alpha = if (enabled) 0.14f else 0.05f))
            .clickable(enabled = enabled) { taps++; onClick() },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (enabled) c.blue else c.tertiary, style = MaterialTheme.typography.titleMedium) }
}

/** A member's name for texts and pictures outside the app ("You" stays "You"). */
fun GroupUi.whoPlain(ctx: android.content.Context, id: Long): String {
    val m = members.firstOrNull { it.id == id } ?: return ""
    return if (m.isMe) ctx.getString(R.string.group_you) else m.name
}

/** "Hi Anna! For “Naxos”, you owe me €20." — or "…you owe Nikos €20." when it isn't you. */
fun groupReminder(ctx: android.content.Context, g: GroupUi, t: Transfer): String {
    val first = g.name(t.from).trim().split(Regex("\\s+")).firstOrNull().orEmpty()
    val amount = Money.format(t.cents, g.group.currency, ctx.resources.configuration.locales[0])
    val toMe = g.members.firstOrNull { it.id == t.to }?.isMe == true
    return if (toMe) ctx.getString(R.string.group_reminder_me, first, g.group.name, amount)
    else ctx.getString(R.string.group_reminder_other, first, g.group.name, g.name(t.to), amount)
}

/** Mark a payment inside the group: the whole amount, or part of it (the rest stays owed). */
@Composable
fun SettleSheet(g: GroupUi, t: Transfer, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    val c = Owed.colors
    val haptics = rememberHaptics()
    val sep = decimalSeparator()
    val cur = g.group.currency
    val dec = Money.digits(cur)
    var amount by rememberSaveable { mutableStateOf(keypadText(t.cents, cur, sep)) }
    var saved by remember { mutableStateOf(false) }
    val cents = Money.parse(amount, cur)
    val over = cents != null && cents > t.cents
    val canSave = !saved && cents != null && cents > 0 && !over
    SheetFrame(onDismiss = onDismiss, dirty = false, bottom = { Keypad(dec) { amount = keypadInput(amount, it, sep, dec) } }) { close ->
        SheetHeader(stringResource(R.string.group_record_title), canSave, onCancel = close) {
            saved = true; haptics.success(); onSave(cents!!)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Avatar(g.who(t.from), c.payable, size = 40.dp)
            RelayIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, c.tertiary, Modifier.size(22.dp), trigger = 0)
            Avatar(g.who(t.to), c.receivable, size = 40.dp)
        }
        Text("${g.who(t.from)} → ${g.who(t.to)}", style = MaterialTheme.typography.bodyMedium, color = c.secondary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        AmountDisplay(input = amount, currency = cur, color = c.green, onCurrency = null, onClick = {})
        if (over) ErrorText(stringResource(R.string.group_record_over, money(t.cents, cur)))
        ChipRow(listOf(stringResource(R.string.group_record_full)), selected = if (cents == t.cents) stringResource(R.string.group_record_full) else null, color = c.green) {
            amount = keypadText(t.cents, cur, sep)
        }
        SectionFooter(stringResource(R.string.group_record_footer, money(t.cents, cur)))
    }
}
