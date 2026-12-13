#!/bin/bash
# Chirp build script. Stage 2: tests a modern secure connection from the old phone to Supabase.
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
PLAT=""
for p in $(ls -d "$SDK"/platforms/android-* | sort -V); do
  if [ -f "$p/android.jar" ]; then PLAT="$p"; fi
done
echo "Using build-tools: $BT"
echo "Using platform:    $PLAT"

rm -rf build out libs
mkdir -p build/classes build/dex out libs src/app/chirp/old

# ---------- Download the modern TLS library (BouncyCastle) ----------
BC=1.78.1
M=https://repo1.maven.org/maven2/org/bouncycastle
curl -fsSL -o libs/bcprov.jar "$M/bcprov-jdk15to18/$BC/bcprov-jdk15to18-$BC.jar"
curl -fsSL -o libs/bctls.jar  "$M/bctls-jdk15to18/$BC/bctls-jdk15to18-$BC.jar"
curl -fsSL -o libs/bcutil.jar "$M/bcutil-jdk15to18/$BC/bcutil-jdk15to18-$BC.jar"
ls -l libs

# ---------- AndroidManifest ----------
cat > AndroidManifest.xml <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="app.chirp.old"
    android:versionCode="2"
    android:versionName="0.2">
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

# ---------- Java sources ----------
cat > src/app/chirp/old/MainActivity.java <<'EOF'
package app.chirp.old;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.Vector;

import org.bouncycastle.tls.CertificateRequest;
import org.bouncycastle.tls.DefaultTlsClient;
import org.bouncycastle.tls.NameType;
import org.bouncycastle.tls.ProtocolVersion;
import org.bouncycastle.tls.ServerName;
import org.bouncycastle.tls.TlsAuthentication;
import org.bouncycastle.tls.TlsClientProtocol;
import org.bouncycastle.tls.TlsCredentials;
import org.bouncycastle.tls.TlsServerCertificate;
import org.bouncycastle.tls.crypto.TlsCrypto;
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto;

public class MainActivity extends Activity {

    static final String HOST = "rlrumclmwgfsaizcdskx.supabase.co";
    static final String KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJscnVtY2xtd2dmc2FpemNkc2t4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY5OTIyMjgsImV4cCI6MjExMjU2ODIyOH0.AxYdCB9i1XDhZK0L8aRDSt1okmj4BV4nwGIKC7tafa4";

    private TextView out;
    private Button btn;

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(12, 12, 12, 12);

        btn = new Button(this);
        btn.setText("Test Supabase connection");
        out = new TextView(this);
        out.setTextSize(14);

        ScrollView sv = new ScrollView(this);
        sv.addView(out);
        root.addView(btn);
        root.addView(sv);
        setContentView(root);

        log("Chirp stage 2\nAndroid " + Build.VERSION.RELEASE + " (API "
                + Build.VERSION.SDK_INT + ")\nTap the button to test.\n");

        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                runTest();
            }
        });
    }

    private void log(final String s) {
        runOnUiThread(new Runnable() {
            public void run() {
                out.append(s + "\n");
            }
        });
    }

    private void runTest() {
        btn.setEnabled(false);
        new Thread(new Runnable() {
            public void run() {
                long t0 = System.currentTimeMillis();
                try {
                    log("Connecting to " + HOST + " ...");
                    Socket sock = new Socket(HOST, 443);
                    sock.setSoTimeout(30000);
                    log("TCP connected. Starting TLS 1.2 handshake (can take a few seconds)...");

                    TlsClientProtocol proto = new TlsClientProtocol(
                            sock.getInputStream(), sock.getOutputStream());
                    proto.connect(new Client(new BcTlsCrypto(new SecureRandom())));
                    log("TLS handshake OK in " + (System.currentTimeMillis() - t0) + " ms");

                    String req = "GET /rest/v1/profiles?select=id&limit=1 HTTP/1.1\r\n"
                            + "Host: " + HOST + "\r\n"
                            + "apikey: " + KEY + "\r\n"
                            + "Authorization: Bearer " + KEY + "\r\n"
                            + "Accept: application/json\r\n"
                            + "Accept-Encoding: identity\r\n"
                            + "Connection: close\r\n\r\n";
                    OutputStream o = proto.getOutputStream();
                    o.write(req.getBytes("UTF-8"));
                    o.flush();

                    InputStream in = proto.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[2048];
                    int n;
                    try {
                        while ((n = in.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                        }
                    } catch (IOException e) {
                        if (bos.size() == 0) {
                            throw e;
                        }
                    }
                    String resp = new String(bos.toByteArray(), "UTF-8");
                    int eol = resp.indexOf("\r\n");
                    String status = eol > 0 ? resp.substring(0, eol) : resp;
                    int bodyAt = resp.indexOf("\r\n\r\n");
                    String body = bodyAt >= 0 ? resp.substring(bodyAt + 4) : "";
                    if (body.length() > 300) {
                        body = body.substring(0, 300);
                    }
                    log("Server said: " + status);
                    log("Body: " + body);
                    if (status.indexOf(" 200") > 0) {
                        log("\nRESULT: SUCCESS - the old phone can talk to Supabase!");
                    } else {
                        log("\nRESULT: connected, but the server did not say 200.");
                    }
                    try {
                        proto.close();
                    } catch (IOException ignore) {
                    }
                } catch (Throwable e) {
                    log("\nRESULT: FAILED after " + (System.currentTimeMillis() - t0) + " ms");
                    Throwable t = e;
                    int depth = 0;
                    while (t != null && depth < 5) {
                        log("-> " + t.getClass().getName() + ": " + t.getMessage());
                        t = t.getCause();
                        depth++;
                    }
                } finally {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            btn.setEnabled(true);
                        }
                    });
                }
            }
        }).start();
    }

    // TEST ONLY: this client accepts any certificate. The real app must check certificates.
    static class Client extends DefaultTlsClient {
        Client(TlsCrypto crypto) {
            super(crypto);
        }

        protected ProtocolVersion[] getSupportedVersions() {
            return ProtocolVersion.TLSv12.only();
        }

        protected Vector getSNIServerNames() {
            Vector v = new Vector();
            v.addElement(new ServerName(NameType.host_name, HOST.getBytes()));
            return v;
        }

        public TlsAuthentication getAuthentication() throws IOException {
            return new TlsAuthentication() {
                public void notifyServerCertificate(TlsServerCertificate serverCertificate)
                        throws IOException {
                    // test only: accept
                }

                public TlsCredentials getClientCredentials(CertificateRequest certificateRequest)
                        throws IOException {
                    return null;
                }
            };
        }
    }
}
EOF

# ---------- Build ----------
"$BT/aapt2" link -o build/base.apk -I "$PLAT/android.jar" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 8 --target-sdk-version 10 \
  --version-code 2 --version-name 0.2

CP="libs/bcprov.jar:libs/bctls.jar:libs/bcutil.jar"
javac -source 8 -target 8 -Xlint:-options \
  -bootclasspath "$PLAT/android.jar" -classpath "$CP" \
  -d build/classes $(find src -name '*.java')

jar cf build/app-classes.jar -C build/classes .

# Shrink: keep only the parts of the TLS library the app uses (old phones cannot load huge dex files)
cat > build/rules.pro <<'EOF'
-repackageclasses cb
-dontoptimize
-dontwarn **
-keep class app.chirp.old.** { *; }
EOF

java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 8 \
  --lib "$PLAT/android.jar" --pg-conf build/rules.pro --output build/dex \
  build/app-classes.jar libs/bcprov.jar libs/bctls.jar libs/bcutil.jar
ls -l build/dex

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
