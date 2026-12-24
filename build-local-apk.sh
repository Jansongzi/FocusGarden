#!/bin/sh
set -eu

cd "$(dirname "$0")"
project="$(pwd)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
tools="$sdk/build-tools/35.0.0"
android="$sdk/platforms/android-35/android.jar"
key="${FOCUS_GARDEN_KEYSTORE:-$HOME/.local/share/focus-garden-dev/focus-garden-test.jks}"
local_emulator_debug=false
storage_check=false
case "$#:${1:-}" in
    0:)
        debug=false
        out="$project/app/build/outputs/apk/local/focus-garden.apk"
        ;;
    1:--storage-check)
        debug=false
        storage_check=true
        out="$project/app/build/outputs/apk/local/storage-check.apk"
        ;;
    1:--debug)
        debug=true
        out="$project/app/build/outputs/apk/local/focus-garden-debug.apk"
        ;;
    1:--emulator-debug)
        debug=true
        local_emulator_debug=true
        out="$project/app/build/outputs/apk/local/focus-garden-emulator-debug.apk"
        ;;
    *)
        printf '%s\n' '用法：sh ./build-local-apk.sh [--debug | --emulator-debug | --storage-check]' >&2
        exit 2
        ;;
esac
version_code="$(sed -n 's/^versionCode=//p' version.properties)"
version_name="$(sed -n 's/^versionName=//p' version.properties)"
if [ ! -x "$tools/aapt2" ] || [ ! -f "$android" ]; then
    printf '%s\n' "需要 Android SDK Platform 35 和 Build Tools 35.0.0，请设置 ANDROID_SDK_ROOT。" >&2
    exit 1
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi

work="$(mktemp -d "${TMPDIR:-/tmp}/focus-garden.XXXXXXXX")"
trap 'rm -r "$work"' EXIT HUP INT TERM
mkdir -p "$work/gen" "$work/classes" "$work/dex" "$(dirname "$out")" "$(dirname "$key")"

cache="${XDG_CACHE_HOME:-$HOME/.cache}/focus-garden"
zxing="$cache/zxing-core-3.5.4.jar"
zxing_sha="71de5d89341b5fcf5dd89da7f44e84d825d0e084cdf3ec77c9abe26b0f0ceb13"
verify_zxing() {
    [ "$(shasum -a 256 "$1" | cut -d ' ' -f 1)" = "$zxing_sha" ]
}
if [ ! -f "$zxing" ] || ! verify_zxing "$zxing"; then
    curl -fsSL --retry 2 'https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.4/core-3.5.4.jar' \
        -o "$work/zxing.jar"
    if ! verify_zxing "$work/zxing.jar"; then
        printf '%s\n' "ZXing 校验失败。" >&2
        exit 1
    fi
    mkdir -p "$cache"
    mv -f "$work/zxing.jar" "$zxing"
fi

sed 's/<manifest /<manifest package="com.focusgarden.app" /' \
    app/src/main/AndroidManifest.xml > "$work/AndroidManifest.xml"
if [ "$debug" = "true" ]; then
    awk '/<\/application>/ { print "        <provider android:name=\".FocusDebugProvider\" android:authorities=\"com.focusgarden.app.debug\" android:exported=\"true\" />" } { print }' \
        "$work/AndroidManifest.xml" > "$work/AndroidManifest.debug.xml"
    mv "$work/AndroidManifest.debug.xml" "$work/AndroidManifest.xml"
fi
if [ "$storage_check" = true ]; then
    cat > "$work/AndroidManifest.xml" <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.focusgarden.storagecheck">
    <application android:allowBackup="false" />
    <instrumentation android:name="com.focusgarden.app.StorageCheck" android:targetPackage="com.focusgarden.storagecheck" />
</manifest>
EOF
    cp checks/android/StorageCheck.java "$work/gen/"
fi
"$tools/aapt2" compile --dir app/src/main/res -o "$work/resources.zip"
"$tools/aapt2" link --manifest "$work/AndroidManifest.xml" -I "$android" \
    -A app/src/main/assets --custom-package com.focusgarden.app --java "$work/gen" --min-sdk-version 27 --target-sdk-version 35 \
    --version-code "$version_code" --version-name "$version_name" -o "$work/unsigned.apk" "$work/resources.zip"
cat > "$work/gen/com/focusgarden/app/BuildConfig.java" <<EOF
package com.focusgarden.app;

public final class BuildConfig {
    public static final boolean DEBUG = $debug;
    public static final boolean LOCAL_EMULATOR_DEBUG = $local_emulator_debug;
}
EOF
find app/src/main/java "$work/gen" -name '*.java' -print0 |
    xargs -0 javac --release 17 -cp "$android:$zxing" -d "$work/classes"
jar cf "$work/classes.jar" -C "$work/classes" .
"$tools/d8" --lib "$android" --min-api 27 --output "$work/dex" "$work/classes.jar" "$zxing"
(cd "$work/dex" && zip -q -0 -j "$work/unsigned.apk" classes*.dex)
"$tools/zipalign" -f 4 "$work/unsigned.apk" "$work/aligned.apk"

# 本地测试签名，私钥不随项目或 APK 分发。
if [ ! -f "$key" ]; then
    keytool -genkeypair -keystore "$key" -storepass android -alias testkey \
        -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=FocusGarden Local Test'
fi
"$tools/apksigner" sign --ks "$key" --ks-key-alias testkey \
    --ks-pass pass:android --key-pass pass:android --out "$work/signed.apk" "$work/aligned.apk"
"$tools/apksigner" verify "$work/signed.apk"
for dictionary in en.json sc2tc_map.json zh_tw_phrases.json; do
    unzip -p "$work/signed.apk" "assets/i18n/$dictionary" > "$work/$dictionary"
    cmp "app/src/main/assets/i18n/$dictionary" "$work/$dictionary"
done
cp "$work/signed.apk" "$out"
printf '%s\n' "$out"
