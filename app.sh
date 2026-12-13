#!/bin/bash
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
PLAT=""
for p in $(ls -d "$SDK"/platforms/android-* | sort -V); do
  if [ -f "$p/android.jar" ]; then PLAT="$p"; fi
done
echo "Using build-tools: $BT"
echo "Using platform:    $PLAT"

rm -rf build out
mkdir -p build/classes build/dex out src/app/chirp/old

cat > AndroidManifest.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="app.chirp.old"
    android:versionCode="1"
    android:versionName="0.1">
    <uses-sdk android:minSdkVersion="8" android:targetSdkVersion="10" />
    <uses-permission android:name="android.permission.INTERNET" />
    <application android:label="Chirp">
        <activity android:name=".MainActivity" android:label="Chirp">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF

cat > src/app/chirp/old/MainActivity.java <<'EOF'
package app.chirp.old;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView t = new TextView(this);
        t.setTextSize(20);
        t.setPadding(16, 16, 16, 16);
        t.setText("Chirp is alive!\n\nAndroid " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\nPhone: "
                + Build.MANUFACTURER + " " + Build.MODEL);
        ScrollView s = new ScrollView(this);
        s.addView(t);
        setContentView(s);
    }
}
EOF

"$BT/aapt2" link -o build/base.apk -I "$PLAT/android.jar" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 8 --target-sdk-version 10 \
  --version-code 1 --version-name 0.1

javac -source 8 -target 8 -Xlint:-options \
  -bootclasspath "$PLAT/android.jar" \
  -d build/classes $(find src -name '*.java')

"$BT/d8" --release --min-api 8 --lib "$PLAT/android.jar" \
  --output build/dex $(find build/classes -name '*.class')

cp build/base.apk build/app.apk
(cd build/dex && zip -q ../app.apk classes.dex)

"$BT/zipalign" -f 4 build/app.apk build/aligned.apk

keytool -genkeypair -keystore build/chirp.jks -storepass android -keypass android \
  -alias chirp -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Chirp" >/dev/null 2>&1

"$BT/apksigner" sign --ks build/chirp.jks --ks-pass pass:android --key-pass pass:android \
  --min-sdk-version 8 \
  --v1-signing-enabled true --v2-signing-enabled false --v3-signing-enabled false \
  --out out/chirp.apk build/aligned.apk

ls -l out/chirp.apk
echo "Build finished."
