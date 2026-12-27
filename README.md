# Kerma

**Who owes you, what you owe, and where your money went.**
A private, offline money app for Android. No internet permission, no ads, no analytics, no account.

*Κέρμα* is Greek for "coin". The logo is a coin with a K made of two arrows: money out, money in.

## What it does
- **Simple or Business:** choose on the first start, change any time. You can use both and switch any time. Simple has bigger text and buttons, four tabs
  (including income and expenses),
  plain words, a colour legend, one-time tips and an offline help page. Business shows every tool below.
- **Who owes you / what you owe:** people with any number of debts, partial and full repayments, deadlines, notes and history.
  A red dot marks anything past its deadline.
  Colours show who pays on time and who is late. Swipe to settle, undo anything, and send a friendly, polite or firm reminder through any messaging app.
- **Groups:** split bills with friends (trips, flatmates, dinners) equally, by exact amounts or by shares, with one
  or several payers. Kerma shows everyone's balance and the fewest payments that settle the group. Groups can have a
  picture and each expense a receipt photo. Record partial payments, remind each person of just their amount, share a
  who-pays-whom picture, archive settled groups, and use split presets and a tip helper. What you owe or are owed in
  groups shows in Who owes me / I owe and counts in your totals; one tap turns it into a debt named after the group.
- **People:** a photo for each person (camera, gallery or contact photo, kept on the phone), all-time stats both ways
  (how much, how fast they repay, on time or late), settle by offsetting when you owe each other,
  and a statement picture you can share. Debts can repeat, and "remind me until paid" keeps nudging after the deadline.
- **Income and expenses:** categories (including ones you type yourself), a month view with totals, spending by category,
  monthly budgets per category (a notice at 80 % and 100 %), and receipts and tags on any entry.
- **Personal and Business books:** two separate sets of people, money and starting balance.
- **Forecast:** your balance 30, 60 or 90 days ahead from what is already scheduled; nothing is guessed.
- **Search** across people, debts, money, groups and tags; **CSV export** for an accountant; statements as picture or PDF.
- **Home-screen widget** and **app-icon shortcuts** for quick adds; the widget hides amounts while the passcode lock is on.
- **Keypad calculator** (type 45+12,5-3) and a check that asks before saving an unusually large amount.
- **Scheduled and repeating money:** future-dated entries stay "incoming" or "outgoing" until their day.
  Salary, rent and bills can repeat weekly, monthly or yearly.
- **Balance details:** tap your balance for a chart you can scrub (1M · 3M · 1Y · All), how the balance changed,
  income and spending by category, lending, upcoming entries and the full history.
- **Reminders (off by default):** at the time you choose, on the day, 1, 3 or 7 days before, for debt deadlines,
  scheduled and repeating payments, and late payments. Each debt can have its own reminder or none, and the sound
  can be Kerma's coin chime, the phone's default or silent.
- **Privacy & security (all optional):** passcode lock (6 or 4-digit PIN, or a passphrase with letters, up to 32 characters)
  with fingerprint unlock and auto-lock timing, password-protected backups, and "Erase all data".
- **Contacts (off by default):** turn it on in Settings and, while adding someone, matching names from your contacts
  appear as you type, or pick one from the contacts list. Only the chosen name is saved.
- **Photos and receipts** come through the camera app or Android's photo picker, which hand Kerma only the one picture,
  so no camera or storage permission is needed. They stay in the app's private storage.
- 24 currencies, 14 languages, light and dark mode, coin sounds and haptics (both can be turned off).

## Private by design
- Permissions: `POST_NOTIFICATIONS` (asked only when you turn reminders on), `RECEIVE_BOOT_COMPLETED`
  (re-plans the reminder after a restart), `USE_BIOMETRIC` (optional fingerprint unlock; never shown as a prompt)
  and `READ_CONTACTS` (asked only when you turn Settings → Contacts on). Nothing else, and no internet.
- **Contacts:** only display names are read, on the phone, while you add someone; numbers and emails are never read,
  and nothing from your contacts is copied or kept except the one name you choose (and a contact's photo, only if you
  tap "Use contact photo" on a person). Switching it off stops all reading at once
  and, on Android 13 and later, hands the permission back to Android. On GrapheneOS you can also use Contact Scopes
  to let Kerma see only the contacts you choose.
- **Passcode lock:** stored as HMAC-SHA256 (key in the Android Keystore) over PBKDF2-HMAC-SHA256 (120,000 rounds),
  so it can't be brute-forced off the phone. Every 3 wrong tries in a row, the next try waits 2 minutes.
  There is no reset: a forgotten passcode can only be solved with a backup.
  While the lock is on, notifications show no names or amounts and the app switcher shows a blank card.
- The data itself lives in the app's private storage, protected by Android's own file-based encryption.
- **Backups:** optionally encrypted with a password (AES-256-GCM, PBKDF2-HMAC-SHA256 with 310,000 rounds,
  header authenticated so any change to the file is detected).
- `allowBackup=false`, and the data-extraction rules exclude everything from cloud backup and device transfer.
- Backups go only to a file you pick with the system file picker.
- Only the launcher activity and the home-screen widget are exported. The widget accepts nothing but Android's
  widget update and only draws totals; its quick-add buttons open Kerma, which still asks for the passcode first.

## How the numbers work
All amounts are stored as whole cents per currency. Nothing is ever a float.

```
cash  = starting balance + income − expenses
        + repayments received − repayments made
        − cash lent + cash borrowed          (only debts where money actually changed hands)
net   = cash + owed to me − I owe + incoming − outgoing
```
- Money owed to you is not cash until a repayment is recorded. Repayments are never counted as income.
- Overpaying is blocked in the interface and again inside the database transaction.
- The Balance screen always adds up: starting balance ± every movement in the period = today's balance (unit-tested).

## Languages
English, Ελληνικά, Español, Français, Deutsch, Italiano, Português (Brasil), Русский, Türkçe,
العربية, हिन्दी, 中文（简体）, 日本語, 한국어.

## Build from source
Requirements: JDK 17 and the Android SDK (platform 35, build-tools 35.0.0).

```bash
./gradlew testDebugUnitTest      # unit tests for the money logic
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release-unsigned.apk
./gradlew assembleDebug          # "Kerma Dev": installs next to the real app, with its own data
python3 tools/check_migrations.py  # upgrades a real v1 database and compares it with Room's schema
```
On Debian or Ubuntu, `bash make-apk.sh` installs everything needed, runs the checks and builds the Dev APK.
`bash make-apk.sh release` builds the APK signed with the developer's own key, as published on GitHub Releases.

## Install
- **Obtainium:** add `https://github.com/Plethon1/kerma` and it installs and updates Kerma from GitHub Releases.
- **Directly:** download the APK from [Releases](https://github.com/Plethon1/kerma/releases).

## How Kerma is made
Kerma is designed, directed and tested by Plethon. Most of the code was written with an AI assistant (Claude, by Anthropic).
The intro backgrounds were generated with Higgsfield and the spinning 3D coin was rendered in Blender.
The money logic is covered by automated tests, database upgrades are checked against real databases,
and every release is used on a real phone before it is published.

## License
Copyright (C) 2026 Plethon

Kerma is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the License,
or (at your option) any later version. See [LICENSE](LICENSE).

- Inter typeface: SIL Open Font License 1.1, see [licenses/Inter-OFL.txt](licenses/Inter-OFL.txt).
- Sounds were synthesized for Kerma and are under the same license as the app.
