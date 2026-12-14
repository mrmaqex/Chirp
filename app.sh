#!/bin/bash
# Chirp build script. Beta: purple theme, tabs, profiles, settings, search, timelines, photos, videos, certificate checking; sign up, log in, timeline, and posting.
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
PLAT=""
for p in $(ls -d "$SDK"/platforms/android-* | sort -V); do
  if [ -f "$p/android.jar" ]; then PLAT="$p"; fi
done
echo "Using build-tools: $BT"
echo "Using platform:    $PLAT"

rm -rf build out libs assets
mkdir -p build/classes build/dex out libs assets src/app/chirp/old

# ---------- Trusted root certificates (old phones carry a list that is far too old) ----------
CA=/etc/ssl/certs/ca-certificates.crt
if [ ! -s "$CA" ]; then echo "Missing $CA"; exit 1; fi
cp "$CA" assets/cacerts.pem
ls -l assets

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
    android:versionCode="6"
    android:versionName="0.6-beta">
    <uses-sdk android:minSdkVersion="8" android:targetSdkVersion="10" />
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" />
    <application android:label="Chirp" android:theme="@android:style/Theme.NoTitleBar">
        <activity android:name=".MainActivity" android:label="Chirp"
            android:screenOrientation="portrait"
            android:configChanges="orientation|keyboardHidden"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF

# ---------- Http.java: secure connection to Supabase, with certificate checking ----------
cat > src/app/chirp/old/Http.java <<'EOF'
package app.chirp.old;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.List;
import java.util.Vector;

import android.content.res.AssetManager;

import org.bouncycastle.tls.AlertDescription;
import org.bouncycastle.tls.CertificateRequest;
import org.bouncycastle.tls.DefaultTlsClient;
import org.bouncycastle.tls.NameType;
import org.bouncycastle.tls.ProtocolVersion;
import org.bouncycastle.tls.ServerName;
import org.bouncycastle.tls.TlsAuthentication;
import org.bouncycastle.tls.TlsClientProtocol;
import org.bouncycastle.tls.TlsCredentials;
import org.bouncycastle.tls.TlsFatalAlert;
import org.bouncycastle.tls.TlsServerCertificate;
import org.bouncycastle.tls.crypto.TlsCrypto;
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto;

public class Http {

    public static final String HOST = "rlrumclmwgfsaizcdskx.supabase.co";
    public static final String ANON = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJscnVtY2xtd2dmc2FpemNkc2t4Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY5OTIyMjgsImV4cCI6MjExMjU2ODIyOH0.AxYdCB9i1XDhZK0L8aRDSt1okmj4BV4nwGIKC7tafa4";

    private static AssetManager assets;
    private static List<org.bouncycastle.asn1.x509.Certificate> roots;

    public static class Resp {
        public int status;
        public String body = "";
        public byte[] data;
    }

    public static void init(AssetManager am) {
        assets = am;
    }

    private static synchronized List<org.bouncycastle.asn1.x509.Certificate> roots()
            throws IOException {
        if (roots == null) {
            if (assets == null) {
                throw new IOException("Trusted certificate list is missing");
            }
            InputStream in = assets.open("cacerts.pem");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            in.close();
            List<org.bouncycastle.asn1.x509.Certificate> list =
                    Certs.parsePem(new String(bos.toByteArray(), "US-ASCII"));
            if (list.size() == 0) {
                throw new IOException("Trusted certificate list is empty");
            }
            roots = list;
        }
        return roots;
    }

    /** Text (JSON) request. */
    public static Resp request(String method, String path, String bearer, String json,
            String extraHeader) throws IOException {
        byte[] payload = json == null ? null : json.getBytes("UTF-8");
        return raw(method, path, bearer, payload, "application/json", extraHeader, false);
    }

