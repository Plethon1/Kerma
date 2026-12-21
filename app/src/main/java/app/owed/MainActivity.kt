package app.owed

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
import app.owed.ui.WelcomeSheet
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
import app.owed.ui.HomeIcon
import app.owed.ui.GearIcon
import app.owed.ui.TransactionsScreen
import app.owed.ui.TxnSheet
import app.owed.ui.theme.Owed
import app.owed.ui.theme.OwedTheme
import java.time.LocalDate

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
private const val TAB_SETTINGS = 4
/** openPerson value for the balance screen (person ids are never negative). */
private const val BALANCE = -2L

@Composable
private fun EconomicsRoot(themeMode: Int, onTheme: (Int) -> Unit, vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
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
    // Transaction sheet
    var txnSheet by rememberSaveable { mutableStateOf(false) }
    var txnEditId by rememberSaveable { mutableLongStateOf(-1L) }
    var txnIncome by rememberSaveable { mutableStateOf(false) }

    // Where "Back" from a person goes: the tabs, or the balance screen they came from
    var personFrom by rememberSaveable { mutableLongStateOf(-1L) }
    fun closePerson() { openPerson = if (openPerson >= 0L) personFrom else -1L; personFrom = -1L }

    BackHandler(enabled = openPerson != -1L || tab != TAB_OVERVIEW) {
        if (openPerson != -1L) closePerson() else tab = TAB_OVERVIEW
    }

    fun toast(res: Int) = Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show()
    fun checked(ok: Boolean) { if (!ok) toast(R.string.error_rejected) }

    fun addDebt(theyOweMe: Boolean, presetId: Long = -1L) {
        debtTheyOweMe = theyOweMe; debtPreset = presetId; debtEditId = -1L; debtSheet = true
    }
    fun addTxn(income: Boolean = false) { txnEditId = -1L; txnIncome = income; txnSheet = true }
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

    CompositionLocalProvider(LocalMainCurrency provides (state?.mainCurrency ?: DEFAULT_CURRENCY)) {
    Box(Modifier.fillMaxSize().background(Owed.colors.bg)) {
        AnimatedContent(
            targetState = openPerson,
            transitionSpec = {
                // iOS-style push / pop: tabs < balance < person
                fun depth(v: Long) = when (v) { -1L -> 0; BALANCE -> 1; else -> 2 }
                if (depth(targetState) > depth(initialState)) {
                    slideInHorizontally { it } togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith slideOutHorizontally { it }
                }
            },
            label = "nav",
        ) { personId ->
            if (personId == BALANCE) {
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
                                )
                            }

                            TAB_TXNS -> TransactionsScreen(state, tabPadding, onAdd = { addTxn() }, onFeedClick = ::openFeed)

                            TAB_SETTINGS -> SettingsScreen(
                                openingCents = state?.openingCents ?: 0L,
                                mainCurrency = state?.mainCurrency ?: DEFAULT_CURRENCY,
                                onCurrency = vm::setMainCurrency,
                                themeMode = themeMode,
                                contentPadding = tabPadding,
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
                                onFeedClick = ::openFeed,
                            )
                        }
                    }
                    BottomBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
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
                    )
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
        ) { name, pid, debt ->
            if (editing != null) vm.updateDebt(debt, ::checked) else vm.addDebt(name, pid, debt)
            debtSheet = false
        }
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

    if (s != null && !welcomed) {
        if (s.people.isNotEmpty() || s.txns.isNotEmpty() || s.openingCents != 0L) {
            LaunchedEffect(Unit) { markWelcomed() } // existing users never see it
        } else {
            WelcomeSheet(
                onDone = { cur, cents -> vm.finishWelcome(cur, cents); haptics.success(); markWelcomed() },
                onSkip = { markWelcomed() },
            )
        }
    }

    if (txnSheet && s != null) {
        TxnSheet(
            editing = s.txns.firstOrNull { it.id == txnEditId },
            initialIncome = txnIncome,
            customIncome = s.customIncome,
            customExpense = s.customExpense,
            onDismiss = { txnSheet = false },
            onSave = { vm.saveTxn(it); txnSheet = false },
            onDelete = { vm.deleteTxn(it); txnSheet = false },
        )
    }
    }
}

/** iOS-style tab bar. */
@Composable
private fun BottomBar(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val c = Owed.colors
    val items: List<Pair<ImageVector, Int>> = listOf(
        HomeIcon to R.string.tab_overview,
        ArrowInIcon to R.string.tab_owed_to_me,
        ArrowOutIcon to R.string.tab_i_owe,
        SwapIcon to R.string.tab_transactions,
        GearIcon to R.string.tab_settings,
    )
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
                }
            }
        }
    }
}
