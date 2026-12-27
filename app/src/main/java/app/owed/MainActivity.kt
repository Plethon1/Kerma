package app.owed

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.Color
import app.owed.ui.LocalSimple
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import app.owed.ui.HelpScreen
import app.owed.ui.SearchScreen
import app.owed.ui.PenUnderline
import app.owed.ui.ExpenseDetailSheet
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.add
import app.owed.ui.GroupIcon
import app.owed.ui.GroupExpenseSheet
import app.owed.ui.CreateGroupSheet
import app.owed.ui.GroupScreen
import app.owed.ui.GroupsScreen
import app.owed.ui.LocalNavVisibility
import app.owed.ui.LocalSharedScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import app.owed.security.AppLock
import app.owed.security.DbFile
import app.owed.security.Erase
import app.owed.security.Passcode
import app.owed.security.RestartActivity
import app.owed.ui.AlertField
import app.owed.ui.IosAlert
import app.owed.ui.LockScreen
import app.owed.ui.LockedOutScreen
import app.owed.ui.RestoreResult
import app.owed.ui.SecuringScreen
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.owed.data.FeedItem
import app.owed.data.FeedType
import app.owed.ui.ArrowInIcon
import app.owed.ui.ArrowOutIcon
import app.owed.ui.DebtSheet
import app.owed.ui.LocalMainCurrency
import app.owed.ui.MainViewModel
import app.owed.ui.Onboarding
import app.owed.data.DEFAULT_CURRENCY
import app.owed.ui.BalanceScreen
import app.owed.ui.OverviewScreen
import app.owed.ui.PaymentSheet
import app.owed.ui.SuccessCheck
import app.owed.ui.UndoBar
import app.owed.ui.rememberHaptics
import app.owed.ui.PeopleScreen
import app.owed.ui.PersonScreen
import app.owed.ui.RowSeparator
import app.owed.ui.SettingsScreen
import app.owed.ui.SwapIcon
import app.owed.ui.kermaPage
import app.owed.ui.HomeIcon
import app.owed.ui.GearIcon
import app.owed.ui.TransactionsScreen
import app.owed.ui.TxnSheet
import app.owed.ui.theme.Owed
import app.owed.ui.theme.OwedTheme
import java.time.LocalDate

/** A quick action from the widget or an app-icon shortcut, waiting for the app to open. */
object LaunchAction {
    var pending by mutableStateOf<String?>(null)
    fun take(intent: android.content.Intent?) {
        val a = intent?.action ?: return
        if (a.startsWith("app.owed.action.ADD_")) pending = a
    }
}

class MainActivity : AppCompatActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        LaunchAction.take(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) LaunchAction.take(intent)
        enableEdgeToEdge()
        applyWindowPrivacy()
        val app = application as OwedApp
        app.sounds // load sounds early so the first one plays instantly
        val prefs = getSharedPreferences("ui", Context.MODE_PRIVATE)
        setContent {
            var dbReady by remember { mutableStateOf(app.dbOpened) }
            var lockedOut by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                if (dbReady) return@LaunchedEffect
                lockedOut = withContext(Dispatchers.IO) {
                    DbFile.isUnreadable(this@MainActivity) || runCatching { app.db }.isFailure
                }
                dbReady = true
            }
            val rootState = rememberSaveableStateHolder()
            var themeMode by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            val dark = when (themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            // Status/navigation bar icons follow the in-app theme choice, not only the system.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            OwedTheme(dark) {
                when {
                    !dbReady -> SecuringScreen()
                    lockedOut -> LockedOutScreen(onErase = {
                        Erase.everything(this@MainActivity)
                        RestartActivity.restart(this@MainActivity)
                    })
                    AppLock.locked -> LockScreen()
                    // Kept in a state holder so tabs, open screens and drafts come back after unlocking
                    else -> rootState.SaveableStateProvider("root") {
                        EconomicsRoot(themeMode, onTheme = { mode ->
                            themeMode = mode
                            prefs.edit().putInt("theme", mode).apply()
                        })
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onStart(this)
        applyWindowPrivacy()
    }

    override fun onStop() {
        AppLock.onStop(this, isChangingConfigurations)
        super.onStop()
    }
}

/**
 * With the passcode lock on, the app switcher shows a blank card instead of your numbers
 * (Android 13+; older versions use FLAG_SECURE, which also blocks screenshots).
 */
fun android.app.Activity.applyWindowPrivacy() {
    val hide = Passcode.isOn(this)
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        setRecentsScreenshotEnabled(!hide)
    } else if (hide) {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }
}

