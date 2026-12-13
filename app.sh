#!/bin/bash
# Chirp build script. Stage 3b: username sign up, local times; sign up, log in, timeline, and posting.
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
    android:versionCode="4"
    android:versionName="0.4">
    <uses-sdk android:minSdkVersion="8" android:targetSdkVersion="10" />
    <uses-permission android:name="android.permission.INTERNET" />
    <application android:label="Chirp">
        <activity android:name=".MainActivity" android:label="Chirp"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF

# ---------- Http.java: secure connection to Supabase ----------
cat > src/app/chirp/old/Http.java <<'EOF'
package app.chirp.old;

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

public class Http {

    public static final String HOST = "rlrumclmwgfsaizcdskx.supabase.co";
    public static final String ANON = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJscnVtY2xtd2dmc2FpemNkc2t4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY5OTIyMjgsImV4cCI6MjExMjU2ODIyOH0.AxYdCB9i1XDhZK0L8aRDSt1okmj4BV4nwGIKC7tafa4";

    public static class Resp {
        public int status;
        public String body;
    }

    public static Resp request(String method, String path, String bearer,
            String json, String extraHeader) throws IOException {
        Socket sock = new Socket(HOST, 443);
        try {
            sock.setSoTimeout(30000);
            TlsClientProtocol proto = new TlsClientProtocol(
                    sock.getInputStream(), sock.getOutputStream());
            proto.connect(new Client(new BcTlsCrypto(new SecureRandom())));

            byte[] payload = json == null ? null : json.getBytes("UTF-8");
            StringBuffer h = new StringBuffer();
            h.append(method).append(" ").append(path).append(" HTTP/1.1\r\n");
            h.append("Host: ").append(HOST).append("\r\n");
            h.append("apikey: ").append(ANON).append("\r\n");
            h.append("Authorization: Bearer ").append(bearer != null ? bearer : ANON).append("\r\n");
            h.append("Accept: application/json\r\n");
            h.append("Accept-Encoding: identity\r\n");
            if (extraHeader != null) {
                h.append(extraHeader).append("\r\n");
            }
            if (payload != null) {
                h.append("Content-Type: application/json\r\n");
                h.append("Content-Length: ").append(payload.length).append("\r\n");
            }
            h.append("Connection: close\r\n\r\n");

            OutputStream o = proto.getOutputStream();
            o.write(h.toString().getBytes("UTF-8"));
            if (payload != null) {
                o.write(payload);
            }
            o.flush();

            byte[] all = readAll(proto.getInputStream());
            try {
                proto.close();
            } catch (IOException ignore) {
            }
            return parse(all);
        } finally {
            try {
                sock.close();
            } catch (IOException ignore) {
            }
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        try {
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
        } catch (IOException e) {
            if (bos.size() == 0) {
                throw e;
            }
        }
        return bos.toByteArray();
    }

    private static Resp parse(byte[] b) throws IOException {
        int split = -1;
        for (int i = 0; i + 3 < b.length; i++) {
            if (b[i] == 13 && b[i + 1] == 10 && b[i + 2] == 13 && b[i + 3] == 10) {
                split = i;
                break;
            }
        }
        if (split < 0) {
            throw new IOException("Bad response from server");
        }
        String head = new String(b, 0, split, "ISO-8859-1");
        Resp r = new Resp();
        int sp = head.indexOf(' ');
        r.status = Integer.parseInt(head.substring(sp + 1, sp + 4));
        boolean chunked = head.toLowerCase().indexOf("transfer-encoding: chunked") >= 0;
        int start = split + 4;
        byte[] body;
        if (chunked) {
            body = dechunk(b, start);
        } else {
            body = new byte[b.length - start];
            System.arraycopy(b, start, body, 0, body.length);
        }
        r.body = new String(body, "UTF-8");
        return r;
    }

    private static byte[] dechunk(byte[] b, int start) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int p = start;
        while (p < b.length) {
            int e = p;
            while (e < b.length && b[e] != 13) {
                e++;
            }
            if (e >= b.length) {
                break;
            }
            String line = new String(b, p, e - p, "ISO-8859-1").trim();
            int semi = line.indexOf(';');
            if (semi >= 0) {
                line = line.substring(0, semi);
            }
            int size = Integer.parseInt(line, 16);
            if (size == 0) {
                break;
            }
            p = e + 2;
            int len = Math.min(size, b.length - p);
            out.write(b, p, len);
            p += size + 2;
        }
        return out.toByteArray();
    }

