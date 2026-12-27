package app.owed.ui

import android.net.Uri
import app.owed.Contacts
import app.owed.applyWindowPrivacy
import app.owed.security.Erase
import app.owed.security.Passcode
import app.owed.security.RestartActivity
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import app.owed.OwedApp
import app.owed.R
import app.owed.Reminders
import app.owed.Sound
import app.owed.Sounds
import app.owed.ui.theme.Owed
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency

/** 0 = follow system, 1 = light, 2 = dark */
@Composable
fun SettingsScreen(
    openingCents: Long,
    mainCurrency: String,
    themeMode: Int,
    contentPadding: PaddingValues,
    onTheme: (Int) -> Unit,
    onOpening: (Long) -> Unit,
    onCurrency: (String) -> Unit,
    onExport: (password: CharArray?) -> Unit,
    onImport: () -> Unit,
    onBack: (() -> Unit)? = null,
    mode: Int = app.owed.UiPrefs.MODE_BUSINESS,
    onMode: (Int) -> Unit = {},
    onExportCsv: () -> Unit = {},
    onHelp: () -> Unit = {},
    onReplayIntro: () -> Unit = {},
) {
    val c = Owed.colors
    val ctx = LocalContext.current
    val listState = rememberLazyListState()
    val locale = currentLocale()
    var confirmImport by remember { mutableStateOf(false) }
    var editOpening by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var showLanguages by remember { mutableStateOf(false) }
    val currentLang = remember { AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag().orEmpty() }
    val prefs = remember { ctx.getSharedPreferences(Sounds.PREFS, Context.MODE_PRIVATE) }
    val sounds = remember { (ctx.applicationContext as OwedApp).sounds }
    var soundsOn by remember { mutableStateOf(sounds.enabled) }
    var hapticsOn by remember { mutableStateOf(prefs.getBoolean(Sounds.KEY_HAPTICS, true)) }
    var remindersOn by remember { mutableStateOf(Reminders.isOn(ctx) && !Reminders.needsPermission(ctx)) }
    var reminderHour by remember { mutableIntStateOf(Reminders.hour(ctx)) }
    var reminderMinute by remember { mutableIntStateOf(Reminders.minute(ctx)) }
    var pickTime by remember { mutableStateOf(false) }
    var remOptions by remember { mutableStateOf(Reminders.options(ctx)) }
    var remSound by remember { mutableIntStateOf(Reminders.sound(ctx)) }
    var soundMenu by remember { mutableStateOf(false) }
    fun saveOptions(o: app.owed.data.ReminderOptions) { remOptions = o; Reminders.setOptions(ctx, o) }
    var respectSilent by remember { mutableStateOf(sounds.respectSilent) }
    var blocked by remember { mutableStateOf(false) }
    // Privacy & security
    val activity = ctx as? android.app.Activity
    var lockOn by remember { mutableStateOf(Passcode.isOn(ctx)) }
    var bioOn by remember { mutableStateOf(Passcode.biometricOn(ctx)) }
    val bioAvailable = remember { Passcode.biometricAvailable(ctx) }
    var lockAfter by remember { mutableIntStateOf(Passcode.lockAfter(ctx)) }
    var passcodeFlow by remember { mutableStateOf<PasscodeMode?>(null) }
    var askExport by remember { mutableStateOf(false) }
    // Optional contacts (off by default)
    var contactsOn by remember { mutableStateOf(Contacts.isOn(ctx)) }
    var contactsBlocked by remember { mutableStateOf(false) }
    var eraseStep by remember { mutableIntStateOf(0) }
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }

    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Contacts.setOn(ctx, granted)
        contactsOn = granted
        // asked before and refused for good: only Android settings can allow it now
        contactsBlocked = !granted && activity?.shouldShowRequestPermissionRationale(Contacts.PERMISSION) == false
    }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        remindersOn = granted
        blocked = !granted
        Reminders.setOn(ctx, granted)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            state = listState,
            contentPadding = contentPadding,
        ) {
            item {
                LargeTitle(
                    stringResource(R.string.tab_settings),
                    leading = onBack?.let { back -> { CircleIconButton(BackIcon, stringResource(R.string.back), back, iconSize = 18.dp) } },
                )
            }

            // Simple (big and essential) or Business (everything)
            item {
                SectionHeader(stringResource(R.string.mode_title))
                SegmentedControl(
                    options = listOf(stringResource(R.string.mode_simple), stringResource(R.string.mode_business)),
                    selected = mode,
                    onSelect = onMode,
                )
                SectionFooter(stringResource(if (mode == app.owed.UiPrefs.MODE_SIMPLE) R.string.mode_simple_desc else R.string.mode_business_desc))
            }

            // help, the intro again, the tips again
            item {
                SectionHeader(stringResource(R.string.help_section))
                GroupedCard {
                    ListRow(stringResource(R.string.help_title), onClick = onHelp) { Chevron(c.tertiary) }
                    RowSeparator()
                    ListRow(stringResource(R.string.replay_intro), onClick = onReplayIntro) { Chevron(c.tertiary) }
                    RowSeparator()
                    ListRow(stringResource(R.string.show_tips_again), onClick = {
                        app.owed.UiPrefs.resetTips(ctx)
                        android.widget.Toast.makeText(ctx, R.string.tips_back, android.widget.Toast.LENGTH_SHORT).show()
                    }, color = c.blue)
                }
            }

            item {
                SectionHeader(stringResource(R.string.money))
                GroupedCard {
                    Box {
                        ListRow(stringResource(R.string.main_currency), onClick = { pickCurrency = true }) {
                            Text(
                                mainCurrency + " · " + (runCatching { Currency.getInstance(mainCurrency).getSymbol(locale) }.getOrNull() ?: ""),
                                color = c.blue,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        CurrencyMenu(pickCurrency, mainCurrency, onDismiss = { pickCurrency = false }) {
                            onCurrency(it); pickCurrency = false
                        }
                    }
                    RowSeparator()
                    ListRow(stringResource(R.string.opening_balance), onClick = { editOpening = true }) {
                        Text(money(openingCents, mainCurrency), color = c.blue, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                SectionFooter(stringResource(R.string.opening_balance_hint))
            }

            // ---- Optional reminders (off by default)
            item {
                SectionHeader(stringResource(R.string.notifications))
                GroupedCard {
                    SwitchRow(stringResource(R.string.reminders), remindersOn) { want ->
                        if (want && Reminders.needsPermission(ctx) && Build.VERSION.SDK_INT >= 33) {
                            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            remindersOn = want
                            blocked = want && Reminders.blocked(ctx)
                            Reminders.setOn(ctx, want)
                        }
                    }
                    if (remindersOn) {
                        RowSeparator()
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(stringResource(R.string.reminder_time), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val fmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                                val presets = listOf(8, 9, 12, 18, 20)
                                val isPreset = reminderMinute == 0 && reminderHour in presets
                                presets.forEach { h ->
                                    Chip(LocalTime.of(h, 0).format(fmt), selected = isPreset && reminderHour == h) {
                                        reminderHour = h
                                        reminderMinute = 0
                                        Reminders.setTime(ctx, h, 0)
                                    }
                                }
                                // Any time: shows the chosen time when it isn't one of the presets
                                Chip(
                                    if (isPreset) stringResource(R.string.reminder_time_custom)
                                    else "🕐 " + LocalTime.of(reminderHour, reminderMinute).format(fmt),
                                    selected = !isPreset,
                                ) { pickTime = true }
                            }
                        }
                    }
                    if (remindersOn) {
                        // the reminder's sound: Kerma's coin, the phone's own, or none (plays once when chosen)
                        RowSeparator()
                        val soundLabels = listOf(R.string.sound_coin, R.string.sound_phone, R.string.sound_silent)
                        ListRow(stringResource(R.string.reminder_sound), onClick = { soundMenu = true }) {
                            Box {
                                PopUpLabel(stringResource(soundLabels[remSound.coerceIn(0, 2)]))
                                IosMenu(expanded = soundMenu, onDismiss = { soundMenu = false }) {
                                    soundLabels.forEachIndexed { i, label ->
                                        MenuChoice(stringResource(label), selected = remSound == i) {
                                            remSound = i; soundMenu = false
                                            Reminders.setSound(ctx, i)
                                            Reminders.preview(ctx)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (remindersOn) {
                        RowSeparator()
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(stringResource(R.string.remind_me), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(0 to R.string.lead_0, 1 to R.string.lead_1, 3 to R.string.lead_3, 7 to R.string.lead_7)
                                    .forEach { (d, label) ->
                                        val on = d in remOptions.leadDays
                                        Chip(stringResource(label), selected = on) {
                                            val next = if (on) remOptions.leadDays - d else remOptions.leadDays + d
                                            if (next.isNotEmpty()) saveOptions(remOptions.copy(leadDays = next))
                                        }
                                    }
                            }
                        }
                        RowSeparator()
                        SwitchRow(stringResource(R.string.rem_deadlines), remOptions.deadlines) { saveOptions(remOptions.copy(deadlines = it)) }
                        RowSeparator()
                        SwitchRow(stringResource(R.string.rem_money), remOptions.scheduledMoney) { saveOptions(remOptions.copy(scheduledMoney = it)) }
                        RowSeparator()
                        SwitchRow(stringResource(R.string.rem_late), remOptions.latePayments) { saveOptions(remOptions.copy(latePayments = it)) }
                    }
                    if (remindersOn && !blocked) {
                        RowSeparator()
                        ListRow(stringResource(R.string.send_test_reminder), color = c.blue, onClick = {
                            Reminders.sendTest(ctx)
                        })
                    }
                    if (blocked) {
                        RowSeparator()
                        ListRow(stringResource(R.string.open_notification_settings), color = c.blue, onClick = {
                            app.owed.security.AppLock.expectReturn()
                            ctx.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        })
                    }
                }
                SectionFooter(stringResource(if (blocked) R.string.notifications_blocked else R.string.reminders_hint))
                if (remindersOn && !blocked) SectionFooter(stringResource(R.string.reminders_per_debt_hint))
            }

            item {
                SectionHeader(stringResource(R.string.feedback))
                GroupedCard {
                    SwitchRow(stringResource(R.string.sounds), soundsOn) {
                        soundsOn = it
                        sounds.enabled = it
                        if (it) sounds.preview(Sound.INCOME)
                    }
                    if (soundsOn) {
                        RowSeparator()
                        SwitchRow(stringResource(R.string.sounds_respect_silent), respectSilent) {
                            respectSilent = it
                            sounds.respectSilent = it
                        }
                    }
                    RowSeparator()
                    ListRow(stringResource(R.string.test_sound), color = c.blue, onClick = { sounds.preview(Sound.SUCCESS) })
                    RowSeparator()
                    SwitchRow(stringResource(R.string.haptics), hapticsOn) {
                        hapticsOn = it
                        prefs.edit().putBoolean(Sounds.KEY_HAPTICS, it).apply()
                    }
                }
                SectionFooter(
                    stringResource(
                        when {
                            !soundsOn -> R.string.sounds_hint
                            respectSilent && sounds.phoneIsQuiet -> R.string.sounds_paused_silent
                            sounds.mediaMuted -> R.string.sounds_media_muted
                            else -> R.string.sounds_hint
                        }
                    )
                )
            }

            item {
                SectionHeader(stringResource(R.string.appearance))
                GroupedCard {
                    val options = listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark)
                    options.forEachIndexed { i, label ->
                        ListRow(stringResource(label), onClick = { onTheme(i) }) {
                            if (themeMode == i) Icon(Icons.Default.Check, null, tint = c.blue)
                        }
                        if (i < options.lastIndex) RowSeparator()
                    }
                }
            }

            item {
                SectionHeader(stringResource(R.string.language))
                GroupedCard {
                    val name = LANGUAGES.firstOrNull { it.first == currentLang }?.second
                        ?: stringResource(R.string.lang_system)
                    ListRow(stringResource(R.string.language), onClick = { showLanguages = !showLanguages }) {
                        Text(name, color = c.secondary, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (showLanguages) {
                        RowSeparator()
                        (listOf("" to stringResource(R.string.lang_system)) + LANGUAGES).forEachIndexed { i, (tag, label) ->
                            if (i > 0) RowSeparator()
                            ListRow(label, onClick = {
                                AppCompatDelegate.setApplicationLocales(
                                    if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                                    else LocaleListCompat.forLanguageTags(tag)
                                )
                            }) {
                                if (currentLang == tag) Icon(Icons.Default.Check, null, tint = c.blue)
                            }
                        }
                    }
                }
            }

            // ---- Optional contacts (off by default): names only, read on this phone
            item {
                SectionHeader(stringResource(R.string.contacts_title))
                GroupedCard {
                    SwitchRow(stringResource(R.string.contacts_use), contactsOn) { want ->
                        if (!want) {
                            Contacts.setOn(ctx, false)
                            contactsOn = false
                        } else if (Contacts.granted(ctx)) {
                            Contacts.setOn(ctx, true)
                            contactsOn = true
                            contactsBlocked = false
                        } else {
                            askContacts.launch(Contacts.PERMISSION)
                        }
                    }
                    if (contactsBlocked) {
                        RowSeparator()
                        ListRow(stringResource(R.string.open_app_settings), color = c.blue, onClick = {
                            app.owed.security.AppLock.expectReturn()
                            ctx.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        })
                    }
                }
                SectionFooter(
                    if (contactsBlocked) stringResource(R.string.contacts_blocked)
                    else stringResource(R.string.contacts_footer) +
                        (if (Build.VERSION.SDK_INT >= 33) " " + stringResource(R.string.contacts_off_revokes) else "")
                )
            }

            item {
                SectionHeader(stringResource(R.string.security_title))
                GroupedCard {
                    SwitchRow(stringResource(R.string.passcode_lock), lockOn) { on ->
                        passcodeFlow = if (on) PasscodeMode.SET else PasscodeMode.TURN_OFF
                    }
                    if (lockOn) {
                        RowSeparator()
                        ListRow(stringResource(R.string.change_passcode), onClick = { passcodeFlow = PasscodeMode.CHANGE }, color = c.blue)
                        if (bioAvailable) {
                            RowSeparator()
                            SwitchRow(stringResource(R.string.unlock_biometric), bioOn) {
                                bioOn = it
                                Passcode.setBiometric(ctx, it)
                            }
                        }
                        RowSeparator()
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(stringResource(R.string.lock_after), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(10.dp))
                            val choices = listOf(0, 60, 300)
                            SegmentedControl(
                                options = listOf(
                                    stringResource(R.string.lock_now),
                                    stringResource(R.string.lock_1m),
                                    stringResource(R.string.lock_5m),
                                ),
                                selected = choices.indexOf(lockAfter).coerceAtLeast(0),
                                onSelect = { i ->
                                    lockAfter = choices[i]
                                    Passcode.setLockAfter(ctx, choices[i])
                                },
                                compact = true,
                            )
                        }
                    }
                }
                SectionFooter(stringResource(R.string.lock_footer))
            }

            item {
                SectionHeader(stringResource(R.string.backup))
                GroupedCard {
                    ListRow(stringResource(R.string.export_backup), onClick = { askExport = true }, color = c.blue)
                    RowSeparator()
                    ListRow(stringResource(R.string.import_backup), onClick = { confirmImport = true }, color = c.blue)
                    if (mode == app.owed.UiPrefs.MODE_BUSINESS) {
                        RowSeparator()
                        ListRow(stringResource(R.string.export_csv), onClick = onExportCsv, color = c.blue)
                    }
                }
                SectionFooter(stringResource(R.string.backup_hint))
                if (mode == app.owed.UiPrefs.MODE_BUSINESS) SectionFooter(stringResource(R.string.export_csv_hint))
            }

            item {
                Spacer(Modifier.height(24.dp))
                GroupedCard {
                    ListRow(stringResource(R.string.erase_all), onClick = { eraseStep = 1 }, color = c.red)
                }
                SectionFooter(stringResource(R.string.erase_footer))
            }

            item {
                SectionHeader(stringResource(R.string.privacy_title))
                GroupedCard {
                    Text(
                        stringResource(R.string.privacy_body),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            // Brand footer
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    KermaMark(44.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.app_name) + " " + version, style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.tagline),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.secondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        CollapsingTitleBar(stringResource(R.string.tab_settings), listState)
    }

    if (pickTime) {
        ReminderTimeDialog(reminderHour, reminderMinute, onDismiss = { pickTime = false }) { h, m ->
            reminderHour = h
            reminderMinute = m
            Reminders.setTime(ctx, h, m)
            pickTime = false
        }
    }

    if (editOpening) {
        OpeningDialog(openingCents, onDismiss = { editOpening = false }, onSave = onOpening)
    }

    passcodeFlow?.let { mode ->
        PasscodeFlow(
            mode = mode,
            onCancel = { passcodeFlow = null },
            onDone = {
                passcodeFlow = null
                lockOn = Passcode.isOn(ctx)
                bioOn = Passcode.biometricOn(ctx)
                activity?.applyWindowPrivacy()
            },
        )
    }

    if (askExport) {
        var pw by remember { mutableStateOf("") }
        var pw2 by remember { mutableStateOf("") }
        val match = pw == pw2
        IosAlert(
            title = stringResource(R.string.backup_password_title),
            message = stringResource(
                when {
                    pw.isNotEmpty() && pw2.isNotEmpty() && !match -> R.string.passwords_differ
                    else -> R.string.backup_password_msg
                }
            ),
            confirmText = stringResource(if (pw.isEmpty() && pw2.isEmpty()) R.string.export_plain else R.string.export_protected),
            confirmEnabled = match,
            wide = true,
            onConfirm = {
                askExport = false
                onExport(if (pw.isEmpty()) null else pw.toCharArray())
            },
            onDismiss = { askExport = false },
        ) {
            val keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
            AlertField(pw, { pw = it }, stringResource(R.string.password), keyboard, password = true)
            AlertField(pw2, { pw2 = it }, stringResource(R.string.repeat_password), keyboard, password = true)
        }
    }

    when (eraseStep) {
        1 -> IosAlert(
            title = stringResource(R.string.erase_title),
            message = stringResource(R.string.erase_msg),
            confirmText = stringResource(R.string.erase_next),
            destructive = true,
            onConfirm = { eraseStep = 2 },
            onDismiss = { eraseStep = 0 },
        )
        2 -> IosAlert(
            title = stringResource(R.string.erase_confirm_title),
            message = stringResource(R.string.erase_confirm_msg),
            confirmText = stringResource(R.string.erase_go),
            destructive = true,
            onConfirm = {
                eraseStep = 0
                Erase.everything(ctx)
                RestartActivity.restart(ctx)
            },
            onDismiss = { eraseStep = 0 },
        )
    }

    if (confirmImport) {
        IosAlert(
            title = stringResource(R.string.import_backup),
            message = stringResource(R.string.import_warning),
            confirmText = stringResource(R.string.restore),
            destructive = true,
            onConfirm = { confirmImport = false; onImport() },
            onDismiss = { confirmImport = false },
        )
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IosSwitch(checked, onChange)
    }
}

/** Pick any reminder time (the clock follows the phone's 12/24-hour setting). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val ctx = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = hour,
        initialMinute = minute,
        is24Hour = android.text.format.DateFormat.is24HourFormat(ctx),
    )
    IosAlert(
        title = stringResource(R.string.reminder_time_title),
        message = null,
        confirmText = stringResource(R.string.save),
        onConfirm = { onPick(state.hour, state.minute) },
        onDismiss = onDismiss,
        wide = true,
    ) {
        Spacer(Modifier.height(14.dp))
        TimePicker(state = state)
    }
}