private const val TAB_OVERVIEW = 0
private const val TAB_OWED = 1
private const val TAB_I_OWE = 2
private const val TAB_TXNS = 3
private const val TAB_GROUPS = 4
/** openPerson value for the balance screen (person ids are never negative). */
private const val BALANCE = -2L
private const val SETTINGS = -3L
private const val SEARCH = -4L
private const val HELP = -5L
/** Group detail routes: GROUP_BASE - groupId (always below every other route). */
private const val GROUP_BASE = -1000L
private fun groupRoute(id: Long) = GROUP_BASE - id

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun EconomicsRoot(themeMode: Int, onTheme: (Int) -> Unit, vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val simple = mode == UiPrefs.MODE_SIMPLE
    val undo by vm.undo.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val haptics = rememberHaptics()
    var celebrate by remember { mutableIntStateOf(0) }
    val tabStates = rememberSaveableStateHolder()

    var tab by rememberSaveable { mutableIntStateOf(TAB_OVERVIEW) }
    // Person detail: id + which side we are looking at
    var openPerson by rememberSaveable { mutableLongStateOf(-1L) }
    var openTheyOweMe by rememberSaveable { mutableStateOf(true) }

    // Debt sheet
    var debtSheet by rememberSaveable { mutableStateOf(false) }
    var debtPreset by rememberSaveable { mutableLongStateOf(-1L) }
    var debtTheyOweMe by rememberSaveable { mutableStateOf(true) }
    var debtEditId by rememberSaveable { mutableLongStateOf(-1L) }
    // Payment dialog
    var payDebtId by rememberSaveable { mutableLongStateOf(-1L) }
    var payEditId by rememberSaveable { mutableLongStateOf(-1L) }
    // Groups: new-group sheet, and the expense sheet (group id + expense id, -1 = new)
    var groupSheet by rememberSaveable { mutableStateOf(false) }
    var expenseGroup by rememberSaveable { mutableLongStateOf(-1L) }
    var expenseEdit by rememberSaveable { mutableLongStateOf(-1L) }
    // expense detail (tap an expense): its id, -1 = closed
    var expenseView by rememberSaveable { mutableLongStateOf(-1L) }
    // Transaction sheet
    var txnSheet by rememberSaveable { mutableStateOf(false) }
    var txnEditId by rememberSaveable { mutableLongStateOf(-1L) }
    var txnIncome by rememberSaveable { mutableStateOf(false) }

    // Where "Back" from a person goes: the tabs, or the balance screen they came from
    var personFrom by rememberSaveable { mutableLongStateOf(-1L) }
    fun closePerson() { openPerson = if (openPerson >= 0L) personFrom else -1L; personFrom = -1L }
    var showIntro by rememberSaveable { mutableStateOf(false) }
    // Simple mode hides the spending and groups tabs
    if (simple && tab == TAB_GROUPS) tab = TAB_OVERVIEW

    BackHandler(enabled = openPerson != -1L || tab != TAB_OVERVIEW) {
        if (openPerson != -1L) closePerson() else tab = TAB_OVERVIEW
    }

    fun toast(res: Int) = Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show()
    // short notes from the app (budget lines crossed and the like)
    LaunchedEffect(Unit) { vm.notices.collect { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() } }
    fun checked(ok: Boolean) { if (!ok) toast(R.string.error_rejected) }

    fun addDebt(theyOweMe: Boolean, presetId: Long = -1L) {
        debtTheyOweMe = theyOweMe; debtPreset = presetId; debtEditId = -1L; debtSheet = true
    }
    fun addTxn(income: Boolean = false) { txnEditId = -1L; txnIncome = income; txnSheet = true }
    // the widget's and shortcuts' quick adds open the right sheet once the data is in
    val launch = LaunchAction.pending
    LaunchedEffect(launch, state != null) {
        if (launch == null || state == null) return@LaunchedEffect
        when (launch) {
            KermaWidget.ACTION_ADD_OWED -> addDebt(true)
            KermaWidget.ACTION_ADD_IOWE -> addDebt(false)
            KermaWidget.ACTION_ADD_TXN -> addTxn()
        }
        LaunchAction.pending = null
    }

    fun openFeed(f: FeedItem) {
        when {
            f.txn != null -> { txnEditId = f.txn.id; txnSheet = true }
            f.personId != null -> {
                openTheyOweMe = f.type in setOf(FeedType.REPAID_TO_ME, FeedType.NEW_RECEIVABLE, FeedType.LENT)
                personFrom = if (openPerson == BALANCE) BALANCE else -1L
                openPerson = f.personId
            }
        }
    }

    // Export: plain JSON, or an encrypted .kerma file when the user chose a password
    var exportPassword by remember { mutableStateOf<CharArray?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.export(uri, null) { toast(if (it) R.string.backup_done else R.string.backup_failed) } }
    val exportEncryptedLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pw = exportPassword
        exportPassword = null
        if (uri != null && pw != null) vm.export(uri, pw) { toast(if (it) R.string.backup_done else R.string.backup_failed) }
        else pw?.fill('\u0000')
    }

    // Accountant's export (CSV of the open book)
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri) { toast(if (it) R.string.csv_done else R.string.backup_failed) }
    }

    // Restore: asks for the password only if the file is encrypted
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var restoreWrong by remember { mutableStateOf(false) }
    fun restore(uri: android.net.Uri, pw: CharArray?) {
        vm.restore(uri, pw) { r ->
            when (r) {
                RestoreResult.OK -> { restoreUri = null; toast(R.string.restore_done) }
                RestoreResult.NEEDS_PASSWORD -> { restoreWrong = false; restoreUri = uri }
                RestoreResult.WRONG_PASSWORD -> { restoreWrong = true; restoreUri = uri }
                RestoreResult.FAILED -> { restoreUri = null; toast(R.string.backup_failed) }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) restore(uri, null) }

    // First launch: welcome (only for a brand-new, empty app)
    val uiPrefs = remember { ctx.getSharedPreferences(Sounds.PREFS, Context.MODE_PRIVATE) }
    var welcomed by remember { mutableStateOf(uiPrefs.getBoolean("welcomed", false)) }
    fun markWelcomed() { welcomed = true; uiPrefs.edit().putBoolean("welcomed", true).apply() }

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabPadding = PaddingValues(bottom = 72.dp + navInset)

    // ---- the opening film: a brand-new, empty app only (or "Watch the intro again" in Settings)
    val st = state
    if (st != null && !welcomed && (st.people.isNotEmpty() || st.txns.isNotEmpty() || st.openingCents != 0L || st.groups.isNotEmpty())) {
        LaunchedEffect(Unit) { markWelcomed() } // existing users never see it
    }
    val firstRun = !welcomed && (st == null || (st.people.isEmpty() && st.txns.isEmpty() && st.openingCents == 0L && st.groups.isEmpty()))
    var reveal by rememberSaveable { mutableStateOf(false) }
    if (firstRun || showIntro) {
        if (st == null && !showIntro) { Box(Modifier.fillMaxSize().background(Color(0xFF040606))); return }
        Onboarding(
            introOnly = !firstRun,
            appDark = Owed.colors.isDark,
            onFinish = { cur, cents, m ->
                vm.finishWelcome(cur, cents); vm.setMode(m); haptics.success()
                reveal = true; markWelcomed()
            },
            onClose = { showIntro = false },
        )
        return
    }
    // after the film the app arrives with a soft zoom
    val arrive = remember { Animatable(if (reveal) 0f else 1f) }
    LaunchedEffect(reveal) { if (reveal && arrive.value < 1f) arrive.animateTo(1f, tween(750, easing = FastOutSlowInEasing)) }

    val baseDensity = LocalDensity.current
    val density = if (simple) Density(baseDensity.density * 1.06f, baseDensity.fontScale * 1.12f) else baseDensity
    CompositionLocalProvider(LocalMainCurrency provides (state?.mainCurrency ?: DEFAULT_CURRENCY), LocalDensity provides density, LocalSimple provides simple) {
    Box(Modifier.fillMaxSize().kermaPage(Owed.colors).graphicsLayer {
        alpha = arrive.value; val sc = 1.06f - 0.06f * arrive.value; scaleX = sc; scaleY = sc
    }) {
        SharedTransitionLayout {
        AnimatedContent(
                targetState = openPerson,
                transitionSpec = {
                    // iOS-style push / pop: tabs < balance < person
                    fun depth(v: Long) = when { v == -1L -> 0; v == HELP -> 2; v == BALANCE || v == SETTINGS || v == SEARCH || v <= GROUP_BASE -> 1; else -> 2 }
                    if (depth(targetState) > depth(initialState)) {
                        slideInHorizontally { it } togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                    } else {
                        (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith slideOutHorizontally { it }
                    }
                },
                label = "nav",
            ){ personId ->
            CompositionLocalProvider(LocalSharedScope provides this@SharedTransitionLayout, LocalNavVisibility provides this@AnimatedContent) {
            if (personId == SETTINGS) {
                SettingsScreen(
                                openingCents = state?.openingCents ?: 0L,
                                mainCurrency = state?.mainCurrency ?: DEFAULT_CURRENCY,
                                onCurrency = vm::setMainCurrency,
                                themeMode = themeMode,
                                contentPadding = WindowInsets.navigationBars.add(WindowInsets(bottom = 24.dp)).asPaddingValues(),
                                onBack = { openPerson = -1L },
                                onTheme = onTheme,
                                onOpening = vm::setOpening,
                                onExport = { pw ->
                                    AppLock.expectReturn()
                                    if (pw == null) exportLauncher.launch("kerma-backup-${LocalDate.now()}.json")
                                    else { exportPassword = pw; exportEncryptedLauncher.launch("kerma-backup-${LocalDate.now()}.kerma") }
                                },
                                onImport = {
                                    AppLock.expectReturn()
                                    importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/*"))
                                },
                                mode = mode,
                                onMode = { vm.setMode(it); if (it == UiPrefs.MODE_SIMPLE && tab == TAB_GROUPS) tab = TAB_OVERVIEW },
                                onExportCsv = {
                                    AppLock.expectReturn()
                                    csvLauncher.launch("kerma-${LocalDate.now()}.csv")
                                },
                                onHelp = { openPerson = HELP },
                                onReplayIntro = { showIntro = true },
                            )
            } else if (personId == SEARCH) {
                state?.let { st ->
                    SearchScreen(
                        st,
                        onBack = { openPerson = -1L },
                        onOpenPerson = { pid, owed -> openTheyOweMe = owed; personFrom = SEARCH; openPerson = pid },
                        onOpenTxn = { t -> txnEditId = t.id; txnSheet = true },
                        onOpenGroup = { openPerson = groupRoute(it) },
                    )
                }
            } else if (personId == HELP) {
                HelpScreen(onBack = { openPerson = SETTINGS })
            } else if (personId <= GROUP_BASE) {
                val gid = GROUP_BASE - personId
                val g = state?.groups?.firstOrNull { it.group.id == gid }
                val latestGroups by rememberUpdatedState(state?.groups)
                if (g == null) {
                    // a brand-new group can open a moment before the list catches up: only leave if it stays missing
                    if (state != null) LaunchedEffect(personId) {
                        kotlinx.coroutines.delay(1200)
                        if (latestGroups?.none { it.group.id == gid } == true) openPerson = -1L
                    }
                } else {
                    GroupScreen(
                        g = g,
                        people = state?.people.orEmpty(),
                        onBack = { openPerson = -1L },
                        onAddExpense = { expenseEdit = -1L; expenseGroup = gid },
                        onOpenExpense = { expenseView = it.id },
                        onDeleteExpense = { e -> vm.deleteGroupExpense(g, e) },
                        onRecord = { t, cents -> vm.recordSettlement(gid, t, cents); haptics.success(); if (g.transfers.size == 1 && cents == t.cents) celebrate++ },
                        onMove = { vm.moveGroupOwes(it); haptics.success() },
                        onArchive = { vm.archiveGroup(g.group, it); if (it) openPerson = -1L },
                        onDeleteSettlement = vm::deleteSettlement,
                        onRename = { vm.renameGroup(g.group, it) },
                        onAddMember = { vm.addMembers(gid, listOf(it)) },
                        onRemoveMember = { vm.removeMember(g, it) },
                        onDelete = { openPerson = -1L; vm.deleteGroup(g) },
                    )
                }
            } else if (personId == BALANCE) {
                state?.let { BalanceScreen(it, onBack = { openPerson = -1L }, onFeedClick = ::openFeed) }
            } else if (personId == -1L) {
                Box(Modifier.fillMaxSize()) {
                    tabStates.SaveableStateProvider(tab) {
                        when (tab) {
                            TAB_OWED, TAB_I_OWE -> {
                                val owed = tab == TAB_OWED
                                PeopleScreen(
                                    theyOweMe = owed,
                                    people = if (owed) state?.owedToMe else state?.iOwe,
                                    contentPadding = tabPadding,
                                    onOpen = { openTheyOweMe = owed; openPerson = it },
                                    onAdd = { addDebt(owed) },
                                    onSettleAll = { p -> vm.settle(p.open.map { it.debt.id }); celebrate++ },
                                    onDeleteSide = vm::deleteSide,
                                    groupOwes = state?.groupOwes.orEmpty().filter { it.theyOweMe == owed },
                                    onOpenGroup = { openPerson = groupRoute(it) },
                                    onMoveOwe = { vm.moveGroupOwes(listOf(it)); haptics.success() },
                                )
                            }

                            TAB_TXNS -> TransactionsScreen(state, tabPadding, onAdd = { addTxn() }, onFeedClick = ::openFeed, onBudget = vm::setBudget)

                            TAB_GROUPS -> GroupsScreen(
                                groups = state?.groups,
                                contentPadding = tabPadding,
                                onOpen = { openPerson = groupRoute(it) },
                                onAdd = { groupSheet = true },
                            )

                            else -> OverviewScreen(
                                state = state,
                                contentPadding = tabPadding,
                                onAddOwedToMe = { addDebt(true) },
                                onAddIOwe = { addDebt(false) },
                                onAddTxn = { addTxn() },
                                onOpenOwedToMe = { tab = TAB_OWED },
                                onOpenIOwe = { tab = TAB_I_OWE },
                                onOpenTransactions = { tab = TAB_TXNS },
                                onOpenBalance = { openPerson = BALANCE },
                                onOpenSettings = { openPerson = SETTINGS },
                                onFeedClick = ::openFeed,
                                simple = simple,
                                onBook = vm::setBook,
                                onSearch = { openPerson = SEARCH },
                            )
                        }
                    }
                    BottomBar(tab, simple, Modifier.align(Alignment.BottomCenter)) { tab = it }
                }
            } else {
                val list = if (openTheyOweMe) state?.owedToMe else state?.iOwe
                val p = list?.firstOrNull { it.person.id == personId }
                if (p == null) {
                    // Deleted, or its last entry moved away: go back once data has loaded.
                    if (state != null) LaunchedEffect(personId) { closePerson() }
                } else {
                    PersonScreen(
                        p = p,
                        onBack = ::closePerson,
                        onAdd = { addDebt(openTheyOweMe, personId) },
                        onPayment = { payEditId = -1L; payDebtId = it.debt.id },
                        onSettle = { vm.settle(listOf(it.debt.id)); haptics.success(); celebrate++ },
                        onEditDebt = { debtEditId = it.debt.id; debtPreset = personId; debtSheet = true },
                        onDeleteDebt = vm::deleteDebt,
                        onEditPayment = { d, pay -> payDebtId = d.debt.id; payEditId = pay.id },
                        onDeletePayment = vm::deletePayment,
                        onDeletePerson = { closePerson(); vm.deletePerson(p.person) },
                        onRename = { vm.renamePerson(p.person, it) },
                        stats = remember(state?.debts, state?.payments, personId) {
                            state?.let { app.owed.data.personStats(personId, it.debts, it.payments, it.today) }
                        },
                        onOffset = { cur -> vm.offset(personId, cur) },
                    )
                }
            }
                    }
        }
        }

        SuccessCheck(celebrate, Modifier.align(Alignment.Center))
        UndoBar(
            message = undo?.let { stringResource(it.message) },
            onUndo = { haptics.tick(); vm.performUndo() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (openPerson == -1L) 72.dp + navInset + 8.dp else navInset + 16.dp),
        )
    }

    // ---- sheets & dialogs
    restoreUri?.let { uri ->
        var pw by remember(uri, restoreWrong) { mutableStateOf("") }
        IosAlert(
            title = stringResource(R.string.restore_password_title),
            message = stringResource(if (restoreWrong) R.string.wrong_password else R.string.restore_password_msg),
            confirmText = stringResource(R.string.restore),
            confirmEnabled = pw.isNotEmpty(),
            onConfirm = { val chars = pw.toCharArray(); pw = ""; restoreUri = null; restore(uri, chars) },
            onDismiss = { restoreUri = null },
        ) {
            AlertField(
                pw, { pw = it }, stringResource(R.string.password),
                KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                password = true,
            )
        }
    }

    val s = state
    if (debtSheet && s != null) {
        val allDebts = s.owedToMe.flatMap { it.debts } + s.iOwe.flatMap { it.debts }
        val editing = allDebts.firstOrNull { it.debt.id == debtEditId }
        DebtSheet(
            people = s.people,
            preset = s.people.firstOrNull { it.id == debtPreset },
            initialTheyOweMe = debtTheyOweMe,
            editing = editing,
            onDismiss = { debtSheet = false },
            onSave = { name, pid, debt, receipt, dropReceipt ->
                if (editing != null) {
                    vm.updateDebt(debt, ::checked)
                    if (receipt != null || dropReceipt) vm.setDebtReceipt(debt.id, receipt)
                } else vm.addDebt(name, pid, debt, receipt)
                debtSheet = false
            },
            knownTags = s.tags,
            history = s.debts.filter { it.id != editing?.debt?.id }.map { it.amountCents },
        )
    }

    if (payDebtId != -1L && s != null) {
        val d = (s.owedToMe.flatMap { it.debts } + s.iOwe.flatMap { it.debts }).firstOrNull { it.debt.id == payDebtId }
        if (d != null) {
            val editing = d.payments.firstOrNull { it.id == payEditId }
            val name = s.people.firstOrNull { it.id == d.debt.personId }?.name.orEmpty()
            PaymentSheet(d, name, editing, onDismiss = { payDebtId = -1L; payEditId = -1L }) { cents, note ->
                if (editing != null) vm.updatePayment(editing.copy(amountCents = cents, note = note), ::checked)
                else vm.addPayment(d.debt.id, cents, note, ::checked)
                if (editing == null && cents == d.remaining) celebrate++
                payDebtId = -1L; payEditId = -1L
            }
        }
    }


    if (groupSheet && s != null) {
        val me = stringResource(R.string.group_you)
        CreateGroupSheet(
            knownNames = s.people.sortedByDescending { it.id }.map { it.name },
            onDismiss = { groupSheet = false },
        ) { name, cur, others ->
            groupSheet = false
            vm.createGroup(name, cur, me, others) { id -> openPerson = groupRoute(id) }
        }
    }

    if (expenseGroup != -1L && s != null) {
        val g = s.groups.firstOrNull { it.group.id == expenseGroup }
        if (g != null) {
            GroupExpenseSheet(
                g = g,
                editing = g.expenses.firstOrNull { it.id == expenseEdit },
                people = s.people,
                onDismiss = { expenseGroup = -1L },
                onSave = { e, shares, payers, receipt, dropReceipt ->
                    vm.saveGroupExpense(e, shares, payers, receipt, dropReceipt); expenseGroup = -1L
                },
                onDelete = { e -> vm.deleteGroupExpense(g, e); expenseGroup = -1L },
            )
        } else LaunchedEffect(Unit) { expenseGroup = -1L }
    }

    if (expenseView != -1L && s != null) {
        val g = s.groups.firstOrNull { gr -> gr.expenses.any { it.id == expenseView } }
        val e = g?.expenses?.firstOrNull { it.id == expenseView }
        if (g != null && e != null) {
            ExpenseDetailSheet(
                g = g,
                e = e,
                people = s.people,
                onDismiss = { expenseView = -1L },
                onEdit = { expenseView = -1L; expenseEdit = e.id; expenseGroup = g.group.id },
                onDelete = { expenseView = -1L; vm.deleteGroupExpense(g, e) },
                onReceipt = { bytes -> vm.setReceipt(e.id, bytes) },
            )
        } else LaunchedEffect(Unit) { expenseView = -1L }
    }

    if (txnSheet && s != null) {
        TxnSheet(
            editing = s.txns.firstOrNull { it.id == txnEditId },
            initialIncome = txnIncome,
            customIncome = s.customIncome,
            customExpense = s.customExpense,
            onDismiss = { txnSheet = false },
            onSave = { t, receipt, dropReceipt -> vm.saveTxn(t, receipt, dropReceipt); txnSheet = false },
            knownTags = s.tags,
            history = s.txns.filter { it.id != txnEditId }.map { it.amountCents },
            onDelete = { vm.deleteTxn(it); txnSheet = false },
        )
    }
    }
}

/** iOS-style tab bar. */
@Composable
private fun BottomBar(selected: Int, simple: Boolean, modifier: Modifier, onSelect: (Int) -> Unit) {
    val c = Owed.colors
    // Simple mode: Home, Owed to me, I owe and Income/Expenses (no Groups)
    val items: List<Pair<ImageVector, Int>> = listOf(
        HomeIcon to R.string.tab_overview,
        ArrowInIcon to R.string.tab_owed_to_me,
        ArrowOutIcon to R.string.tab_i_owe,
        SwapIcon to R.string.tab_transactions,
        GroupIcon to R.string.tab_groups,
    ).let { if (simple) it.take(4) else it }
    Column(modifier.fillMaxWidth().background(c.bar)) {
        RowSeparator(startIndent = 0.dp)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp)) {
            items.forEachIndexed { i, (icon, label) ->
                val tint by animateColorAsState(if (i == selected) c.blue else c.gray, tween(220), label = "tab")
                // a small spring when a tab becomes selected (not on first show)
                val pop = remember { Animatable(1f) }
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(selected) {
                    if (shown && i == selected) {
                        pop.snapTo(0.8f)
                        pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
                    }
                    shown = true
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { onSelect(i) }
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
                    Text(
                        stringResource(label),
                        color = tint,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp),
                    )
                    // pen underline: writes itself under the chosen tab
                    PenUnderline(i == selected, c.blue, Modifier.padding(top = 1.dp))
                }
            }
        }
    }
}