    /** General request. Set binary to true when downloading a picture or video. */
    public static Resp raw(String method, String path, String bearer, byte[] payload,
            String contentType, String extraHeader, boolean binary) throws IOException {
        List<org.bouncycastle.asn1.x509.Certificate> trusted = roots();
        Socket sock = new Socket(HOST, 443);
        try {
            sock.setSoTimeout(60000);
            TlsClientProtocol proto = new TlsClientProtocol(
                    sock.getInputStream(), sock.getOutputStream());
            Client client = new Client(new BcTlsCrypto(new SecureRandom()), trusted);
            try {
                proto.connect(client);
            } catch (IOException e) {
                if (client.certError != null) {
                    throw new IOException("Blocked an insecure connection: " + client.certError);
                }
                throw e;
            }

            StringBuffer h = new StringBuffer();
            h.append(method).append(" ").append(path).append(" HTTP/1.1\r\n");
            h.append("Host: ").append(HOST).append("\r\n");
            h.append("apikey: ").append(ANON).append("\r\n");
            h.append("Authorization: Bearer ").append(bearer != null ? bearer : ANON).append("\r\n");
            h.append("Accept: */*\r\n");
            h.append("Accept-Encoding: identity\r\n");
            if (extraHeader != null) {
                h.append(extraHeader).append("\r\n");
            }
            if (payload != null) {
                h.append("Content-Type: ").append(contentType).append("\r\n");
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
            return parse(all, binary);
        } finally {
            try {
                sock.close();
            } catch (IOException ignore) {
            }
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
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

    private static Resp parse(byte[] b, boolean binary) throws IOException {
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
        r.data = body;
        if (!binary) {
            r.body = new String(body, "UTF-8");
        }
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

    // The TLS client. It only trusts a server whose certificate chain checks out.
    static class Client extends DefaultTlsClient {
        private final List<org.bouncycastle.asn1.x509.Certificate> trusted;
        String certError;

        Client(TlsCrypto crypto, List<org.bouncycastle.asn1.x509.Certificate> trusted) {
            super(crypto);
            this.trusted = trusted;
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
                    org.bouncycastle.tls.Certificate c = serverCertificate.getCertificate();
                    int n = c.getLength();
                    byte[][] der = new byte[n][];
                    for (int i = 0; i < n; i++) {
                        der[i] = c.getCertificateAt(i).getEncoded();
                    }
                    try {
                        Certs.verify(der, HOST, trusted);
                    } catch (IOException e) {
                        certError = e.getMessage();
                        throw new TlsFatalAlert(AlertDescription.bad_certificate);
                    }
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

# ---------- Certs.java: certificate chain checker ----------
cat > src/app/chirp/old/Certs.java <<'EOF'
package app.chirp.old;

import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import org.bouncycastle.asn1.ASN1Encoding;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Certificate;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.Extensions;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.crypto.Digest;
import org.bouncycastle.crypto.digests.SHA1Digest;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.digests.SHA512Digest;
import org.bouncycastle.crypto.params.AsymmetricKeyParameter;
import org.bouncycastle.crypto.signers.ECDSASigner;
import org.bouncycastle.crypto.signers.RSADigestSigner;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.util.encoders.Base64;

/**
 * Checks that a server certificate chain is genuine: it must be for the right host name,
 * every link must be properly signed, and it must end at a trusted root certificate.
 * (The old phone's own certificate list is far too old, so the app carries its own.)
 */
public class Certs {

    static List<Certificate> parsePem(String pem) {
        List<Certificate> out = new ArrayList<Certificate>();
        String begin = "-----BEGIN CERTIFICATE-----";
        String end = "-----END CERTIFICATE-----";
        int p = 0;
        while (true) {
            int a = pem.indexOf(begin, p);
            if (a < 0) {
                break;
            }
            int b = pem.indexOf(end, a);
            if (b < 0) {
                break;
            }
            String b64 = pem.substring(a + begin.length(), b).replaceAll("\\s", "");
            try {
                out.add(Certificate.getInstance(Base64.decode(b64)));
            } catch (Exception ignore) {
            }
            p = b + end.length();
        }
        return out;
    }

    private static Digest digestFor(String oid) {
        if (oid.equals("1.2.840.113549.1.1.11") || oid.equals("1.2.840.10045.4.3.2")) {
            return new SHA256Digest();
        }
        if (oid.equals("1.2.840.113549.1.1.12") || oid.equals("1.2.840.10045.4.3.3")) {
            return new SHA384Digest();
        }
        if (oid.equals("1.2.840.113549.1.1.13") || oid.equals("1.2.840.10045.4.3.4")) {
            return new SHA512Digest();
        }
        if (oid.equals("1.2.840.113549.1.1.5") || oid.equals("1.2.840.10045.4.1")) {
            return new SHA1Digest();
        }
        return null;
    }

    static boolean verifySig(Certificate subject, Certificate issuer) {
        try {
            String oid = subject.getSignatureAlgorithm().getAlgorithm().getId();
            Digest d = digestFor(oid);
            if (d == null) {
                return false;
            }
            byte[] tbs = subject.getTBSCertificate().getEncoded(ASN1Encoding.DER);
            byte[] sig = subject.getSignature().getBytes();
            AsymmetricKeyParameter key = PublicKeyFactory.createKey(issuer.getSubjectPublicKeyInfo());
            if (oid.startsWith("1.2.840.10045.4.")) {
                byte[] h = new byte[d.getDigestSize()];
                d.update(tbs, 0, tbs.length);
                d.doFinal(h, 0);
                ASN1Sequence seq = ASN1Sequence.getInstance(sig);
                BigInteger r = ASN1Integer.getInstance(seq.getObjectAt(0)).getValue();
                BigInteger s = ASN1Integer.getInstance(seq.getObjectAt(1)).getValue();
                ECDSASigner v = new ECDSASigner();
                v.init(false, key);
                return v.verifySignature(h, r, s);
            }
            RSADigestSigner v = new RSADigestSigner(d);
            v.init(false, key);
            v.update(tbs, 0, tbs.length);
            return v.verifySignature(sig);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isCa(Certificate c) {
        try {
            Extensions ex = c.getTBSCertificate().getExtensions();
            if (ex == null) {
                return false;
            }
            BasicConstraints bc = BasicConstraints.fromExtensions(ex);
            return bc != null && bc.isCA();
        } catch (Exception e) {
            return false;
        }
    }

    static boolean hostMatches(Certificate leaf, String host) {
        host = host.toLowerCase();
        try {
            Extensions ex = leaf.getTBSCertificate().getExtensions();
            if (ex == null) {
                return false;
            }
            GeneralNames gns = GeneralNames.fromExtensions(ex, Extension.subjectAlternativeName);
            if (gns == null) {
                return false;
            }
            GeneralName[] names = gns.getNames();
            for (int i = 0; i < names.length; i++) {
                if (names[i].getTagNo() != GeneralName.dNSName) {
                    continue;
                }
                String n = names[i].getName().toString().toLowerCase();
                if (n.equals(host)) {
                    return true;
                }
                if (n.startsWith("*.")) {
                    int dot = host.indexOf('.');
                    if (dot > 0 && host.substring(dot).equals(n.substring(1))) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    /** Throws IOException with a reason if the chain cannot be trusted. */
    static void verify(byte[][] der, String host, List<Certificate> roots) throws IOException {
        if (der == null || der.length == 0) {
            throw new IOException("the server sent no certificate");
        }
        Certificate[] chain = new Certificate[der.length];
        try {
            for (int i = 0; i < der.length; i++) {
                chain[i] = Certificate.getInstance(der[i]);
            }
        } catch (Exception e) {
            throw new IOException("unreadable certificate");
        }
        if (!hostMatches(chain[0], host)) {
            throw new IOException("the certificate is not for " + host);
        }
        Certificate cur = chain[0];
        for (int depth = 0; depth < 6; depth++) {
            for (int i = 0; i < roots.size(); i++) {
                Certificate r = roots.get(i);
                if (cur.getIssuer().equals(r.getSubject()) && verifySig(cur, r)) {
                    return;
                }
            }
            Certificate next = null;
            for (int i = 1; i < chain.length; i++) {
                Certificate c = chain[i];
                if (c != cur && cur.getIssuer().equals(c.getSubject()) && isCa(c)
                        && verifySig(cur, c)) {
                    next = c;
                    break;
                }
            }
            if (next == null) {
                throw new IOException("the certificate chain is not trusted");
            }
            cur = next;
        }
        throw new IOException("the certificate chain is too long");
    }
}
EOF

# ---------- Api.java: accounts, posts, media, search, follows, profiles ----------
cat > src/app/chirp/old/Api.java <<'EOF'
package app.chirp.old;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;

import org.json.JSONArray;
import org.json.JSONObject;

public class Api {

    static String accessToken;
    static String refreshToken;
    static String username;
    static String userId;
    static SharedPreferences prefs;

    static final String MIN = "Prefer: return=minimal";
    static final String FIELDS = "id,author_id,username,body,created_at,like_count,reply_count,"
            + "liked_by_me,parent_id,media_path,media_type";
    static final String PFIELDS = "id,username,display_name,bio,avatar_path,location,website,"
            + "accent,followers,following,posts,i_follow";

    // ---------- session ----------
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
        SharedPreferences.Editor e = prefs.edit();
        e.putString("at", null).putString("rt", null).putString("un", null)
                .putString("uid", null);
        e.commit();
    }

    // ---------- small helpers ----------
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

    static String clean(String q) {
        return q.toLowerCase().replaceAll("[^a-z0-9_]", "");
    }

    // ---------- accounts ----------
    private static void readSession(Http.Resp r, String fallbackName, boolean fetchName)
            throws Exception {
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
        if (fetchName && userId != null) {
            try {
                JSONArray a = getArray("/rest/v1/profiles?select=username&id=eq." + userId);
                if (a.length() > 0) {
                    username = a.getJSONObject(0).getString("username");
                }
            } catch (Exception ignore) {
            }
        }
        save();
    }

    static void signUp(String name, String password, String email) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "signup");
        b.put("username", name);
        b.put("password", password);
        b.put("email", email);
        Http.Resp r = Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
        readSession(r, name, false);
    }

    static void signIn(String id, String password) throws Exception {
        Http.Resp r = loginCall(id, password);
        readSession(r, id, true);
    }

    private static Http.Resp loginCall(String id, String password) throws Exception {
        JSONObject b = new JSONObject();
        b.put("action", "login");
        b.put("id", id);
        b.put("password", password);
        return Http.request("POST", "/functions/v1/chirp-auth", null, b.toString(), null);
    }

    static void verifyPassword(String password) throws Exception {
        Http.Resp r = loginCall(username, password);
        if (r.status != 200) {
            throw new Exception("That password is not correct.");
        }
    }

    static Http.Resp authedRaw(String method, String path, byte[] payload, String ctype,
            String extra, boolean binary) throws Exception {
        if (accessToken == null) {
            throw new Exception("SESSION_EXPIRED");
        }
        Http.Resp r = Http.raw(method, path, accessToken, payload, ctype, extra, binary);
        if (r.status == 401 && refreshToken != null) {
            Http.Resp rr = Http.request("POST", "/auth/v1/token?grant_type=refresh_token", null,
                    "{\"refresh_token\":\"" + refreshToken + "\"}", null);
            if (rr.status == 200) {
                readSession(rr, username, false);
                r = Http.raw(method, path, accessToken, payload, ctype, extra, binary);
            } else {
                logout();
                throw new Exception("SESSION_EXPIRED");
            }
        }
        return r;
    }

    static Http.Resp authed(String method, String path, String json, String extra)
            throws Exception {
        byte[] p = json == null ? null : json.getBytes("UTF-8");
        return authedRaw(method, path, p, "application/json", extra, false);
    }

    static JSONArray getArray(String path) throws Exception {
        Http.Resp r = authed("GET", path, null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        return new JSONArray(r.body);
    }

    static String myId() throws Exception {
        if (userId == null) {
            Http.Resp r = authed("GET", "/auth/v1/user", null, null);
            check(r);
            userId = new JSONObject(r.body).getString("id");
            save();
        }
        return userId;
    }

    static String contactEmail() throws Exception {
        Http.Resp r = authed("GET", "/auth/v1/user", null, null);
        check(r);
        JSONObject m = new JSONObject(r.body).optJSONObject("user_metadata");
        if (m == null || m.isNull("contact_email")) {
            return "";
        }
        return m.optString("contact_email", "");
    }

    static void setContactEmail(String email) throws Exception {
        JSONObject data = new JSONObject();
        data.put("contact_email", email);
        JSONObject b = new JSONObject();
        b.put("data", data);
        check(authed("PUT", "/auth/v1/user", b.toString(), null));
    }

    static void changePassword(String oldPw, String newPw) throws Exception {
        verifyPassword(oldPw);
        JSONObject b = new JSONObject();
        b.put("password", newPw);
        check(authed("PUT", "/auth/v1/user", b.toString(), null));
    }

    static void renameUser(String newName) throws Exception {
        JSONObject o = new JSONObject();
        o.put("username", newName);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
        try {
            JSONObject data = new JSONObject();
            data.put("username", newName);
            JSONObject b = new JSONObject();
            b.put("data", data);
            authed("PUT", "/auth/v1/user", b.toString(), null);
        } catch (Exception ignore) {
        }
        username = newName;
        save();
    }

    static void deleteAccount(String password) throws Exception {
        verifyPassword(password);
        check(authed("POST", "/rest/v1/rpc/delete_my_account", "{}", null));
        logout();
    }

    // ---------- posts ----------
    static JSONArray feed(String view, String filter, int limit, int offset) throws Exception {
        return getArray("/rest/v1/" + view + "?select=" + FIELDS + "&" + filter
                + "&limit=" + limit + "&offset=" + offset);
    }

    static void post(String text, long parentId, String mediaPath, String mediaType)
            throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text);
        if (parentId > 0) {
            o.put("parent_id", parentId);
        }
        if (mediaPath != null) {
            o.put("media_path", mediaPath);
            o.put("media_type", mediaType);
        }
        check(authed("POST", "/rest/v1/posts", o.toString(), MIN));
    }

    static void deletePost(long id) throws Exception {
        check(authed("DELETE", "/rest/v1/posts?id=eq." + id, null, MIN));
    }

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

    // ---------- people ----------
    private static ArrayList<String> names(JSONArray a) throws Exception {
        ArrayList<String> out = new ArrayList<String>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.getJSONObject(i).optJSONObject("profiles");
            if (p != null && p.has("username")) {
                out.add(p.getString("username"));
            }
        }
        return out;
    }

    static ArrayList<String> likedBy(long postId) throws Exception {
        return names(getArray("/rest/v1/likes?select=profiles(username)&post_id=eq." + postId
                + "&order=created_at.desc&limit=100"));
    }

    static ArrayList<String> followersOf(String profileId) throws Exception {
        return names(getArray("/rest/v1/follows?select=profiles!follower_id(username)"
                + "&followee_id=eq." + profileId + "&order=created_at.desc&limit=100"));
    }

    static ArrayList<String> followingOf(String profileId) throws Exception {
        return names(getArray("/rest/v1/follows?select=profiles!followee_id(username)"
                + "&follower_id=eq." + profileId + "&order=created_at.desc&limit=100"));
    }

    static JSONObject profile(String name) throws Exception {
        JSONArray a = getArray("/rest/v1/profile_stats?select=" + PFIELDS + "&username=eq." + name);
        return a.length() > 0 ? a.getJSONObject(0) : null;
    }

    static JSONArray search(String q) throws Exception {
        String c = clean(q);
        return getArray("/rest/v1/profile_stats?select=" + PFIELDS
                + "&or=(username.ilike.*" + c + "*,display_name.ilike.*" + c + "*)"
                + "&order=followers.desc,username.asc&limit=25");
    }

    static JSONArray suggestions() throws Exception {
        return getArray("/rest/v1/profile_stats?select=" + PFIELDS
                + "&i_follow=eq.false&id=neq." + myId()
                + "&order=followers.desc,posts.desc&limit=15");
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

    static void updateProfile(String displayName, String bio, String location, String website,
            String accent) throws Exception {
        JSONObject o = new JSONObject();
        o.put("display_name", displayName);
        o.put("bio", bio);
        o.put("location", location);
        o.put("website", website);
        o.put("accent", accent);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }

    // ---------- pictures and videos ----------
    static String upload(byte[] data, String ext, String mime) throws Exception {
        String path = myId() + "/" + System.currentTimeMillis() + "." + ext;
        check(authedRaw("POST", "/storage/v1/object/media/" + path, data, mime, null, false));
        return path;
    }

    static byte[] download(String objectPath) throws Exception {
        Http.Resp r = Http.raw("GET", "/storage/v1/object/public/media/" + objectPath, null, null,
                null, null, true);
        if (r.status != 200) {
            throw new Exception("Could not load the file (HTTP " + r.status + ")");
        }
        return r.data;
    }

    static void setAvatar(String path) throws Exception {
        JSONObject o = new JSONObject();
        o.put("avatar_path", path == null ? JSONObject.NULL : path);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }
}
EOF

# ---------- MainActivity.java: all screens (purple theme) ----------
cat > src/app/chirp/old/MainActivity.java <<'EOF'
package app.chirp.old;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.ClipboardManager;
import android.text.InputFilter;
import android.text.InputType;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.TimeZone;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    // ---------- purple theme ----------
    static final int BG = 0xFF140B24;
    static final int CARD = 0xFF241640;
    static final int CARD2 = 0xFF33225A;
    static final int ACCENT = 0xFF9B5DE5;
    static final int ACCENT_DARK = 0xFF7440B8;
    static final int TEXT = 0xFFFFFFFF;
    static final int SUB = 0xFFB9A8DA;
    static final int LAV = 0xFFE3D4FF;
    static final int LIKE = 0xFFFF5FA2;

    static final String[] ACCENT_KEYS = { "purple", "blue", "pink", "teal", "orange", "red" };
    static final int[] ACCENT_COLORS = { 0xFF9B5DE5, 0xFF4EA8FF, 0xFFFF5FA2, 0xFF2EC4B6,
            0xFFFFA14A, 0xFFFF5252 };
    static final String[] TIMELINES = { "Everyone", "Following", "Photos & videos", "Most liked" };
    static final String[] SIZES = { "Small", "Medium", "Large" };

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int REQ_PHOTO = 1;
    static final int REQ_CAMERA = 2;
    static final int REQ_VIDEO = 3;
    static final int REQ_AVATAR = 4;
    static final int PAGE = 20;

    private interface Work {
        void run() throws Exception;
    }

    private interface Opener {
        InputStream open() throws IOException;
    }

    private interface Loader {
        ArrayList<String> load() throws Exception;
    }

    private interface Submit {
        void go(String[] values);
    }

    // ---------- state ----------
    private float density;
    private Runnable backAction;
    private final Runnable toHome = new Runnable() {
        public void run() {
            showHome();
        }
    };

    private int timeline;
    private final ArrayList<JSONObject> posts = new ArrayList<JSONObject>();
    private final ArrayList<String> items = new ArrayList<String>();
    private ArrayAdapter<String> adapter;
    private boolean homeLoaded;
    private boolean hasMore;
    private TextView status;
    private Button moreBtn;

    private byte[] pendingData;
    private String pendingType;
    private String pendingExt;
    private String pendingMime;
    private TextView attachLabel;
    private TextView pickErr;
    private Runnable pickDone;
    private File camFile;
    private final HashMap<String, Bitmap> bmpCache = new HashMap<String, Bitmap>();

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        Api.init(this);
        Http.init(getAssets());
        timeline = Api.prefs.getInt("timeline", 0);
        if (Api.accessToken != null && Api.username != null) {
            showHome();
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

    // ==================== look and feel helpers ====================
    private int dp(int v) {
        return (int) (v * density + 0.5f);
    }

    private GradientDrawable box(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Drawable pressable(int normal, int pressed, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, box(pressed, radiusDp));
        s.addState(new int[] {}, box(normal, radiusDp));
        return s;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(TEXT);
        return t;
    }

    private TextView sub(String s, int size) {
        TextView t = text(s, size);
        t.setTextColor(SUB);
        return t;
    }

    private TextView title(String s) {
        TextView t = text(s, 26);
        t.setTextColor(ACCENT);
        t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private Button styled(String s, boolean primary, int size) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(size);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(primary ? TEXT : LAV);
        b.setBackgroundDrawable(pressable(primary ? ACCENT : CARD2,
                primary ? ACCENT_DARK : CARD, 10));
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        return b;
    }

    private Button button(String s) {
        return styled(s, true, 15);
    }

    private Button button2(String s) {
        return styled(s, false, 14);
    }

    private void styleEdit(EditText e) {
        e.setTextColor(TEXT);
        e.setHintTextColor(SUB);
        e.setBackgroundDrawable(box(CARD, 10));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
    }

    private EditText field(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(inputType);
        styleEdit(e);
        return e;
    }

    private EditText multiline(String hint, int max) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setMinLines(2);
        e.setGravity(Gravity.TOP);
        e.setFilters(new InputFilter[] { new InputFilter.LengthFilter(max) });
        styleEdit(e);
        return e;
    }

    private CheckBox checkbox(String s) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setTextColor(SUB);
        return c;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(10), dp(10), dp(10), dp(10));
        l.setBackgroundColor(BG);
        return l;
    }

    private LinearLayout rowOf() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams weighted() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1f);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        return p;
    }

    private LinearLayout.LayoutParams wrapLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(WRAP, WRAP);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        return p;
    }

    private LinearLayout.LayoutParams wide() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.setMargins(0, dp(3), 0, dp(3));
        return p;
    }

    private LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(MATCH, 0, 1f);
    }

    private void add(LinearLayout parent, View v) {
        parent.addView(v, wide());
    }

    private ListView styledList() {
        ListView lv = new ListView(this);
        lv.setCacheColorHint(0);
        lv.setDivider(new ColorDrawable(0));
        lv.setDividerHeight(dp(8));
        lv.setSelector(new ColorDrawable(0x33FFFFFF));
        return lv;
    }

    private int textSize() {
        int s = Api.prefs.getInt("textsize", 1);
        return s == 0 ? 12 : (s == 2 ? 17 : 14);
    }

    private boolean lowData() {
        return Api.prefs.getBoolean("lowdata", false);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private ArrayAdapter<String> adapterFor(ArrayList<String> list) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, list) {
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView t = (TextView) v;
                t.setTextColor(TEXT);
                t.setTextSize(textSize());
                t.setBackgroundDrawable(box(CARD, 10));
                t.setPadding(dp(12), dp(10), dp(12), dp(10));
                return v;
            }
        };
    }

    private ImageView imageView() {
        ImageView iv = new ImageView(this);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setBackgroundColor(CARD);
        iv.setVisibility(View.GONE);
        return iv;
    }

    // ==================== screens and navigation ====================
    private void go(View v, Runnable back) {
        backAction = back;
        setContentView(v);
    }

    private void screen(View content, int tab, Runnable back) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        root.addView(tabBar(tab), new LinearLayout.LayoutParams(MATCH, WRAP));
        go(root, back);
    }

    private View tabBar(int active) {
        LinearLayout bar = rowOf();
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] names = { "Home", "Search", "Me", "Settings" };
        for (int i = 0; i < names.length; i++) {
            final int t = i;
            Button b = styled(names[i], i == active, 13);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openTab(t);
                }
            });
            bar.addView(b, weighted());
        }
        return bar;
    }

    private void openTab(int t) {
        if (t == 0) {
            showHome();
        } else if (t == 1) {
            showSearch();
        } else if (t == 2) {
            showProfile(Api.username, toHome);
        } else {
            showSettings();
        }
    }

    // Runs work in the background, then runs ok (or shows the error and runs fail).
    private void async(final Work w, final Runnable ok, final Runnable fail,
            final TextView err) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    w.run();
                    if (ok != null) {
                        runOnUiThread(ok);
                    }
                } catch (final Throwable ex) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if ("SESSION_EXPIRED".equals(ex.getMessage())) {
                                showLogin();
                                return;
                            }
                            if (err != null) {
                                err.setText(friendly(ex));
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

    private String friendly(Throwable ex) {
        String m = ex.getMessage() == null ? "" : ex.getMessage();
        if (ex instanceof OutOfMemoryError) {
            return "The phone ran out of memory. Try a smaller picture.";
        }
        if (ex instanceof java.net.UnknownHostException) {
            return "Can't reach the server. Check your internet connection.";
        }
        if (ex instanceof java.net.SocketTimeoutException) {
            return "The server took too long to answer. Try again.";
        }
        if (ex instanceof java.net.SocketException) {
            return "The connection was lost. Check your internet and try again.";
        }
        if (m.indexOf("Blocked an insecure connection") >= 0) {
            return m;
        }
        if (m.indexOf("duplicate key") >= 0) {
            return "That is already taken.";
        }
        if (m.indexOf("row-level security") >= 0) {
            return "You are not allowed to do that.";
        }
        if (m.indexOf("check constraint") >= 0) {
            return "That does not fit the rules (too long or not allowed).";
        }
        if (m.length() == 0) {
            return "Something went wrong. Try again.";
        }
        return m;
    }

    // ==================== small utilities ====================
    private static String str(JSONObject o, String key) {
        if (o == null || o.isNull(key)) {
            return "";
        }
        return o.optString(key, "");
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

    private int accentColor(String key) {
        for (int i = 0; i < ACCENT_KEYS.length; i++) {
            if (ACCENT_KEYS[i].equals(key)) {
                return ACCENT_COLORS[i];
            }
        }
        return ACCENT;
    }

    private String describe(JSONObject o) {
        String body = str(o, "body");
        if (body.length() > 160) {
            body = body.substring(0, 160) + "...";
        }
        String mt = str(o, "media_type");
        String tag = "";
        if (mt.equals("photo")) {
            tag = "   [photo]";
        } else if (mt.equals("video")) {
            tag = "   [video]";
        }
        return "@" + str(o, "username") + "   " + timeAgo(str(o, "created_at")) + tag + "\n"
                + body + "\nlikes: " + o.optInt("like_count", 0) + "   replies: "
                + o.optInt("reply_count", 0);
    }

    private String describePerson(JSONObject o) {
        String s = "@" + str(o, "username");
        String dn = str(o, "display_name");
        if (dn.length() > 0) {
            s += "  (" + dn + ")";
        }
        s += "\nfollowers: " + o.optInt("followers", 0) + "   posts: " + o.optInt("posts", 0);
        String bio = str(o, "bio");
        if (bio.length() > 0) {
            if (bio.length() > 80) {
                bio = bio.substring(0, 80) + "...";
            }
            s += "\n" + bio;
        }
        return s;
    }

    private void fillList(JSONArray a, boolean reset, ArrayList<JSONObject> store,
            ArrayList<String> labels, boolean people) {
        if (reset) {
            store.clear();
            labels.clear();
        }
        if (a != null) {
            try {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    store.add(o);
                    labels.add(people ? describePerson(o) : describe(o));
                }
            } catch (Exception ignore) {
            }
        }
    }

    // ==================== pictures and videos ====================
    private Opener uriOpener(final Uri u) {
        return new Opener() {
            public InputStream open() throws IOException {
                return getContentResolver().openInputStream(u);
            }
        };
    }

    private Opener fileOpener(final File f) {
        return new Opener() {
            public InputStream open() throws IOException {
                return new FileInputStream(f);
            }
        };
    }

    private String pathOf(Uri u) {
        if ("file".equals(u.getScheme())) {
            return u.getPath();
        }
        Cursor c = null;
        try {
            c = getContentResolver().query(u, new String[] { MediaStore.Images.Media.DATA },
                    null, null, null);
            if (c != null && c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Exception ignore) {
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    private int exifDegrees(String path) {
        if (path == null) {
            return 0;
        }
        try {
            int o = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            if (o == 6) {
                return 90;
            }
            if (o == 3) {
                return 180;
            }
            if (o == 8) {
                return 270;
            }
        } catch (Exception ignore) {
        }
        return 0;
    }

    private byte[] shrinkPhoto(Opener op, int maxSide, int quality, int degrees)
            throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = op.open();
        try {
            BitmapFactory.decodeStream(in, null, o);
        } finally {
            in.close();
        }
        int big = Math.max(o.outWidth, o.outHeight);
        if (big <= 0) {
            throw new IOException("That is not a picture I can read.");
        }
        int sample = 1;
        while (big / sample > maxSide * 2) {
            sample *= 2;
        }
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        in = op.open();
        Bitmap bmp;
        try {
            bmp = BitmapFactory.decodeStream(in, null, o2);
        } finally {
            in.close();
        }
        if (bmp == null) {
            throw new IOException("That is not a picture I can read.");
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        float scale = Math.min(1f, (float) maxSide / (float) Math.max(w, h));
        Bitmap out = bmp;
        if (scale < 1f || degrees != 0) {
            Matrix m = new Matrix();
            if (scale < 1f) {
                m.postScale(scale, scale);
            }
            if (degrees != 0) {
                m.postRotate(degrees);
            }
            out = Bitmap.createBitmap(bmp, 0, 0, w, h, m, true);
            if (out != bmp) {
                bmp.recycle();
            }
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        out.recycle();
        return bos.toByteArray();
    }

    private byte[] readBytes(Opener op, long max) throws IOException {
        InputStream in = op.open();
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > max) {
                    throw new IOException("That file is too big (limit " + (max / 1024 / 1024)
                            + " MB).");
                }
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    private Bitmap decode(byte[] data, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        int big = Math.max(o.outWidth, o.outHeight);
        int sample = 1;
        while (big / sample > maxSide * 2) {
            sample *= 2;
        }
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o2);
    }

    private void loadImage(final String path, final ImageView iv, final int maxSide,
            final TextView err) {
        Bitmap cached = bmpCache.get(path);
        if (cached != null) {
            iv.setImageBitmap(cached);
            iv.setVisibility(View.VISIBLE);
            return;
        }
        final Bitmap[] holder = new Bitmap[1];
        async(new Work() {
            public void run() throws Exception {
                byte[] d = Api.download(path);
                holder[0] = decode(d, maxSide);
                if (holder[0] == null) {
                    throw new Exception("Could not read that picture.");
                }
            }
        }, new Runnable() {
            public void run() {
                if (bmpCache.size() > 10) {
                    bmpCache.clear();
                }
                bmpCache.put(path, holder[0]);
                iv.setImageBitmap(holder[0]);
                iv.setVisibility(View.VISIBLE);
            }
        }, null, err);
    }

    private void playVideo(final String path, final TextView err) {
        final File[] f = new File[1];
        err.setText("Downloading video...");
        async(new Work() {
            public void run() throws Exception {
                if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
                    throw new Exception("The SD card is not available.");
                }
                byte[] d = Api.download(path);
                File dir = new File(Environment.getExternalStorageDirectory(), "Chirp");
                dir.mkdirs();
                f[0] = new File(dir, path.endsWith(".mp4") ? "play.mp4" : "play.3gp");
                FileOutputStream out = new FileOutputStream(f[0]);
                try {
                    out.write(d);
                } finally {
                    out.close();
                }
            }
        }, new Runnable() {
            public void run() {
                err.setText("");
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(Uri.fromFile(f[0]), "video/*");
                    startActivity(i);
                } catch (Exception e) {
                    err.setText("No video player found on this phone.");
                }
            }
        }, null, err);
    }

    private void pickPhoto(int req) {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(Intent.createChooser(i, "Choose a picture"), req);
        } catch (Exception e) {
            toast("No gallery app found on this phone.");
        }
    }

    private void takePhoto() {
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            toast("The SD card is not available.");
            return;
        }
        try {
            camFile = new File(Environment.getExternalStorageDirectory(), "chirp_cam.jpg");
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, Uri.fromFile(camFile));
            startActivityForResult(i, REQ_CAMERA);
        } catch (Exception e) {
            toast("No camera app found on this phone.");
        }
    }

    private void recordVideo() {
        try {
            Intent i = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
            i.putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0);
            i.putExtra(MediaStore.EXTRA_DURATION_LIMIT, 20);
            i.putExtra(MediaStore.EXTRA_SIZE_LIMIT, 4L * 1024L * 1024L);
            startActivityForResult(i, REQ_VIDEO);
        } catch (Exception e) {
            toast("No video recorder found on this phone.");
        }
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK) {
            return;
        }
        final TextView err = pickErr;
        if (req == REQ_PHOTO || req == REQ_CAMERA) {
            final Opener op;
            final String path;
            if (req == REQ_CAMERA) {
                if (camFile == null) {
                    return;
                }
                op = fileOpener(camFile);
                path = camFile.getAbsolutePath();
            } else {
                if (data == null || data.getData() == null) {
                    return;
                }
                Uri u = data.getData();
                op = uriOpener(u);
                path = pathOf(u);
            }
            if (err != null) {
                err.setText("Preparing the picture...");
            }
            async(new Work() {
                public void run() throws Exception {
                    pendingData = shrinkPhoto(op, 640, 55, exifDegrees(path));
                    pendingType = "photo";
                    pendingExt = "jpg";
                    pendingMime = "image/jpeg";
                }
            }, new Runnable() {
                public void run() {
                    if (err != null) {
                        err.setText("");
                    }
                    showAttachment();
                }
            }, null, err);
        } else if (req == REQ_VIDEO) {
            if (data == null || data.getData() == null) {
                return;
            }
            final Uri u = data.getData();
            if (err != null) {
                err.setText("Preparing the video...");
            }
            async(new Work() {
                public void run() throws Exception {
                    byte[] b = readBytes(uriOpener(u), 5L * 1024L * 1024L);
                    String mime = getContentResolver().getType(u);
                    boolean mp4 = mime != null && mime.indexOf("mp4") >= 0;
                    pendingData = b;
                    pendingType = "video";
                    pendingExt = mp4 ? "mp4" : "3gp";
                    pendingMime = mp4 ? "video/mp4" : "video/3gpp";
                }
            }, new Runnable() {
                public void run() {
                    if (err != null) {
                        err.setText("");
                    }
                    showAttachment();
                }
            }, null, err);
        } else if (req == REQ_AVATAR) {
            if (data == null || data.getData() == null) {
                return;
            }
            final Uri u = data.getData();
            final Runnable done = pickDone;
            if (err != null) {
                err.setText("Uploading your picture...");
            }
            async(new Work() {
                public void run() throws Exception {
                    byte[] b = shrinkPhoto(uriOpener(u), 160, 60, exifDegrees(pathOf(u)));
                    String path = Api.upload(b, "jpg", "image/jpeg");
                    Api.setAvatar(path);
                }
            }, done, null, err);
        }
    }

    private void showAttachment() {
        if (attachLabel == null) {
            return;
        }
        if (pendingData == null) {
            attachLabel.setText("");
            attachLabel.setOnClickListener(null);
            return;
        }
        attachLabel.setText("Attached " + pendingType + " (" + (pendingData.length / 1024)
                + " KB). Tap here to remove it.");
        attachLabel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pendingData = null;
                showAttachment();
            }
        });
    }

    // ==================== log in / create account ====================
    private void showLogin() {
        LinearLayout l = column();
        add(l, title("Chirp"));
        add(l, sub("Log in to continue", 14));
        final EditText user = field("Username or email",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        user.setText(Api.prefs.getString("last_user", ""));
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        CheckBox show = checkbox("Show password");
        show.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                pass.setTransformationMethod(on ? HideReturnsTransformationMethod.getInstance()
                        : PasswordTransformationMethod.getInstance());
            }
        });
        final TextView msg = text("", 14);
        msg.setTextColor(LIKE);
        final Button login = button("Log in");
        final Button toReg = button2("Create a new account");
        add(l, user);
        add(l, pass);
        add(l, show);
        add(l, login);
        add(l, toReg);
        add(l, msg);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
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
                msg.setTextColor(SUB);
                msg.setText("Logging in (takes a few seconds)...");
                runAuth(false, id, p, "", msg, login, toReg);
            }
        });
        toReg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showRegister();
            }
        });
    }

    private void showRegister() {
        LinearLayout l = column();
        add(l, title("Create account"));
        add(l, sub("Pick a username (3 to 20 letters, numbers or underscores) and a password "
                + "(at least 6 characters). The email is optional and stays private.", 13));
        final EditText user = field("Username",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final EditText pass = field("Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText pass2 = field("Repeat password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText email = field("Email (optional)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        CheckBox show = checkbox("Show passwords");
        show.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) {
                android.text.method.TransformationMethod tm = on
                        ? HideReturnsTransformationMethod.getInstance()
                        : PasswordTransformationMethod.getInstance();
                pass.setTransformationMethod(tm);
                pass2.setTransformationMethod(tm);
            }
        });
        final TextView msg = text("", 14);
        msg.setTextColor(LIKE);
        final Button create = button("Create account");
        final Button toLogin = button2("I already have an account");
        add(l, user);
        add(l, pass);
        add(l, pass2);
        add(l, email);
        add(l, show);
        add(l, create);
        add(l, toLogin);
        add(l, msg);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        go(sv, new Runnable() {
            public void run() {
                showLogin();
            }
        });

        create.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String u = user.getText().toString().trim().toLowerCase();
                String p = pass.getText().toString();
                String contact = email.getText().toString().trim();
                msg.setTextColor(LIKE);
                if (!u.matches("[a-z0-9_]{3,20}")) {
                    msg.setText("Username: 3 to 20 letters, numbers or underscores.");
                    return;
                }
                if (p.length() < 6) {
                    msg.setText("Password must be at least 6 characters.");
                    return;
                }
                if (!p.equals(pass2.getText().toString())) {
                    msg.setText("The two passwords are not the same.");
                    return;
                }
                if (contact.length() > 0 && contact.indexOf('@') < 0) {
                    msg.setText("That email does not look right. Leave it empty or fix it.");
                    return;
                }
                msg.setTextColor(SUB);
                msg.setText("Creating your account (takes a few seconds)...");
                runAuth(true, u, p, contact, msg, create, toLogin);
            }
        });
        toLogin.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showLogin();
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
                Api.prefs.edit().putString("last_user", id).commit();
            }
        }, new Runnable() {
            public void run() {
                homeLoaded = false;
                showHome();
            }
        }, new Runnable() {
            public void run() {
                msg.setTextColor(LIKE);
                b1.setEnabled(true);
                b2.setEnabled(true);
            }
        }, msg);
    }

    // ==================== home timeline ====================
    private String feedView() {
        return timeline == 1 ? "post_feed_following" : "post_feed";
    }

    private String feedFilter() {
        String f = "parent_id=is.null";
        if (timeline == 2) {
            return f + "&media_path=not.is.null&order=created_at.desc";
        }
        if (timeline == 3) {
            return f + "&order=like_count.desc,created_at.desc";
        }
        return f + "&order=created_at.desc";
    }

    private String emptyMessage() {
        if (timeline == 1) {
            return "Nothing here yet. Follow some people (try the Search tab).";
        }
        if (timeline == 2) {
            return "No photos or videos yet.";
        }
        return "No posts yet. Be the first!";
    }

    private void showHome() {
        LinearLayout l = column();
        LinearLayout top = rowOf();
        top.addView(title("Chirp"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Button tl = styled(TIMELINES[timeline], false, 12);
        Button refresh = styled("Refresh", false, 12);
        top.addView(tl, wrapLp());
        top.addView(refresh, wrapLp());
        add(l, top);

        final EditText compose = multiline("What's happening? (up to 1000 characters)", 1000);
        add(l, compose);
        attachLabel = sub("", 12);
        add(l, attachLabel);
        LinearLayout row = rowOf();
        Button photo = styled("Photo", false, 13);
        Button camera = styled("Camera", false, 13);
        Button video = styled("Video", false, 13);
        final Button post = styled("Post", true, 14);
        row.addView(photo, weighted());
        row.addView(camera, weighted());
        row.addView(video, weighted());
        row.addView(post, weighted());
        add(l, row);
        status = sub("", 13);
        add(l, status);

        ListView list = styledList();
        moreBtn = styled("Load more", false, 14);
        list.addFooterView(moreBtn);
        adapter = adapterFor(items);
        list.setAdapter(adapter);
        l.addView(list, fill());
        screen(l, 0, null);
        showAttachment();

        moreBtn.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        if (homeLoaded) {
            status.setText(posts.size() == 0 ? emptyMessage() : "");
        } else {
            refreshFeed(true);
        }

        tl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Timeline")
                        .setItems(TIMELINES, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int which) {
                                timeline = which;
                                Api.prefs.edit().putInt("timeline", which).commit();
                                tl.setText(TIMELINES[which]);
                                refreshFeed(true);
                            }
                        }).show();
            }
        });
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed(true);
            }
        });
        moreBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                refreshFeed(false);
            }
        });
        photo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = status;
                pickPhoto(REQ_PHOTO);
            }
        });
        camera.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = status;
                takePhoto();
            }
        });
        video.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = status;
                recordVideo();
            }
        });

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = compose.getText().toString().trim();
                if (t.length() == 0 && pendingData == null) {
                    return;
                }
                final byte[] data = pendingData;
                final String type = pendingType;
                final String ext = pendingExt;
                final String mime = pendingMime;
                post.setEnabled(false);
                status.setText(data != null ? "Uploading (this can take a while)..."
                        : "Posting...");
                async(new Work() {
                    public void run() throws Exception {
                        String mp = null;
                        if (data != null) {
                            mp = Api.upload(data, ext, mime);
                        }
                        Api.post(t, 0, mp, data != null ? type : null);
                    }
                }, new Runnable() {
                    public void run() {
                        compose.setText("");
                        pendingData = null;
                        showAttachment();
                        post.setEnabled(true);
                        status.setText("");
                        refreshFeed(true);
                    }
                }, new Runnable() {
                    public void run() {
                        post.setEnabled(true);
                    }
                }, status);
            }
        });

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < posts.size()) {
                    showPost(posts.get(position), toHome);
                }
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position,
                    long id) {
                if (position >= 0 && position < posts.size()) {
                    rowMenu(posts.get(position));
                }
                return true;
            }
        });
    }

    private void refreshFeed(final boolean reset) {
        final int off = reset ? 0 : posts.size();
        status.setText("Loading...");
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.feed(feedView(), feedFilter(), PAGE, off);
            }
        }, new Runnable() {
            public void run() {
                fillList(box[0], reset, posts, items, false);
                hasMore = box[0].length() >= PAGE;
                moreBtn.setVisibility(hasMore ? View.VISIBLE : View.GONE);
                adapter.notifyDataSetChanged();
                homeLoaded = true;
                status.setText(posts.size() == 0 ? emptyMessage() : "");
            }
        }, null, status);
    }

    private void rowMenu(final JSONObject p) {
        final boolean mine = str(p, "username").equals(Api.username);
        String[] opts = mine ? new String[] { "Copy text", "Open profile", "Delete post" }
                : new String[] { "Copy text", "Open profile" };
        new AlertDialog.Builder(this).setItems(opts, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                if (which == 0) {
                    ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                            .setText(str(p, "body"));
                    toast("Copied");
                } else if (which == 1) {
                    showProfile(str(p, "username"), toHome);
                } else {
                    async(new Work() {
                        public void run() throws Exception {
                            Api.deletePost(p.optLong("id"));
                        }
                    }, new Runnable() {
                        public void run() {
                            refreshFeed(true);
                        }
                    }, null, status);
                }
            }
        }).show();
    }

    // ==================== one post ====================
    private void showPeople(final String title, final Loader loader, final Runnable returnTo,
            final TextView err) {
        final ArrayList<String> out = new ArrayList<String>();
        err.setText("Loading...");
        async(new Work() {
            public void run() throws Exception {
                out.addAll(loader.load());
            }
        }, new Runnable() {
            public void run() {
                err.setText("");
                if (out.size() == 0) {
                    toast("Nobody yet.");
                    return;
                }
                final String[] arr = out.toArray(new String[out.size()]);
                new AlertDialog.Builder(MainActivity.this).setTitle(title)
                        .setItems(arr, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int which) {
                                showProfile(arr[which], returnTo);
                            }
                        }).show();
            }
        }, null, err);
    }

    private void showPost(final JSONObject p, final Runnable back) {
        final long id = p.optLong("id");
        final String author = str(p, "username");
        final boolean mine = author.equals(Api.username);
        final boolean[] liked = { p.optBoolean("liked_by_me", false) };
        final int[] likes = { p.optInt("like_count", 0) };
        final String mpath = str(p, "media_path");
        final String mtype = str(p, "media_type");
        final Runnable reopen = new Runnable() {
            public void run() {
                showPost(p, back);
            }
        };

        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(2), dp(2), dp(2), dp(2));
        add(h, sub("@" + author + "   " + timeAgo(str(p, "created_at")), 14));
        add(h, text(str(p, "body"), textSize() + 4));
        final TextView st = sub("", 13);

        if (mtype.equals("photo")) {
            final ImageView iv = imageView();
            add(h, iv);
            if (lowData()) {
                final Button load = styled("Load photo", false, 14);
                add(h, load);
                load.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        load.setVisibility(View.GONE);
                        loadImage(mpath, iv, 640, st);
                    }
                });
            } else {
                loadImage(mpath, iv, 640, st);
            }
        } else if (mtype.equals("video")) {
            Button play = styled("Play video", true, 15);
            add(h, play);
            play.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    playVideo(mpath, st);
                }
            });
        }

        final Button like = styled("", false, 14);
        final Runnable relabel = new Runnable() {
            public void run() {
                like.setText((liked[0] ? "Unlike" : "Like") + " (" + likes[0] + ")");
                like.setTextColor(liked[0] ? LIKE : LAV);
            }
        };
        relabel.run();
        Button likedBy = styled("Liked by", false, 14);
        Button profile = styled("@" + author, false, 14);
        LinearLayout row1 = rowOf();
        row1.addView(like, weighted());
        row1.addView(likedBy, weighted());
        row1.addView(profile, weighted());
        add(h, row1);

        Button copy = styled("Copy text", false, 14);
        Button backBtn = styled("Back", false, 14);
        LinearLayout row2 = rowOf();
        row2.addView(copy, weighted());
        if (mine) {
            Button del = styled("Delete", false, 14);
            row2.addView(del, weighted());
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(MainActivity.this).setTitle("Delete this post?")
                            .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    st.setText("Deleting...");
                                    async(new Work() {
                                        public void run() throws Exception {
                                            Api.deletePost(id);
                                        }
                                    }, new Runnable() {
                                        public void run() {
                                            homeLoaded = false;
                                            back.run();
                                        }
                                    }, null, st);
                                }
                            }).setNegativeButton("Cancel", null).show();
                }
            });
        }
        row2.addView(backBtn, weighted());
        add(h, row2);
        add(h, st);
        add(h, sub("Replies", 14));

        final ArrayList<JSONObject> rPosts = new ArrayList<JSONObject>();
        final ArrayList<String> rItems = new ArrayList<String>();
        final ArrayAdapter<String> rAdapter = adapterFor(rItems);
        ListView rl = styledList();
        rl.addHeaderView(h, null, false);
        rl.setAdapter(rAdapter);

        final EditText reply = multiline("Write a reply (up to 500 characters)", 500);
        final Button send = styled("Reply", true, 15);
        LinearLayout l = column();
        l.addView(rl, fill());
        add(l, reply);
        add(l, send);
        screen(l, -1, back);

        final Runnable loadReplies = new Runnable() {
            public void run() {
                final JSONArray[] box = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.feed("post_feed", "parent_id=eq." + id
                                + "&order=created_at.asc", 50, 0);
                    }
                }, new Runnable() {
                    public void run() {
                        fillList(box[0], true, rPosts, rItems, false);
                        rAdapter.notifyDataSetChanged();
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
                        homeLoaded = false;
                    }
                }, new Runnable() {
                    public void run() {
                        like.setEnabled(true);
                    }
                }, st);
            }
        });
        likedBy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPeople("Liked by", new Loader() {
                    public ArrayList<String> load() throws Exception {
                        return Api.likedBy(id);
                    }
                }, reopen, st);
            }
        });
        profile.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showProfile(author, reopen);
            }
        });
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setText(str(p, "body"));
                toast("Copied");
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
                        Api.post(t, id, null, null);
                    }
                }, new Runnable() {
                    public void run() {
                        reply.setText("");
                        send.setEnabled(true);
                        st.setText("");
                        homeLoaded = false;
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
                int idx = position - 1;
                if (idx >= 0 && idx < rPosts.size()) {
                    showPost(rPosts.get(idx), reopen);
                }
            }
        });
        loadReplies.run();
    }

    // ==================== profile ====================
    private void showProfile(final String name, final Runnable back) {
        final boolean me = name.equals(Api.username);
        final Runnable reopen = new Runnable() {
            public void run() {
                showProfile(name, back);
            }
        };

        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(2), dp(2), dp(2), dp(2));

        LinearLayout top = rowOf();
        final ImageView avatar = imageView();
        top.addView(avatar, new LinearLayout.LayoutParams(dp(96), dp(96)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(10), 0, 0, 0);
        final TextView nameView = text("@" + name, 22);
        nameView.setTypeface(null, Typeface.BOLD);
        final TextView atView = sub("@" + name, 14);
        names.addView(nameView);
        names.addView(atView);
        top.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(h, top);

        final TextView about = text("Loading...", 14);
        add(h, about);
        final Button postsB = styled("Posts", false, 13);
        final Button followersB = styled("Followers", false, 13);
        final Button followingB = styled("Following", false, 13);
        LinearLayout counts = rowOf();
        counts.addView(postsB, weighted());
        counts.addView(followersB, weighted());
        counts.addView(followingB, weighted());
        add(h, counts);

        final Button follow = styled("Follow", true, 15);
        final Button edit = styled("Edit profile", true, 15);
        follow.setVisibility(View.GONE);
        edit.setVisibility(View.GONE);
        add(h, follow);
        add(h, edit);
        final TextView st = sub("", 13);
        add(h, st);
        add(h, sub("Posts", 14));

        final ArrayList<JSONObject> pPosts = new ArrayList<JSONObject>();
        final ArrayList<String> pItems = new ArrayList<String>();
        final ArrayAdapter<String> pAdapter = adapterFor(pItems);
        ListView pl = styledList();
        pl.addHeaderView(h, null, false);
        pl.setAdapter(pAdapter);
        LinearLayout l = column();
        l.addView(pl, fill());
        screen(l, me ? 2 : -1, back);

        final JSONObject[] prof = new JSONObject[1];
        final JSONArray[] feed = new JSONArray[1];
        final boolean[] following = new boolean[1];
        final int[] followers = new int[1];

        final Runnable render = new Runnable() {
            public void run() {
                JSONObject o = prof[0];
                String dn = str(o, "display_name");
                nameView.setText(dn.length() > 0 ? dn : "@" + name);
                nameView.setTextColor(accentColor(str(o, "accent")));
                String s = "";
                String bio = str(o, "bio");
                String loc = str(o, "location");
                String web = str(o, "website");
                if (bio.length() > 0) {
                    s += bio + "\n";
                }
                if (loc.length() > 0) {
                    s += "Location: " + loc + "\n";
                }
                if (web.length() > 0) {
                    s += "Website: " + web + "\n";
                }
                about.setText(s.length() == 0 ? "No bio yet." : s.trim());
                postsB.setText("Posts " + o.optInt("posts", 0));
                followersB.setText("Followers " + followers[0]);
                followingB.setText("Following " + o.optInt("following", 0));
                follow.setText(following[0] ? "Unfollow" : "Follow");
            }
        };

        async(new Work() {
            public void run() throws Exception {
                prof[0] = Api.profile(name);
                if (prof[0] != null) {
                    feed[0] = Api.feed("post_feed", "author_id=eq." + prof[0].getString("id")
                            + "&parent_id=is.null&order=created_at.desc", PAGE, 0);
                }
            }
        }, new Runnable() {
            public void run() {
                if (prof[0] == null) {
                    about.setText("No such user.");
                    return;
                }
                following[0] = prof[0].optBoolean("i_follow", false);
                followers[0] = prof[0].optInt("followers", 0);
                render.run();
                if (me) {
                    edit.setVisibility(View.VISIBLE);
                } else {
                    follow.setVisibility(View.VISIBLE);
                }
                String ap = str(prof[0], "avatar_path");
                if (ap.length() > 0) {
                    loadImage(ap, avatar, 160, st);
                }
                fillList(feed[0], true, pPosts, pItems, false);
                pAdapter.notifyDataSetChanged();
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
                        homeLoaded = false;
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
                if (prof[0] != null) {
                    showEditProfile(prof[0], reopen);
                }
            }
        });
        followersB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                showPeople("Followers", new Loader() {
                    public ArrayList<String> load() throws Exception {
                        return Api.followersOf(pid);
                    }
                }, reopen, st);
            }
        });
        followingB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (prof[0] == null) {
                    return;
                }
                final String pid = prof[0].optString("id");
                showPeople("Following", new Loader() {
                    public ArrayList<String> load() throws Exception {
                        return Api.followingOf(pid);
                    }
                }, reopen, st);
            }
        });
        pl.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long rid) {
                int idx = position - 1;
                if (idx >= 0 && idx < pPosts.size()) {
                    showPost(pPosts.get(idx), reopen);
                }
            }
        });
    }

    private void reloadEdit(final Runnable done) {
        final JSONObject[] box = new JSONObject[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.profile(Api.username);
            }
        }, new Runnable() {
            public void run() {
                if (box[0] != null) {
                    showEditProfile(box[0], done);
                }
            }
        }, null, status);
    }

    private void showEditProfile(final JSONObject prof, final Runnable done) {
        LinearLayout l = column();
        add(l, title("Edit profile"));

        LinearLayout top = rowOf();
        final ImageView avatar = imageView();
        top.addView(avatar, new LinearLayout.LayoutParams(dp(96), dp(96)));
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        final Button change = styled("Change picture", false, 13);
        final Button remove = styled("Remove picture", false, 13);
        side.addView(change, wide());
        side.addView(remove, wide());
        top.addView(side, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(l, top);
        final TextView st = sub("Changing or removing the picture saves right away.", 12);
        add(l, st);

        final EditText dn = field("Display name", InputType.TYPE_CLASS_TEXT);
        dn.setText(str(prof, "display_name"));
        dn.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        final EditText bio = multiline("Bio (up to 200 characters)", 200);
        bio.setText(str(prof, "bio"));
        final EditText loc = field("Location", InputType.TYPE_CLASS_TEXT);
        loc.setText(str(prof, "location"));
        loc.setFilters(new InputFilter[] { new InputFilter.LengthFilter(40) });
        final EditText web = field("Website",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        web.setText(str(prof, "website"));
        web.setFilters(new InputFilter[] { new InputFilter.LengthFilter(100) });
        add(l, dn);
        add(l, bio);
        add(l, loc);
        add(l, web);

        final String[] accent = { str(prof, "accent").length() == 0 ? "purple"
                : str(prof, "accent") };
        final TextView colorLabel = sub("Profile color: " + accent[0], 14);
        add(l, colorLabel);
        LinearLayout colors = rowOf();
        for (int i = 0; i < ACCENT_KEYS.length; i++) {
            final int idx = i;
            Button c = new Button(this);
            c.setBackgroundDrawable(pressable(ACCENT_COLORS[i], ACCENT_COLORS[i], 8));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    accent[0] = ACCENT_KEYS[idx];
                    colorLabel.setText("Profile color: " + accent[0]);
                }
            });
            colors.addView(c, weighted());
        }
        add(l, colors);

        final Button save = button("Save");
        Button cancel = button2("Cancel");
        add(l, save);
        add(l, cancel);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 2, done);

        String ap = str(prof, "avatar_path");
        if (ap.length() > 0) {
            loadImage(ap, avatar, 160, st);
        }

        change.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = st;
                pickDone = new Runnable() {
                    public void run() {
                        reloadEdit(done);
                    }
                };
                pickPhoto(REQ_AVATAR);
            }
        });
        remove.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Removing...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.setAvatar(null);
                    }
                }, new Runnable() {
                    public void run() {
                        reloadEdit(done);
                    }
                }, null, st);
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String d = dn.getText().toString().trim();
                final String b = bio.getText().toString().trim();
                final String lo = loc.getText().toString().trim();
                final String we = web.getText().toString().trim();
                save.setEnabled(false);
                st.setText("Saving...");
                async(new Work() {
                    public void run() throws Exception {
                        Api.updateProfile(d, b, lo, we, accent[0]);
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

    // ==================== search and discovery ====================
    private void showSearch() {
        LinearLayout l = column();
        add(l, title("Search"));
        final EditText q = field("Search people by name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        Button go = styled("Search", true, 14);
        LinearLayout row = rowOf();
        row.addView(q, new LinearLayout.LayoutParams(0, WRAP, 1f));
        row.addView(go, wrapLp());
        add(l, row);
        final TextView st = sub("", 13);
        add(l, st);

        final ArrayList<JSONObject> people = new ArrayList<JSONObject>();
        final ArrayList<String> labels = new ArrayList<String>();
        final ArrayAdapter<String> pAdapter = adapterFor(labels);
        ListView list = styledList();
        list.setAdapter(pAdapter);
        l.addView(list, fill());
        screen(l, 1, toHome);

        final Runnable back = new Runnable() {
            public void run() {
                showSearch();
            }
        };

        final Runnable runSearch = new Runnable() {
            public void run() {
                final String raw = q.getText().toString().trim();
                final String c = Api.clean(raw);
                if (raw.length() > 0 && c.length() == 0) {
                    st.setText("Use letters and numbers to search.");
                    return;
                }
                st.setText(raw.length() == 0 ? "Loading people you might like..." : "Searching...");
                final JSONArray[] box = new JSONArray[1];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = raw.length() == 0 ? Api.suggestions() : Api.search(raw);
                    }
                }, new Runnable() {
                    public void run() {
                        fillList(box[0], true, people, labels, true);
                        pAdapter.notifyDataSetChanged();
                        if (people.size() == 0) {
                            st.setText(raw.length() == 0 ? "No suggestions right now."
                                    : "Nobody found.");
                        } else {
                            st.setText(raw.length() == 0 ? "People you might like:"
                                    : people.size() + " found:");
                        }
                    }
                }, null, st);
            }
        };

        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                runSearch.run();
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < people.size()) {
                    showProfile(str(people.get(position), "username"), back);
                }
            }
        });
        runSearch.run();
    }

    // ==================== settings ====================
    private void form(String title, String[] hints, int[] types, String[] initial,
            String okLabel, final Submit s) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(10), dp(10), dp(10));
        final EditText[] fs = new EditText[hints.length];
        for (int i = 0; i < hints.length; i++) {
            fs[i] = field(hints[i], types[i]);
            if (initial != null && initial[i] != null) {
                fs[i].setText(initial[i]);
            }
            box.addView(fs[i], wide());
        }
        new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setPositiveButton(okLabel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String[] v = new String[fs.length];
                        for (int i = 0; i < fs.length; i++) {
                            v[i] = fs[i].getText().toString();
                        }
                        s.go(v);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void showSettings() {
        LinearLayout l = column();
        add(l, title("Settings"));
        add(l, sub("Signed in as @" + Api.username, 14));

        add(l, text("Display and data", 16));
        final Button size = styled("Text size: " + SIZES[Api.prefs.getInt("textsize", 1)],
                false, 14);
        final Button low = styled("Low data mode: " + (lowData() ? "ON" : "OFF"), false, 14);
        add(l, size);
        add(l, low);
        add(l, sub("Low data mode loads photos only when you tap them.", 12));

        add(l, text("Account", 16));
        Button rename = styled("Change username", false, 14);
        Button pw = styled("Change password", false, 14);
        Button mail = styled("Contact email", false, 14);
        Button del = styled("Delete my account", false, 14);
        Button out = styled("Log out", true, 15);
        add(l, rename);
        add(l, pw);
        add(l, mail);
        add(l, sub("Your contact email is private. It cannot recover a lost password yet.", 12));
        add(l, del);
        add(l, out);
        final TextView st = sub("", 13);
        add(l, st);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 3, toHome);

        size.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("textsize", 1) + 1) % 3;
                Api.prefs.edit().putInt("textsize", n).commit();
                size.setText("Text size: " + SIZES[n]);
            }
        });
        low.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !lowData();
                Api.prefs.edit().putBoolean("lowdata", on).commit();
                low.setText("Low data mode: " + (on ? "ON" : "OFF"));
            }
        });

        rename.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                form("Change username", new String[] { "New username" },
                        new int[] { InputType.TYPE_CLASS_TEXT
                                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS },
                        new String[] { Api.username }, "Save", new Submit() {
                            public void go(String[] v) {
                                final String n = v[0].trim().toLowerCase();
                                if (!n.matches("[a-z0-9_]{3,20}")) {
                                    st.setText("Username: 3 to 20 letters, numbers or underscores.");
                                    return;
                                }
                                st.setText("Saving...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.renameUser(n);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        toast("Username changed.");
                                        showSettings();
                                    }
                                }, null, st);
                            }
                        });
            }
        });

        pw.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int pt = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
                form("Change password",
                        new String[] { "Current password", "New password", "Repeat new password" },
                        new int[] { pt, pt, pt }, null, "Change", new Submit() {
                            public void go(final String[] v) {
                                if (v[1].length() < 6) {
                                    st.setText("The new password must be at least 6 characters.");
                                    return;
                                }
                                if (!v[1].equals(v[2])) {
                                    st.setText("The two new passwords are not the same.");
                                    return;
                                }
                                st.setText("Changing password...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.changePassword(v[0], v[1]);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        st.setText("");
                                        toast("Password changed.");
                                    }
                                }, null, st);
                            }
                        });
            }
        });

        mail.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Loading...");
                final String[] cur = new String[1];
                async(new Work() {
                    public void run() throws Exception {
                        cur[0] = Api.contactEmail();
                    }
                }, new Runnable() {
                    public void run() {
                        st.setText("");
                        form("Contact email (private)", new String[] { "Email (leave empty to remove)" },
                                new int[] { InputType.TYPE_CLASS_TEXT
                                        | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS },
                                new String[] { cur[0] }, "Save", new Submit() {
                                    public void go(String[] v) {
                                        final String e = v[0].trim();
                                        if (e.length() > 0 && e.indexOf('@') < 0) {
                                            st.setText("That email does not look right.");
                                            return;
                                        }
                                        st.setText("Saving...");
                                        async(new Work() {
                                            public void run() throws Exception {
                                                Api.setContactEmail(e);
                                            }
                                        }, new Runnable() {
                                            public void run() {
                                                st.setText("");
                                                toast("Saved.");
                                            }
                                        }, null, st);
                                    }
                                });
                    }
                }, null, st);
            }
        });

        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                form("Delete account forever", new String[] { "Type your password to confirm" },
                        new int[] { InputType.TYPE_CLASS_TEXT
                                | InputType.TYPE_TEXT_VARIATION_PASSWORD },
                        null, "Delete forever", new Submit() {
                            public void go(final String[] v) {
                                st.setText("Deleting your account...");
                                async(new Work() {
                                    public void run() throws Exception {
                                        Api.deleteAccount(v[0]);
                                    }
                                }, new Runnable() {
                                    public void run() {
                                        homeLoaded = false;
                                        posts.clear();
                                        items.clear();
                                        toast("Your account was deleted.");
                                        showLogin();
                                    }
                                }, null, st);
                            }
                        });
            }
        });

        out.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Api.logout();
                homeLoaded = false;
                posts.clear();
                items.clear();
                pendingData = null;
                showLogin();
            }
        });
    }
}
EOF

# ---------- Build ----------
"$BT/aapt2" link -o build/base.apk -I "$PLAT/android.jar" \
  --manifest AndroidManifest.xml -A assets \
  --min-sdk-version 8 --target-sdk-version 10 \
  --version-code 6 --version-name 0.6-beta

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
du -h out/chirp.apk
echo "Build finished."
