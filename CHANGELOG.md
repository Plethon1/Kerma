# Changelog

## 2.6.0 (versionCode 16)
- **Groups** (new tab): split bills with friends. Tap who paid (one person, or two or more who split it equally or by
  their own amounts) and split it equally, by exact amounts or by shares; Kerma shows each person's balance and the fewest
  payments that clear them all. Tap an expense to see who paid and who shares it; record a payment with one tap,
  share a plain-text summary, add or remove people. Amounts are whole cents and every split adds up exactly.
- Groups can have a picture, members show the photo of the Kerma person with the same name, and each expense can
  keep a **receipt photo** (camera or gallery; stored only in the app, included in backups).
- Settings moved to the gear button on the Overview.
- **Per-person stats** on each person: overall balance both ways, all-time lent and borrowed, repaid amounts, how
  many days they usually take, on-time count, longest delay, last activity and a small step chart.
- **Settle by offsetting**: when you owe each other in the same currency, cancel the smaller side on both sides
  (no money moves; it can be undone).
- **Photos for people**: take one, pick one from the gallery (Android photo picker) or use the contact's photo,
  then crop it. Stored only in the app's private storage, included in backups, removed by Erase all data.
  No new permission: the camera app and the photo picker hand over just the one picture.
- **Share a statement**: a clean picture of what is open with someone, made on the phone.
- **Reminders per debt**: each debt can follow Settings, be silent, or remind on the day, 1, 3 or 7 days before
  (then on the day and when late). "Remind me until paid" repeats daily, weekly or monthly after the deadline.
  If you pick a reminder while reminders are off, the entry says so and turns them on with one tap.
- **Reminder sound**: Kerma's coin chime (new default), the phone's own sound, or silent; it plays once when chosen.
- Softer, shorter sounds when you add a debt or get money back.
- **Repeating debts** (weekly, monthly, yearly): the next one appears on its date, never earlier.
- New entries count as cash from / into your balance by default, and that switch is always in view.
- New **gold coin icon** with an embossed K (also in the app, the lock screen and the themed icon).
  Tap the coin on the Overview.
- Deeper 3D look: grey midtones in dark mode, soft green ones in light mode, with a bevelled edge on every card.
- Small animations: letters that roll on buttons, check boxes that fill up, a line that traces the field you type in,
  a pen stroke under the chosen tab, amounts whose digits rise as you type, share icons that fly off like a sent
  message, arrows that nudge, a sliding selector, + turning into ×, a drawn check when saving or settling, and the
  person's photo flying between the list and their page.
- **Simple or Business**: pick how Kerma looks on the first start. You can use both: switch any time in Settings,
  and everything you entered stays.
  Simple has bigger text and buttons, four tabs (Overview, Who owes me, I owe,
  Income/Expenses), plain words, a colour legend
  (green = money coming to you, red = money you owe), a plain keypad and one-time tips. Business shows everything.
- **Help** in Settings: short answers to the common questions, offline. Tips can be shown again.
- **Reminder messages** in three tones: friendly, polite or firm. They never include bank or payment details.
- **Personal and Business books**: two separate sets of people, money and opening balance; switch at the top of the Overview.
- **Cash-flow forecast** (Business): your balance 30, 60 or 90 days ahead, from today's balance plus scheduled and
  repeating income and bills and debts with a deadline, with the lowest point marked. Nothing is guessed.
- **Budgets** per category for the month, with a notice at 80 % and at 100 %.
- **Tags or projects** on any debt or income/expense, and a **search** across people, debts, money, groups and tags.
- **Export**: a CSV for your accountant (Settings) and a statement as PDF next to the picture.
- **Receipts on any entry**: debts and income/expenses can keep a receipt photo too (stored in the app, included in backups).
- **Home-screen widget**: what you are owed and what you owe, with quick add buttons. Amounts are hidden while the
  passcode lock is on. **App-icon shortcuts** for the same quick adds.
- **Calculator in the keypad**: type 45+12,5-3 and Kerma saves the total.
- **Unusual amount check**: if an amount is far above what you usually enter, Kerma asks before saving.
- **Groups now feed your lists**: money you owe or are owed in a group shows under "From groups" in Who owes me /
  I owe and counts in those totals and in your balance. One tap moves it into your list as a debt named after the
  group (no double counting; deleting either side removes both, with undo).
- Groups: record a **partial payment**, send each person a reminder with just their amount, share a who-pays-whom
  picture, **archive** settled groups, split presets (everyone / just me and…) and a **tip** helper (+5/10/15 %).
- **New first start**: a short cinematic intro about privacy and open source (swipe through three cards that turn
  in 3D around a rendered gold coin, over backgrounds made with Higgsfield), then language, starting amount and Simple or Business. It can be replayed in Settings.
- Database version 6 (books, tags, archived groups, links between group payments and debts); older data upgrades
  in place, nothing is lost. Backups now also carry receipts, books and tags.

## 2.5.5 (versionCode 15)
- New, optional **Contacts** (Settings → Contacts, off by default). When on, adding someone suggests matching names
  from your contacts as you type, and a contacts button opens the contacts list. Only the name you choose is saved,
  exactly as if you had typed it; numbers, emails and photos are never read, nothing is copied or sent anywhere.
  If the name matches someone already in Kerma, that person is used (no duplicates).
