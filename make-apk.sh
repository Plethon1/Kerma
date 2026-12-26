#!/usr/bin/env bash
# Kerma: run the tests, build the APK, and check its permissions.
# Usage:  bash make-apk.sh          -> builds ~/Kerma-Dev.apk
#         bash make-apk.sh share    -> also serves it on your Wi-Fi with a QR code
#         bash make-apk.sh release  -> builds ~/Kerma-<version>.apk signed with YOUR key, for GitHub Releases
#                                      (the first time it creates the key in ~/kerma-keys; back that folder up offline)
set -euo pipefail
cd "$(dirname "$0")"
MODE="${1:-}"
KEYDIR="$HOME/kerma-keys"
KEY="$KEYDIR/kerma-release.jks"

SDK="$HOME/Android/Sdk"
GRADLE_VER=8.9
BT="$SDK/build-tools/35.0.0"
say() { printf '\n\033[1;34m==> %s\033[0m\n' "$1"; }
fail() { printf '\n\033[1;31m!! %s\033[0m\n' "$1"; exit 1; }

# 1. System packages
say "Checking system packages"
sudo apt-get install -y -qq openjdk-21-jdk-headless unzip wget qrencode python3 >/dev/null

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
# Always build with the Java 21 installed above, even if another Java is the system default
J21=$(ls -d /usr/lib/jvm/java-21-openjdk-* 2>/dev/null | head -1 || true)
if [ -n "$J21" ]; then export JAVA_HOME="$J21"; export PATH="$J21/bin:$PATH"; fi
echo "Java: $(java -version 2>&1 | head -1)   Memory: $(free -h | awk '/^Mem:/{print $2" total, "$7" free"}')"

# Gradle output goes to a log; on failure the reason is shown instead of a wall of text
LOG="$HOME/kerma-build.log"
: > "$LOG"
gradle_step() {
  local what="$1"; shift
  if ! ./gradlew "$@" >>"$LOG" 2>&1; then
    echo
    if grep -q "What went wrong" "$LOG"; then sed -n '/What went wrong/,/^\* Try/p' "$LOG" | head -30; else tail -30 "$LOG"; fi
    # name any unit test that really failed
    python3 - <<'PY' 2>/dev/null || true
import glob, xml.etree.ElementTree as ET
for p in glob.glob('app/build/test-results/testDebugUnitTest/*.xml'):
    for tc in ET.parse(p).getroot().iter('testcase'):
        for f in tc:
            if f.tag in ('failure', 'error'):
                print('FAILED TEST:', tc.get('classname', '').split('.')[-1], tc.get('name'), '-', (f.get('message') or '')[:200])
PY
    fail "$what. Full log: $LOG"
  fi
}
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
say "Running unit tests (the first time also downloads the build tools, which takes a while)"
gradle_step "The build stopped while compiling or testing" testDebugUnitTest
echo "All unit tests passed."

say "Checking the database upgrade path"
python3 tools/check_migrations.py || fail "Database upgrade check failed."

if [ "$MODE" = "release" ]; then
  # Your signing key: made once, never overwritten, kept outside the project and never uploaded.
  if [ ! -f "$KEY" ]; then
    say "Creating your signing key (one time)"
    echo "Choose a strong password and keep it safe. Without this key and password you can never update the app."
    mkdir -p "$KEYDIR" && chmod 700 "$KEYDIR"
    # Only the name Plethon goes into the certificate (it is public inside every APK): no city, country or real name.
    keytool -genkeypair -keystore "$KEY" -alias kerma -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Plethon"
    chmod 600 "$KEY"
    say "Key created: $KEY  ->  copy the kerma-keys folder to a USB stick now and keep it offline"
  fi
  [ -f keystore.properties ] || printf 'storeFile=%s\nkeyAlias=kerma\n' "$KEY" > keystore.properties
  if [ -z "${KERMA_KEY_PASSWORD:-}" ] && ! grep -q '^storePassword=' keystore.properties; then
    read -rsp "Key password: " KERMA_KEY_PASSWORD; echo
    export KERMA_KEY_PASSWORD
  fi
  say "Building the signed release APK"
  rm -rf app/build/outputs/apk/release
  gradle_step "Release build failed (a wrong password shows as 'password was incorrect' above)" --no-daemon assembleRelease
  APK=app/build/outputs/apk/release/app-release.apk
  [ -f "$APK" ] || fail "No signed APK was made. Check keystore.properties."
else
  say "Building the APK"
  gradle_step "The APK build failed" assembleDebug
  APK=app/build/outputs/apk/debug/app-debug.apk
fi

# 5. Privacy audit of the final merged manifest inside the APK
say "Privacy audit"
"$SDK/cmdline-tools/latest/bin/apkanalyzer" manifest print "$APK" > /tmp/economics-manifest.xml
python3 - /tmp/economics-manifest.xml <<'PY' || fail "The APK requests an unexpected permission."
import sys, xml.etree.ElementTree as ET
A = '{http://schemas.android.com/apk/res/android}'
root = ET.parse(sys.argv[1]).getroot()
perms = [e.get(A + 'name') for e in root.iter()
         if e.tag in ('uses-permission', 'uses-permission-sdk-23', 'permission')]
# Only the four used by optional features (all off by default) are allowed.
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
if [ "$MODE" = "release" ]; then
  "$BT/apksigner" verify "$APK" || fail "The APK signature did not verify."
  echo "Signed by:         $("$BT/apksigner" verify --print-certs "$APK" | sed -n 's/.*certificate DN: //p' | head -1)"
  echo "Key fingerprint:   $("$BT/apksigner" verify --print-certs "$APK" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)"
  cp "$APK" "$HOME/Kerma-$VER.apk"
  say "Done: $HOME/Kerma-$VER.apk  ->  attach it to the v$VER release on GitHub"
  exit 0
fi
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
