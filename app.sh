#!/bin/bash
# Chirp build script. Stage 4: likes, replies, profiles, follow, username/email login; sign up, log in, timeline, and posting.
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
    android:versionCode="5"
    android:versionName="0.5">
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

# ---------- Api.java: accounts, posts, likes, follows, profiles ----------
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
    static String userId;
    static SharedPreferences prefs;

    static final String MIN = "Prefer: return=minimal";
    static final String FIELDS =
            "id,author_id,username,body,created_at,like_count,reply_count,liked_by_me,parent_id";

    static void init(Context c) {
        prefs = c.getSharedPreferences("chirp", 0);
        accessToken = prefs.getString("at", null);
        refreshToken = prefs.getString("rt", null);
        username = prefs.getString("un", null);
        userId = prefs.getString("uid", null);
    }

    static void save() {
        prefs.edit().putString("at", accessToken).putString("rt", refreshToken)
                .putString("un", username).putString("uid", userId).commit();
    }

    static void logout() {
        accessToken = null;
        refreshToken = null;
        username = null;
        userId = null;
        prefs.edit().clear().commit();
    }

    static String errText(Http.Resp r) {
        try {
            JSONObject o = new JSONObject(r.body);
            String[] keys = { "error", "msg", "error_description", "message" };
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

    private static boolean good(Http.Resp r) {
        return r.status >= 200 && r.status < 300;
    }

    private static void check(Http.Resp r) throws Exception {
        if (!good(r)) {
            throw new Exception(errText(r));
        }
    }

    private static void readSession(Http.Resp r, String fallbackName) throws Exception {
        if (r.status != 200 && r.status != 201) {
            throw new Exception(errText(r));
        }
        JSONObject o = new JSONObject(r.body);
        if (!o.has("access_token")) {
            throw new Exception("The server did not return a login. Try again.");
        }
        accessToken = o.getString("access_token");
        refreshToken = o.optString("refresh_token", null);
        String name = fallbackName;
        JSONObject u = o.optJSONObject("user");
        if (u != null) {
            userId = u.optString("id", userId);
            JSONObject m = u.optJSONObject("user_metadata");
            if (m != null && m.has("username")) {
                name = m.getString("username");
            }
        }
        username = name;
        save();
    }

    static void signUp(String name, String password, String email) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "signup");
        b.put("username", name);
        b.put("password", password);
        b.put("email", email);
        Http.Resp r = Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
        readSession(r, name);
    }

    static void signIn(String id, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "login");
        b.put("id", id);
        b.put("password", password);
        Http.Resp r = Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
        readSession(r, id);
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

    // ---------- posts ----------
    static JSONArray feed(String filter) throws Exception {
        Http.Resp r = authed("GET",
                "/rest/v1/post_feed?select=" + FIELDS + "&" + filter + "&limit=40", null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        return new JSONArray(r.body);
    }

    static void post(String text, long parentId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text);
        if (parentId > 0) {
            o.put("parent_id", parentId);
        }
        check(authed("POST", "/rest/v1/posts", o.toString(), MIN));
    }

    static void deletePost(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/posts?id=eq." + id, null, MIN));
    }

    // ---------- likes ----------
    static void like(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("post_id", id);
        Http.Resp r = authed("POST", "/rest/v1/likes", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void unlike(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/likes?post_id=eq." + id, null, MIN));
    }

    // ---------- profiles and follows ----------
    static JSONObject profile(String name) throws Exception {
        Http.Resp r = authed("GET", "/rest/v1/profile_stats?select=*&username=eq." + name,
                null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        JSONArray a = new JSONArray(r.body);
        return a.length() > 0 ? a.getJSONObject(0) : null;
    }

    static void follow(String profileId) throws Exception {
        JSONObject o = new JSONObject();
        o.put("followee_id", profileId);
        Http.Resp r = authed("POST", "/rest/v1/follows", o.toString(), MIN);
        if (r.status != 409) {
            check(r);
        }
    }

    static void unfollow(String profileId) throws Exception {
        check(authed("DELETE", "/rest/v1/follows?followee_id=eq." + profileId, null, MIN));
    }

    static void updateProfile(String name, String displayName, String bio) throws Exception {
        JSONObject o = new JSONObject();
        o.put("display_name", displayName);
        o.put("bio", bio);
        check(authed("PATCH", "/rest/v1/profiles?username=eq." + name, o.toString(), MIN));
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
import android.widget.AdapterView;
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

    private interface Work {
        void run() throws Exception;
    }

    private Runnable backAction;
    private final Runnable toFeed = new Runnable() {
        public void run() {
            showFeed();
        }
    };
    private ArrayList<String> items = new ArrayList<String>();
    private ArrayList<JSONObject> posts = new ArrayList<JSONObject>();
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

    public void onBackPressed() {
        if (backAction != null) {
            backAction.run();
        } else {
            super.onBackPressed();
        }
    }

    // ---------- small helpers ----------
    private void go(View v, Runnable back) {
        backAction = back;
        setContentView(v);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(12, 12, 12, 12);
        return l;
    }

    private LinearLayout rowOf() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        return t;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        return b;
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        return e;
    }

    private EditText multiline(String hint, int max) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setMinLines(2);
        e.setGravity(Gravity.TOP);
        e.setFilters(new InputFilter[] { new InputFilter.LengthFilter(max) });
        return e;
    }

    private static String str(JSONObject o, String key) {
        if (o == null || o.isNull(key)) {
            return "";
        }
        return o.optString(key, "");
    }

    private String describe(JSONObject o) {
        String body = str(o, "body");
        if (body.length() > 160) {
            body = body.substring(0, 160) + "...";
        }
        return "@" + str(o, "username") + "   " + timeAgo(str(o, "created_at")) + "\n"
                + body + "\nlikes: " + o.optInt("like_count", 0) + "   replies: "
                + o.optInt("reply_count", 0);
    }

    private ArrayAdapter<String> adapterFor(ArrayList<String> list) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, list) {
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                ((TextView) v).setTextSize(14);
                return v;
            }
        };
    }

    private void fillList(JSONArray a, ArrayList<JSONObject> store, ArrayList<String> labels,
            ArrayAdapter<String> ad) {
        store.clear();
        labels.clear();
        if (a != null) {
            try {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    store.add(o);
                    labels.add(describe(o));
                }
            } catch (Exception ignore) {
            }
        }
        ad.notifyDataSetChanged();
    }

    // Runs work in the background, then runs ok (or fail + shows the error) on the screen thread.
    private void async(final Work w, final Runnable ok, final Runnable fail,
            final TextView err) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    w.run();
                    if (ok != null) {
                        runOnUiThread(ok);
                    }
                } catch (final Exception ex) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if ("SESSION_EXPIRED".equals(ex.getMessage())) {
                                showLogin();
                                return;
                            }
                            if (err != null) {
                                err.setText("Error: " + ex.getMessage());
                            }
                            if (fail != null) {
                                fail.run();
                            }
                        }
                    });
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

    // ---------- Login / sign up ----------
    private void showLogin() {
        LinearLayout l = column();
        final EditText user = field("Username (or email to log in)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (optional, new accounts only)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final TextView msg = text("", 14);
        final Button login = button("Log in");
        final Button signup = button("Create account");
        TextView note = text("TEST VERSION: the connection is not fully verified yet. "
                + "Use a throwaway password, not one you use elsewhere.", 12);

        l.addView(text("Chirp", 30));
        l.addView(user);
        l.addView(pass);
        l.addView(email);
        l.addView(login);
        l.addView(signup);
        l.addView(msg);
        l.addView(note);
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        go(sv, null);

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
        async(new Work() {
            public void run() throws Exception {
                if (create) {
                    Api.signUp(id, p, contact);
                } else {
                    Api.signIn(id, p);
                }
            }
        }, new Runnable() {
            public void run() {
                showFeed();
            }
        }, new Runnable() {
            public void run() {
                b1.setEnabled(true);
                b2.setEnabled(true);
            }
        }, msg);
    }

    // ---------- Timeline ----------
    private void showFeed() {
        items.clear();
        posts.clear();
        LinearLayout l = column();
        l.addView(text("Signed in as @" + Api.username, 14));

        final EditText compose = multiline("What's happening? (up to 1000 characters)", 1000);
        final Button post = button("Post");
        Button refresh = button("Refresh");
        Button me = button("My profile");
        Button out = button("Log out");
        LinearLayout row1 = rowOf();
        row1.addView(post, weighted());
        row1.addView(refresh, weighted());
        LinearLayout row2 = rowOf();
        row2.addView(me, weighted());
        row2.addView(out, weighted());

        status = text("", 13);
        ListView list = new ListView(this);
        adapter = adapterFor(items);
        list.setAdapter(adapter);

        l.addView(compose);
        l.addView(row1);
        l.addView(row2);
        l.addView(status);
        l.addView(list, fill());
        go(l, null);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < posts.size()) {
                    showPost(posts.get(position), toFeed);
                }
            }
        });

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = compose.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                post.setEnabled(false);
                status.setText("Posting...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.post(t, 0);
                    }
                }, new Runnable() {
                    public void run() {
                        compose.setText("");
                        post.setEnabled(true);
                        refreshFeed();
                    }
                }, new Runnable() {
                    public void run() {
                        post.setEnabled(true);
                    }
                }, status);
            }
        });

        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed();
            }
        });

        me.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(Api.username, toFeed);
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
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.feed("parent_id=is.null&order=created_at.desc");
            }
        }, new Runnable() {
            public void run() {
                fillList(box[0], posts, items, adapter);
                status.setText(posts.size() == 0 ? "No posts yet. Be the first!"
                        : "Tap a post to like or reply.");
            }
        }, null, status);
    }

    // ---------- One post: like, reply, delete ----------
    private void showPost(final JSONObject p, final Runnable back) {
        final long id = p.optLong("id");
        final String author = str(p, "username");
        final boolean[] liked = { p.optBoolean("liked_by_me", false) };
        final int[] likes = { p.optInt("like_count", 0) };

        LinearLayout l = column();
        l.addView(text("@" + author + "   " + timeAgo(str(p, "created_at")), 14));
        l.addView(text(str(p, "body"), 18));
        final TextView st = text("", 13);

        final Button like = button("");
        final Runnable relabel = new Runnable() {
            public void run() {
                like.setText((liked[0] ? "Unlike" : "Like") + " (" + likes[0] + ")");
            }
        };
        relabel.run();
        Button profile = button("@" + author);
        Button backBtn = button("Back");
        LinearLayout row = rowOf();
        row.addView(like, weighted());
        row.addView(profile, weighted());
        row.addView(backBtn, weighted());
        l.addView(row);

        if (author.equals(Api.username)) {
            Button del = button("Delete this post");
            l.addView(del);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    st.setText("Deleting...");
                    async(new Work() {
                        public void run() throws Exception {
                            Api.deletePost(id);
                        }
                    }, new Runnable() {
                        public void run() {
                            back.run();
                        }
                    }, null, st);
                }
            });
        }

        l.addView(st);
        l.addView(text("Replies", 14));
        final ArrayList<JSONObject> rPosts = new ArrayList<JSONObject>();
        final ArrayList<String> rItems = new ArrayList<String>();
        final ArrayAdapter<String> rAdapter = adapterFor(rItems);
        ListView rl = new ListView(this);
        rl.setAdapter(rAdapter);
        l.addView(rl, fill());
        final EditText reply = multiline("Write a reply (up to 500 characters)", 500);
        final Button send = button("Reply");
        l.addView(reply);
        l.addView(send);
        go(l, back);

        final Runnable loadReplies = new Runnable() {
            public void run() {
                final JSONArray[] box = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.feed("parent_id=eq." + id + "&order=created_at.asc");
                    }
                }, new Runnable() {
                    public void run() {
                        fillList(box[0], rPosts, rItems, rAdapter);
                    }
                }, null, st);
            }
        };

        like.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final boolean want = !liked[0];
                like.setEnabled(false);
                async(new Work() {
                    public void run() throws Exception {
                        if (want) {
                            Api.like(id);
                        } else {
                            Api.unlike(id);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        liked[0] = want;
                        likes[0] += want ? 1 : -1;
                        relabel.run();
                        like.setEnabled(true);
                    }
                }, new Runnable() {
                    public void run() {
                        like.setEnabled(true);
                    }
                }, st);
            }
        });

        profile.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(author, new Runnable() {
                    public void run() {
                        showPost(p, back);
                    }
                });
            }
        });

        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                back.run();
            }
        });

        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = reply.getText().toString().trim();
                if (t.length() == 0) {
                    return;
                }
                send.setEnabled(false);
                st.setText("Sending...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.post(t, id);
                    }
                }, new Runnable() {
                    public void run() {
                        reply.setText("");
                        send.setEnabled(true);
                        st.setText("");
                        loadReplies.run();
                    }
                }, new Runnable() {
                    public void run() {
                        send.setEnabled(true);
                    }
                }, st);
            }
        });

        rl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long rid) {
                if (position >= 0 && position < rPosts.size()) {
                    showPost(rPosts.get(position), new Runnable() {
                        public void run() {
                            showPost(p, back);
                        }
                    });
                }
            }
        });

        loadReplies.run();
    }

    // ---------- Profile ----------
    private void showProfile(final String name, final Runnable back) {
        LinearLayout l = column();
        l.addView(text("@" + name, 22));
        final TextView info = text("Loading...", 14);
        final TextView st = text("", 13);
        final Button follow = button("Follow");
        final Button edit = button("Edit profile");
        follow.setVisibility(View.GONE);
        edit.setVisibility(View.GONE);
        Button backBtn = button("Back");
        final ArrayList<JSONObject> pPosts = new ArrayList<JSONObject>();
        final ArrayList<String> pItems = new ArrayList<String>();
        final ArrayAdapter<String> pAdapter = adapterFor(pItems);
        ListView pl = new ListView(this);
        pl.setAdapter(pAdapter);
        l.addView(info);
        l.addView(follow);
        l.addView(edit);
        l.addView(backBtn);
        l.addView(st);
        l.addView(pl, fill());
        go(l, back);

        final JSONObject[] prof = new JSONObject[1];
        final JSONArray[] feed = new JSONArray[1];
        final boolean[] following = new boolean[1];
        final int[] followers = new int[1];

        final Runnable render = new Runnable() {
            public void run() {
                JSONObject o = prof[0];
                String dn = str(o, "display_name");
                String bio = str(o, "bio");
                String s = "";
                if (dn.length() > 0) {
                    s += dn + "\n";
                }
                if (bio.length() > 0) {
                    s += bio + "\n";
                }
                s += "followers: " + followers[0] + "   following: "
                        + o.optInt("following", 0) + "   posts: " + o.optInt("posts", 0);
                info.setText(s);
                follow.setText(following[0] ? "Unfollow" : "Follow");
            }
        };

        async(new Work() {
            public void run() throws Exception {
                prof[0] = Api.profile(name);
                if (prof[0] != null) {
                    feed[0] = Api.feed("author_id=eq." + prof[0].getString("id")
                            + "&parent_id=is.null&order=created_at.desc");
                }
            }
        }, new Runnable() {
            public void run() {
                if (prof[0] == null) {
                    info.setText("No such user.");
                    return;
                }
                following[0] = prof[0].optBoolean("i_follow", false);
                followers[0] = prof[0].optInt("followers", 0);
                render.run();
                if (name.equals(Api.username)) {
                    edit.setVisibility(View.VISIBLE);
                } else {
                    follow.setVisibility(View.VISIBLE);
                }
                fillList(feed[0], pPosts, pItems, pAdapter);
            }
        }, null, st);

        follow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                final boolean want = !following[0];
                follow.setEnabled(false);
                async(new Work() {
                    public void run() throws Exception {
                        if (want) {
                            Api.follow(pid);
                        } else {
                            Api.unfollow(pid);
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        following[0] = want;
                        followers[0] += want ? 1 : -1;
                        render.run();
                        follow.setEnabled(true);
                    }
                }, new Runnable() {
                    public void run() {
                        follow.setEnabled(true);
                    }
                }, st);
            }
        });

        edit.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                showEditProfile(prof[0], new Runnable() {
                    public void run() {
                        showProfile(name, back);
                    }
                });
            }
        });

        backBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                back.run();
            }
        });

        pl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long rid) {
                if (position >= 0 && position < pPosts.size()) {
                    showPost(pPosts.get(position), new Runnable() {
                        public void run() {
                            showProfile(name, back);
                        }
                    });
                }
            }
        });
    }

    private void showEditProfile(final JSONObject prof, final Runnable done) {
        LinearLayout l = column();
        l.addView(text("Edit your profile", 20));
        final EditText dn = field("Display name", InputType.TYPE_CLASS_TEXT);
        dn.setText(str(prof, "display_name"));
        dn.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        final EditText bio = multiline("Bio (up to 200 characters)", 200);
        bio.setText(str(prof, "bio"));
        final TextView st = text("", 13);
        final Button save = button("Save");
        Button cancel = button("Cancel");
        l.addView(dn);
        l.addView(bio);
        LinearLayout row = rowOf();
        row.addView(save, weighted());
        row.addView(cancel, weighted());
        l.addView(row);
        l.addView(st);
        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        go(sv, done);

        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String d = dn.getText().toString().trim();
                final String b = bio.getText().toString().trim();
                save.setEnabled(false);
                st.setText("Saving...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.updateProfile(Api.username, d, b);
                    }
                }, new Runnable() {
                    public void run() {
                        done.run();
                    }
                }, new Runnable() {
                    public void run() {
                        save.setEnabled(true);
                    }
                }, st);
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                done.run();
            }
        });
    }
}
EOF

# ---------- Build ----------
"$BT/aapt2" link -o build/base.apk -I "$PLAT/android.jar" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 8 --target-sdk-version 10 \
  --version-code 5 --version-name 0.5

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
