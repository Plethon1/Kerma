#!/usr/bin/env bash
# Kerma: run the tests, build the APK, and check its permissions.
# Usage:  bash make-apk.sh          -> builds ~/Kerma-Dev.apk
#         bash make-apk.sh share    -> also serves it on your Wi-Fi with a QR code
set -euo pipefail
cd "$(dirname "$0")"

SDK="$HOME/Android/Sdk"
GRADLE_VER=8.9
BT="$SDK/build-tools/35.0.0"
say() { printf '\n\033[1;34m==> %s\033[0m\n' "$1"; }
fail() { printf '\n\033[1;31m!! %s\033[0m\n' "$1"; exit 1; }

# 1. System packages
say "Checking system packages"
sudo apt-get install -y -qq openjdk-21-jdk-headless unzip wget qrencode >/dev/null

# 2. Android SDK
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  say "Installing Android SDK tools (one time)"
  mkdir -p "$SDK/cmdline-tools"
  wget -q --show-progress -O /tmp/cmdtools.zip \
    https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
  unzip -q -o /tmp/cmdtools.zip -d "$SDK/cmdline-tools"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm /tmp/cmdtools.zip
fi
export ANDROID_HOME="$SDK"
if [ ! -d "$SDK/platforms/android-35" ] || [ ! -d "$BT" ]; then
  say "Downloading Android 15 SDK (one time)"
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses >/dev/null || true
  "$SDK/cmdline-tools/latest/bin/sdkmanager" "platform-tools" "platforms;android-35" "build-tools;35.0.0"
fi

# 3. Gradle wrapper
if [ ! -x ./gradlew ]; then
  if [ ! -x "/opt/gradle-$GRADLE_VER/bin/gradle" ]; then
    say "Installing Gradle $GRADLE_VER (one time)"
    wget -q --show-progress -O /tmp/gradle.zip \
      "https://services.gradle.org/distributions/gradle-$GRADLE_VER-bin.zip"
    sudo unzip -q -o /tmp/gradle.zip -d /opt
    rm /tmp/gradle.zip
  fi
  "/opt/gradle-$GRADLE_VER/bin/gradle" wrapper --gradle-version "$GRADLE_VER" -q
fi
echo "sdk.dir=$SDK" > local.properties
# v1 file replaced in v2 (unzipping over an old copy does not delete it)
rm -f app/src/main/java/app/owed/ui/HomeScreen.kt

# 4. Unit tests (accounting, money parsing) then the APK
say "Running unit tests"
./gradlew testDebugUnitTest -q || fail "Unit tests failed. Report: app/build/reports/tests/testDebugUnitTest/index.html"
echo "All unit tests passed."

say "Checking the database upgrade path"
python3 tools/check_migrations.py || fail "Database upgrade check failed."

say "Building the APK"
./gradlew assembleDebug -q
APK=app/build/outputs/apk/debug/app-debug.apk

# 5. Privacy audit of the final merged manifest inside the APK
say "Privacy audit"
"$SDK/cmdline-tools/latest/bin/apkanalyzer" manifest print "$APK" > /tmp/economics-manifest.xml
python3 - /tmp/economics-manifest.xml <<'PY' || fail "The APK requests an unexpected permission."
import sys, xml.etree.ElementTree as ET
A = '{http://schemas.android.com/apk/res/android}'
root = ET.parse(sys.argv[1]).getroot()
perms = [e.get(A + 'name') for e in root.iter()
         if e.tag in ('uses-permission', 'uses-permission-sdk-23', 'permission')]
# Only the two used by the optional reminders (off by default) are allowed.
allowed = {'android.permission.POST_NOTIFICATIONS', 'android.permission.RECEIVE_BOOT_COMPLETED', 'android.permission.USE_BIOMETRIC',
           'android.permission.READ_CONTACTS'}
print('Permissions:      ', ', '.join(perms) if perms else 'NONE')
unexpected = [p for p in perms if p not in allowed]
app = root.find('application')
print('allowBackup:      ', app.get(A + 'allowBackup'))
exported = [f"{e.tag} {e.get(A + 'name')}" for e in app if e.get(A + 'exported') == 'true']
print('Exported:         ', '; '.join(exported) if exported else 'none')
if unexpected: print('UNEXPECTED:       ', ', '.join(unexpected))
sys.exit(1 if unexpected else 0)
PY

VER=$("$BT/aapt2" dump badging "$APK" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
cp "$APK" "$HOME/Kerma-Dev.apk"
say "Done: $HOME/Kerma-Dev.apk  (version $VER)"

# 6. Optional: send to phone over Wi-Fi
if [ "${1:-}" = "share" ]; then
  IP=$(hostname -I | awk '{print $1}')
  URL="http://$IP:8000/Kerma-Dev.apk"
  say "Scan with your phone (same Wi-Fi), or type: $URL"
  qrencode -t ansiutf8 "$URL"
  echo "Press Ctrl+C once the phone has downloaded it."
  cd "$HOME" && python3 -m http.server 8000 --bind "$IP"
fi