    // TEST ONLY: this client accepts any certificate. Certificate checking comes in the next stage.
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

# ---------- Api.java: accounts, timeline, posts ----------
cat > src/app/chirp/old/Api.java <<'EOF'
package app.chirp.old;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api {

    static String accessToken;
    static String refreshToken;
    static String username;
    static SharedPreferences prefs;

    static void init(Context c) {
        prefs = c.getSharedPreferences("chirp", 0);
        accessToken = prefs.getString("at", null);
        refreshToken = prefs.getString("rt", null);
        username = prefs.getString("un", null);
    }

    static void save() {
        prefs.edit().putString("at", accessToken).putString("rt", refreshToken)
                .putString("un", username).commit();
    }

    static void logout() {
        accessToken = null;
        refreshToken = null;
        username = null;
        prefs.edit().clear().commit();
    }

    static String errText(Http.Resp r) {
        try {
            JSONObject o = new JSONObject(r.body);
            String[] keys = { "msg", "error_description", "message", "error" };
            for (int i = 0; i < keys.length; i++) {
                if (o.has(keys[i])) {
                    return o.getString(keys[i]);
                }
            }
        } catch (Exception ignore) {
        }
        String s = r.body;
        if (s.length() > 150) {
            s = s.substring(0, 150);
        }
        return "HTTP " + r.status + " " + s;
    }

    private static void readSession(Http.Resp r, String fallbackName) throws Exception {
        if (r.status != 200 && r.status != 201) {
            throw new Exception(errText(r));
        }
        JSONObject o = new JSONObject(r.body);
        if (!o.has("access_token")) {
            throw new Exception("Supabase still wants email confirmation. Turn off 'Confirm email' in the Authentication settings.");
        }
        accessToken = o.getString("access_token");
        refreshToken = o.optString("refresh_token", null);
        String name = fallbackName;
        JSONObject u = o.optJSONObject("user");
        if (u != null) {
            JSONObject m = u.optJSONObject("user_metadata");
            if (m != null && m.has("username")) {
                name = m.getString("username");
            }
        }
        username = name;
        save();
    }

    static final String DOMAIN = "chirp.app";

    static String loginEmail(String id) {
        id = id.trim();
        if (id.indexOf('@') >= 0) {
            return id;
        }
        return id.toLowerCase() + "@" + DOMAIN;
    }

    static void signUp(String name, String password, String contactEmail) throws Exception {
        JSONObject b = new JSONObject();
        b.put("email", name + "@" + DOMAIN);
        b.put("password", password);
        JSONObject data = new JSONObject();
        data.put("username", name);
        if (contactEmail != null && contactEmail.length() > 0) {
            data.put("contact_email", contactEmail);
        }
        b.put("data", data);
        Http.Resp r = Http.request("POST", "/auth/v1/signup", null, b.toString(), null);
        readSession(r, name);
    }

    static void signIn(String id, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("email", loginEmail(id));
        b.put("password", password);
        Http.Resp r = Http.request("POST", "/auth/v1/token?grant_type=password", null,
                b.toString(), null);
        readSession(r, "me");
    }

    static Http.Resp authed(String method, String path, String json, String extra)
            throws Exception {
        if (accessToken == null) {
            throw new Exception("SESSION_EXPIRED");
        }
        Http.Resp r = Http.request(method, path, accessToken, json, extra);
        if (r.status == 401 && refreshToken != null) {
            Http.Resp rr = Http.request("POST", "/auth/v1/token?grant_type=refresh_token", null,
                    "{\"refresh_token\":\"" + refreshToken + "\"}", null);
            if (rr.status == 200) {
                readSession(rr, username);
                r = Http.request(method, path, accessToken, json, extra);
            } else {
                logout();
                throw new Exception("SESSION_EXPIRED");
            }
        }
        return r;
    }

    static JSONArray feed() throws Exception {
        Http.Resp r = authed("GET",
                "/rest/v1/post_feed?select=id,username,body,created_at,like_count,reply_count"
                        + "&parent_id=is.null&order=created_at.desc&limit=30",
                null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        return new JSONArray(r.body);
    }

    static void post(String text) throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text);
        Http.Resp r = authed("POST", "/rest/v1/posts", o.toString(), "Prefer: return=minimal");
        if (r.status != 200 && r.status != 201 && r.status != 204) {
            throw new Exception(errText(r));
        }
    }
}
EOF

