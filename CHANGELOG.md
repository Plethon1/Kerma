# Changelog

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