- Switching Contacts off stops all reading at once and, on Android 13+, hands the permission back to Android.
  "Erase all data" does the same.
- New permission `READ_CONTACTS`, asked only when you switch Contacts on. The privacy text says so.

## 2.5.4 (versionCode 14)
- Overview: the four tiles sit two by two again, each pair the same height (2.5.3 stretched one tile per row).
- One surface for everything: cards, tiles, round buttons and keypad keys share the same tone, rim and soft shadow,
  and the whole surface presses in when tapped.
- Balance card: the logo is now a quiet white K, like the one printed on a bank card.
- New icon set drawn in one style (home, settings, add, share, edit, delete, back), matching the arrows.
- Pushed screens get a round back button; on a person, share · edit · delete sit together in one capsule.
- New entry: Repeat is now a row with a pop-up menu next to Date, so no option is cut off.
- Pop-up menus (sort, currency, repeat) are rounded and use the ⌃⌄ sign.
- Spending and income bars look the same everywhere; the share in % shows only when there is more than one category,
  so long category names have room.
- Balance chart: a smooth line that never overshoots the real values, with a dot for today.
- The bar that appears when you scroll keeps the + button aligned with the page margin.

## 2.5.3 (versionCode 13)
- One soft look everywhere: every card has the balance card's gentle grey tone (lighter at the top, hairline rim);
  the cards that lead a screen get its soft light too. In light mode cards float on a very soft shadow.
- Touch feedback: a soft glow blooms from your finger and buttons and cards press in slightly (no Material ripples).
- Tab bar: tapped tabs glow, the selected icon springs.
- Overview: the quick actions are Apple-style tiles (icon + short label), so no label is cut off;
  the balance card no longer has empty space at the bottom.

## 2.5.2 (versionCode 12)
- New Apple-style logo: one clean, rounded K on Kerma green. Same name, same app.
- Passcode: choose 6 digits, 4 digits or letters right under the title; passphrases up to 32 characters.
- After 3 wrong tries the lock waits 2 minutes, and it shows how many tries are left.
- The "Encrypt data on this phone" option is gone (with the SQLCipher library): the app is back to about 3.5 MB.
  A file encrypted by the 2.5.0–2.5.1 test builds is detected and can be erased for a clean start.

## 2.5.1 (versionCode 11)
- Passcode can now also be a **passphrase** typed with the keyboard (letters, numbers, spaces, symbols; up to 128 characters),
  besides a 6 or 4-digit PIN.
- No "Forgot passcode?" any more: choosing a passcode now says plainly that it can't be recovered and only a backup brings data back.
- Encryption is its own switch, clearly separate from the lock. Switching it now uses SQLCipher's documented export,
  with a row-by-row copy as fallback; if both fail, the message shows the technical reason.
- Red dot on people, debts and the Overview tiles when money lent or borrowed is past its deadline.

## 2.5.0 (versionCode 10)
- Optional **passcode lock** (4 or 6 digits) with fingerprint unlock, "ask for the passcode" immediately / after 1 / after 5 minutes,
  slowed-down retries, blank app-switcher card and neutral notifications while locked.
- Optional **encryption of the data on the phone** (SQLCipher, key kept in the phone's secure hardware).
- **Password-protected backups** (AES-256-GCM). Restoring asks for the password only when the file needs one.
- **Erase all data** in Settings, with a double confirmation.

## 2.4.1 (versionCode 9)
- Transactions: money you lend, borrow or get paid back now has its own "Lending this month" section, apart from
  income and spending, with a clear "not an expense / not income" note and the real change in your balance.
  "Show these entries" jumps to the lending entries of that month.

## 2.4.0 (versionCode 8)
- Tap **Available balance** for a Balance screen: a chart you can scrub (1M · 3M · 1Y · All), how the balance changed
  (starting balance ± income, expenses, lending and repayments = today), income and spending by category,
  what is still open with people, upcoming entries and the full history by day.
- Reminders: on the day, 1, 3 or 7 days before (any combination), with separate switches for debt deadlines,
  scheduled and repeating payments, and late payments.
- Coin sounds for money in, money out, lending and repayments. Any reminder time. Optional silence when the phone is on vibrate.
- New permanent app ID `io.github.plethon1.kerma` for publishing. Test builds install separately as "Kerma Dev".

## 2.3
- New name and logo: Kerma.
- Optional daily reminders (off by default), with a "Send reminder" button.
- Repeating income and expenses (weekly, monthly, yearly); "every 31st" stays on the last day of shorter months.
- Home currency with 24 currencies, and a welcome screen that starts with choosing a language.

## 2.2
- Future-dated income and expenses stay "scheduled" until their date.
- Type your own categories; spending-by-category bars; transactions grouped by day.
- Wallet-style balance card, sounds and haptics, 14 languages.

## 2.1
- Quick add with a built-in keypad and quick amounts, swipe to settle or delete, undo, share a reminder.

## 2.0
- Income, expenses and a full ledger next to who-owes-me, kept in whole cents. Backup and restore to a file.

## 1.0
- First version: who owes me, in English and Greek.