# ---------- MainActivity.java: screens ----------
cat > src/app/chirp/old/MainActivity.java <<'EOF'
package app.chirp.old;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    private ArrayList<String> items = new ArrayList<String>();
    private ArrayAdapter<String> adapter;
    private TextView status;

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Api.init(this);
        if (Api.accessToken != null) {
            showFeed();
        } else {
            showLogin();
        }
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(12, 12, 12, 12);
        return l;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        return e;
    }

    // ---------- Login / sign up ----------
    private void showLogin() {
        LinearLayout l = column();
        TextView title = new TextView(this);
        title.setText("Chirp");
        title.setTextSize(30);

        final EditText user = field("Username (or email to log in)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (optional, new accounts only)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final TextView msg = new TextView(this);
        final Button login = new Button(this);
        login.setText("Log in");
        final Button signup = new Button(this);
        signup.setText("Create account");
        TextView note = new TextView(this);
        note.setTextSize(12);
        note.setText("TEST VERSION: the connection is not fully verified yet. "
                + "Use a throwaway password, not one you use elsewhere.");

        l.addView(title);
        l.addView(user);
        l.addView(pass);
        l.addView(email);
        l.addView(login);
        l.addView(signup);
        l.addView(msg);
        l.addView(note);
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);

        login.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String id = user.getText().toString().trim();
                String p = pass.getText().toString();
                if (id.length() == 0 || p.length() == 0) {
                    msg.setText("Enter your username and password.");
                    return;
                }
                msg.setText("Logging in (takes a few seconds)...");
                runAuth(false, id, p, "", msg, login, signup);
            }
        });

        signup.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String u = user.getText().toString().trim().toLowerCase();
                String p = pass.getText().toString();
                String contact = email.getText().toString().trim();
                if (!u.matches("[a-z0-9_]{3,20}")) {
                    msg.setText("Username: 3 to 20 letters, numbers or underscores.");
                    return;
                }
                if (p.length() < 6) {
                    msg.setText("Password must be at least 6 characters.");
                    return;
                }
                if (contact.length() > 0 && contact.indexOf('@') < 0) {
                    msg.setText("That email does not look right. Leave it empty or fix it.");
                    return;
                }
                msg.setText("Creating account (takes a few seconds)...");
                runAuth(true, u, p, contact, msg, login, signup);
            }
        });
    }

    private void runAuth(final boolean create, final String id, final String p,
            final String contact, final TextView msg, final Button b1, final Button b2) {
        b1.setEnabled(false);
        b2.setEnabled(false);
        new Thread(new Runnable() {
            public void run() {
                try {
                    if (create) {
                        Api.signUp(id, p, contact);
                    } else {
                        Api.signIn(id, p);
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            showFeed();
                        }
                    });
                } catch (final Exception ex) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            msg.setText("Failed: " + ex.getMessage());
                            b1.setEnabled(true);
                            b2.setEnabled(true);
                        }
                    });
                }
            }
        }).start();
    }

    // ---------- Timeline ----------
    private void showFeed() {
        items.clear();
        LinearLayout l = column();
        TextView who = new TextView(this);
        who.setText("Signed in as @" + Api.username);

        final EditText compose = new EditText(this);
        compose.setHint("What's happening? (up to 1000 characters)");
        compose.setMinLines(2);
        compose.setGravity(Gravity.TOP);
        compose.setFilters(new InputFilter[] { new InputFilter.LengthFilter(1000) });

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final Button post = new Button(this);
        post.setText("Post");
        Button refresh = new Button(this);
        refresh.setText("Refresh");
        Button out = new Button(this);
        out.setText("Log out");
        row.addView(post, weighted());
        row.addView(refresh, weighted());
        row.addView(out, weighted());

        status = new TextView(this);
        ListView list = new ListView(this);
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                ((TextView) v).setTextSize(14);
                return v;
            }
        };
        list.setAdapter(adapter);

        l.addView(who);
        l.addView(compose);
        l.addView(row);
        l.addView(status);
        l.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(l);

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = compose.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                post.setEnabled(false);
                status.setText("Posting...");
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            Api.post(t);
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    compose.setText("");
                                    post.setEnabled(true);
                                    refreshFeed();
                                }
                            });
                        } catch (final Exception ex) {
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    post.setEnabled(true);
                                }
                            });
                            handleError(ex);
                        }
                    }
                }).start();
            }
        });

        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed();
            }
        });

        out.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Api.logout();
                showLogin();
            }
        });

        refreshFeed();
    }

    private void refreshFeed() {
        status.setText("Loading...");
        new Thread(new Runnable() {
            public void run() {
                try {
                    JSONArray a = Api.feed();
                    final ArrayList<String> fresh = new ArrayList<String>();
                    for (int i = 0; i < a.length(); i++) {
                        JSONObject o = a.getJSONObject(i);
                        String ts = timeAgo(o.optString("created_at", ""));
                        fresh.add("@" + o.optString("username", "?") + "   " + ts + "\n"
                                + o.optString("body", "") + "\nlikes: "
                                + o.optInt("like_count", 0) + "   replies: "
                                + o.optInt("reply_count", 0));
                    }
                    runOnUiThread(new Runnable() {
                        public void run() {
                            items.clear();
                            items.addAll(fresh);
                            adapter.notifyDataSetChanged();
                            status.setText(fresh.size() == 0 ? "No posts yet. Be the first!" : "");
                        }
                    });
                } catch (Exception ex) {
                    handleError(ex);
                }
            }
        }).start();
    }

    private static String timeAgo(String ts) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date d = in.parse(ts.substring(0, 19));
            long min = (System.currentTimeMillis() - d.getTime()) / 60000L;
            if (min < 1) {
                return "just now";
            }
            if (min < 60) {
                return min + " min ago";
            }
            long hours = min / 60;
            if (hours < 24) {
                return hours + (hours == 1 ? " hour ago" : " hours ago");
            }
            if (hours < 48) {
                return "yesterday";
            }
            return new SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(d);
        } catch (Exception e) {
            return ts;
        }
    }

    private void handleError(final Exception ex) {
        runOnUiThread(new Runnable() {
            public void run() {
                if ("SESSION_EXPIRED".equals(ex.getMessage())) {
                    showLogin();
                } else {
                    status.setText("Error: " + ex.getMessage());
                }
            }
        });
    }
}
EOF

# ---------- Build ----------
"$BT/aapt2" link -o build/base.apk -I "$PLAT/android.jar" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 8 --target-sdk-version 10 \
  --version-code 4 --version-name 0.4

CP="libs/bcprov.jar:libs/bctls.jar:libs/bcutil.jar"
javac -source 8 -target 8 -Xlint:-options \
  -bootclasspath "$PLAT/android.jar" -classpath "$CP" \
  -d build/classes $(find src -name '*.java')

jar cf build/app-classes.jar -C build/classes .

# Shrink and rename the TLS library (old Android has its own ancient copy that would clash)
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
