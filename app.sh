#!/bin/bash
# Chirp 0.8 build script: themes, round avatars, photos up to 5 MB, drafts, editing, mentions, undo delete, photo viewer, certificate checking.
set -euo pipefail

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
PLAT=""
for p in $(ls -d "$SDK"/platforms/android-* | sort -V); do
  if [ -f "$p/android.jar" ]; then PLAT="$p"; fi
done
echo "Using build-tools: $BT"
echo "Using platform:    $PLAT"

rm -rf build out libs assets src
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
    android:versionCode="9"
    android:versionName="0.8.1">
    <uses-sdk android:minSdkVersion="8" android:targetSdkVersion="10" />
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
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

    /**
     * General request with automatic retries when the signal drops.
     * Set binary to true when downloading a picture or video.
     */
    public static Resp raw(String method, String path, String bearer, byte[] payload,
            String contentType, String extraHeader, boolean binary) throws IOException {
        int max = method.equals("GET") ? 3 : 2;
        IOException last = null;
        for (int attempt = 1; attempt <= max; attempt++) {
            boolean[] sent = new boolean[1];
            try {
                return once(method, path, bearer, payload, contentType, extraHeader, binary, sent);
            } catch (IOException e) {
                last = e;
                String m = e.getMessage();
                if (m != null && m.startsWith("Blocked an insecure connection")) {
                    throw e;
                }
                boolean safeToRepeat = !sent[0] || method.equals("GET");
                if (!safeToRepeat || attempt == max) {
                    throw e;
                }
                try {
                    Thread.sleep(700L * attempt);
                } catch (InterruptedException ignore) {
                }
            }
        }
        throw last;
    }

    private static Resp once(String method, String path, String bearer, byte[] payload,
            String contentType, String extraHeader, boolean binary, boolean[] sent)
            throws IOException {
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
            sent[0] = true;

            Resp r = readResponse(proto.getInputStream(), binary);
            try {
                proto.close();
            } catch (IOException ignore) {
            }
            return r;
        } finally {
            try {
                sock.close();
            } catch (IOException ignore) {
            }
        }
    }

    private static int headerEnd(byte[] b, int n) {
        for (int i = 0; i + 3 < n; i++) {
            if (b[i] == 13 && b[i + 1] == 10 && b[i + 2] == 13 && b[i + 3] == 10) {
                return i;
            }
        }
        return -1;
    }

    private static String headerValue(String head, String name) {
        String low = head.toLowerCase();
        int i = low.indexOf("\r\n" + name + ":");
        if (i < 0) {
            return null;
        }
        int s = i + 2 + name.length() + 1;
        int e = low.indexOf("\r\n", s);
        if (e < 0) {
            e = low.length();
        }
        return head.substring(s, e).trim();
    }

    private static Resp readResponse(InputStream in, boolean binary) throws IOException {
        byte[] hb = new byte[16384];
        int hn = 0;
        int split = -1;
        while (split < 0) {
            int n = in.read(hb, hn, hb.length - hn);
            if (n < 0) {
                break;
            }
            hn += n;
            split = headerEnd(hb, hn);
            if (split < 0 && hn == hb.length) {
                throw new IOException("Bad response header");
            }
        }
        if (split < 0) {
            throw new IOException("Bad response from server");
        }
        String head = new String(hb, 0, split, "ISO-8859-1");
        Resp r = new Resp();
        int sp = head.indexOf(' ');
        r.status = Integer.parseInt(head.substring(sp + 1, sp + 4));

        int start = split + 4;
        int have = hn - start;
        String te = headerValue(head, "transfer-encoding");
        boolean chunked = te != null && te.toLowerCase().indexOf("chunked") >= 0;
        String cl = headerValue(head, "content-length");
        int length = -1;
        if (cl != null) {
            try {
                length = Integer.parseInt(cl);
            } catch (NumberFormatException ignore) {
            }
        }

        byte[] body;
        if (r.status == 204 || r.status == 304) {
            body = new byte[0];
        } else if (!chunked && length >= 0) {
            // exact size: no extra copies, so big photos fit in a small phone's memory
            body = new byte[length];
            int got = Math.min(have, length);
            System.arraycopy(hb, start, body, 0, got);
            while (got < length) {
                int n = in.read(body, got, length - got);
                if (n < 0) {
                    throw new IOException("The connection dropped before the download finished");
                }
                got += n;
            }
        } else {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (have > 0) {
                bos.write(hb, start, have);
            }
            byte[] buf = new byte[8192];
            try {
                int n;
                while ((n = in.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                }
            } catch (IOException e) {
                if (bos.size() == 0 && have <= 0) {
                    throw e;
                }
            }
            byte[] raw = bos.toByteArray();
            body = chunked ? dechunk(raw) : raw;
        }
        r.data = body;
        if (!binary) {
            r.body = new String(body, "UTF-8");
        }
        return r;
    }

    private static byte[] dechunk(byte[] b) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int p = 0;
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

# ---------- Api.java: accounts, posts, photos, search, follows, profiles, updates ----------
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

    static final int VERSION_CODE = 9;
    static final String VERSION_NAME = "0.8.1";
    static final String BUCKET = "post-images";
    static long lastFresh;

    static final String MIN = "Prefer: return=minimal";
    static final String FIELDS = "id,author_id,username,avatar_path,verified,body,created_at,"
            + "edited_at,like_count,reply_count,views,liked_by_me,parent_id,media_path,media_type";
    static final String PFIELDS = "id,username,display_name,bio,avatar_path,location,website,"
            + "accent,verified,pinned_post_id,created_at,followers,following,posts,i_follow";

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

    private static long expiry(String jwt) {
        try {
            String[] parts = jwt.split("\\.");
            byte[] d = android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE);
            return new JSONObject(new String(d, "UTF-8")).optLong("exp", 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    // Refresh the login a little before it runs out, so you stay logged in.
    private static void ensureFresh() {
        if (accessToken == null || refreshToken == null) {
            return;
        }
        long now = System.currentTimeMillis() / 1000L;
        long exp = expiry(accessToken);
        if (exp == 0L || exp - now > 90L || now - lastFresh < 60L) {
            return;
        }
        lastFresh = now;
        try {
            Http.Resp rr = Http.request("POST", "/auth/v1/token?grant_type=refresh_token", null,
                    "{\"refresh_token\":\"" + refreshToken + "\"}", null);
            if (rr.status == 200) {
                readSession(rr, username, false);
            }
        } catch (Exception ignore) {
        }
    }

    static Http.Resp authedRaw(String method, String path, byte[] payload, String ctype,
            String extra, boolean binary) throws Exception {
        if (accessToken == null) {
            throw new Exception("SESSION_EXPIRED");
        }
        ensureFresh();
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

    static void editPost(long id, String text) throws Exception {
        JSONObject o = new JSONObject();
        o.put("body", text);
        Http.Resp r = authed("PATCH", "/rest/v1/posts?id=eq." + id, o.toString(),
                "Prefer: return=representation");
        check(r);
        if (new JSONArray(r.body).length() == 0) {
            throw new Exception("Posts can only be edited for 15 minutes after posting.");
        }
    }

    static void pinPost(Long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("pinned_post_id", id == null ? JSONObject.NULL : id);
        check(authed("PATCH", "/rest/v1/profiles?id=eq." + myId(), o.toString(), MIN));
    }

    static void recordView(long id) throws Exception {
        JSONObject o = new JSONObject();
        o.put("post_id", id);
        authed("POST", "/rest/v1/rpc/increment_post_views", o.toString(), null);
    }

    static JSONObject getPost(long id) throws Exception {
        JSONArray a = getArray("/rest/v1/post_feed?select=" + FIELDS + "&id=eq." + id);
        return a.length() > 0 ? a.getJSONObject(0) : null;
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
    static String thumbPath(String fullPath) {
        if (fullPath.endsWith(".jpg")) {
            return fullPath.substring(0, fullPath.length() - 4) + "_t.jpg";
        }
        return fullPath;
    }

    static String upload(byte[] data, String ext, String mime) throws Exception {
        String path = myId() + "/" + System.currentTimeMillis() + "." + ext;
        check(authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + path, data, mime,
                null, false));
        return path;
    }

    /** Uploads a small preview and the full photo. Returns the full photo's path. */
    static String uploadPhoto(byte[] full, byte[] thumb) throws Exception {
        String base = myId() + "/" + System.currentTimeMillis();
        check(authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + base + "_t.jpg", thumb,
                "image/jpeg", null, false));
        check(authedRaw("POST", "/storage/v1/object/" + BUCKET + "/" + base + ".jpg", full,
                "image/jpeg", null, false));
        return base + ".jpg";
    }

    static byte[] download(String objectPath) throws Exception {
        Http.Resp r = Http.raw("GET", "/storage/v1/object/public/" + BUCKET + "/" + objectPath,
                null, null, null, null, true);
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

    // ---------- update check ----------
    /** Returns {latestCode, latestName, notes}. */
    static String[] latestVersion() throws Exception {
        Http.Resp r = Http.request("GET", "/rest/v1/app_info?select=key,value", null, null, null);
        if (r.status != 200) {
            throw new Exception(errText(r));
        }
        JSONArray a = new JSONArray(r.body);
        String[] out = { "0", "", "" };
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String k = o.getString("key");
            if (k.equals("latest_version_code")) {
                out[0] = o.getString("value");
            } else if (k.equals("latest_version_name")) {
                out[1] = o.getString("value");
            } else if (k.equals("notes")) {
                out[2] = o.getString("value");
            }
        }
        return out;
    }
}
EOF

# ---------- MainActivity.java: all screens, themes ----------
cat > src/app/chirp/old/MainActivity.java <<'EOF'
package app.chirp.old;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.ExifInterface;
import android.media.MediaScannerConnection;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.MediaStore;
import android.text.ClipboardManager;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.LinkMovementMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.method.TransformationMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {

    // ---------- themes (set by applyTheme) ----------
    static int BG, CARD, CARD2, ACCENT, ACCENT_DARK, TEXT, SUB, LAV, LIKE, ON_ACCENT;
    static final String[] THEMES = { "Purple", "Blue", "Pink", "Green", "Light", "Black" };
    static final String[] SIZES = { "Tiny", "Small", "Medium", "Large", "Huge" };
    static final int[] SIZE_PT = { 11, 13, 15, 17, 20 };
    static final String[] QUALITY = { "Low (small and fast)", "Medium", "High",
            "Original (up to 5 MB)" };

    static final String[] ACCENT_KEYS = { "purple", "blue", "pink", "teal", "orange", "red" };
    static final int[] ACCENT_COLORS = { 0xFF9B5DE5, 0xFF4EA8FF, 0xFFFF5FA2, 0xFF2EC4B6,
            0xFFFFA14A, 0xFFFF5252 };
    static final String[] TIMELINES = { "Everyone", "Following", "Photos & videos", "Most liked" };

    static final String RULES = "1. Be kind. No bullying, hate or threats.\n"
            + "2. No illegal content, and nothing sexual involving children. Ever.\n"
            + "3. No spam, scams or fake accounts.\n"
            + "4. Do not share other people's private information.\n"
            + "5. Only post photos and videos you are allowed to share.\n"
            + "6. The owner can remove posts and ban accounts that break these rules.";

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int REQ_PHOTO = 1;
    static final int REQ_CAMERA = 2;
    static final int REQ_VIDEO = 3;
    static final int REQ_AVATAR = 4;
    static final int PAGE = 20;
    static final long MAX_BYTES = 5L * 1024L * 1024L;

    static void applyTheme(int t) {
        TEXT = 0xFFFFFFFF;
        ON_ACCENT = 0xFFFFFFFF;
        LIKE = 0xFFFF5FA2;
        if (t == 1) {
            BG = 0xFF0B1424; CARD = 0xFF14233F; CARD2 = 0xFF1F3560;
            ACCENT = 0xFF4EA8FF; ACCENT_DARK = 0xFF2F7FCC; SUB = 0xFFA9BEDA; LAV = 0xFFD4E6FF;
        } else if (t == 2) {
            BG = 0xFF24101C; CARD = 0xFF3F1830; CARD2 = 0xFF5A2446;
            ACCENT = 0xFFFF5FA2; ACCENT_DARK = 0xFFCC3F80; SUB = 0xFFDAA9C2; LAV = 0xFFFFD4E6;
            LIKE = 0xFFFFB347;
        } else if (t == 3) {
            BG = 0xFF0B2418; CARD = 0xFF133D28; CARD2 = 0xFF1F5A3B;
            ACCENT = 0xFF3DDC84; ACCENT_DARK = 0xFF2AA866; SUB = 0xFFA9DABF; LAV = 0xFFD4FFE6;
            ON_ACCENT = 0xFF05301A;
        } else if (t == 4) {
            BG = 0xFFF3ECFF; CARD = 0xFFFFFFFF; CARD2 = 0xFFE6D9FF;
            ACCENT = 0xFF8A4BD9; ACCENT_DARK = 0xFF6A32B0; SUB = 0xFF6B5B8C; LAV = 0xFF4B2A8A;
            TEXT = 0xFF1B1030; LIKE = 0xFFE0307E;
        } else if (t == 5) {
            BG = 0xFF000000; CARD = 0xFF14101C; CARD2 = 0xFF241A3A;
            ACCENT = 0xFF9B5DE5; ACCENT_DARK = 0xFF7440B8; SUB = 0xFFB9A8DA; LAV = 0xFFE3D4FF;
        } else {
            BG = 0xFF140B24; CARD = 0xFF241640; CARD2 = 0xFF33225A;
            ACCENT = 0xFF9B5DE5; ACCENT_DARK = 0xFF7440B8; SUB = 0xFFB9A8DA; LAV = 0xFFE3D4FF;
        }
    }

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

    private static class Row {
        ImageView avatar;
        TextView name;
        TextView verified;
        TextView time;
        TextView body;
        TextView tags;
        TextView like;
        TextView meta;
    }

    // ---------- state ----------
    private float density;
    private final Handler handler = new Handler();
    private Runnable backAction;
    private final Runnable toHome = new Runnable() {
        public void run() {
            showHome();
        }
    };

    private int timeline;
    private final ArrayList<JSONObject> posts = new ArrayList<JSONObject>();
    private PostAdapter adapter;
    private boolean homeLoaded;
    private long homeLoadedAt;
    private int homeFirst;
    private boolean hasMore;
    private boolean versionChecked;
    private String updateNote = "";
    private TextView status;
    private ProgressBar spinner;
    private Button moreBtn;
    private TextView undoBar;
    private TextView banner;

    private JSONObject delPost;
    private int delIndex;
    private Runnable delRunnable;

    private byte[] pendingData;
    private byte[] pendingThumb;
    private String pendingType;
    private String pendingExt;
    private String pendingMime;
    private TextView attachLabel;
    private TextView pickErr;
    private Runnable pickDone;
    private File camFile;

    private final HashMap<String, Bitmap> bmpCache = new HashMap<String, Bitmap>();
    private final HashMap<String, Bitmap> avatarCache = new HashMap<String, Bitmap>();
    private final ExecutorService avatarPool = Executors.newSingleThreadExecutor();

    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        Api.init(this);
        Http.init(getAssets());
        applyTheme(Api.prefs.getInt("theme", 0));
        timeline = Api.prefs.getInt("timeline", 0);
        if (Api.accessToken != null && Api.username != null) {
            showHome();
        } else {
            showLogin();
        }
    }

    protected void onPause() {
        flushPendingDelete();
        super.onPause();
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
        b.setTextColor(primary ? ON_ACCENT : LAV);
        b.setBackgroundDrawable(pressable(primary ? ACCENT : CARD2,
                primary ? ACCENT_DARK : CARD, 10));
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        b.setMinHeight(dp(40));
        return b;
    }

    private Button small(String s, boolean primary) {
        Button b = styled(s, primary, 12);
        b.setMinHeight(dp(34));
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        return b;
    }

    // A text line that takes no space while it is empty.
    private class StatusText extends TextView {
        StatusText() {
            super(MainActivity.this);
            setTextSize(13);
            setTextColor(SUB);
            setVisibility(View.GONE);
        }

        public void setText(CharSequence t, TextView.BufferType type) {
            super.setText(t, type);
            setVisibility(t == null || t.length() == 0 ? View.GONE : View.VISIBLE);
        }
    }

    private TextView statusText() {
        return new StatusText();
    }

    private Button button(String s) {
        return styled(s, true, 15);
    }

    private Button button2(String s) {
        return styled(s, false, 14);
    }

    private TextView tag(String s, int color) {
        TextView t = text(s, 10);
        t.setTextColor(0xFFFFFFFF);
        t.setBackgroundDrawable(box(color, 4));
        t.setPadding(dp(5), dp(1), dp(5), dp(1));
        return t;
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
        p.setMargins(0, dp(4), 0, dp(4));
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
        int s = Api.prefs.getInt("textsize", 2);
        return SIZE_PT[s < 0 || s >= SIZE_PT.length ? 2 : s];
    }

    private boolean lowData() {
        return Api.prefs.getBoolean("lowdata", false);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private boolean online() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Exception e) {
            return true;
        }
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
        // Bottom padding so the tab bar isn't hidden by the navigation bar
        // on modern phones (Realme GT 8 Pro etc.) running with old targetSdk.
        int nav = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        if (nav > 0) {
            root.setPadding(0, 0, 0, getResources().getDimensionPixelSize(nav));
        } else {
            root.setPadding(0, 0, 0, dp(20));
        }
        root.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        root.addView(tabBar(tab), new LinearLayout.LayoutParams(MATCH, WRAP));
        go(root, back);
    }

    private View tabBar(int active) {
        LinearLayout bar = rowOf();
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(3), dp(3), dp(3), dp(3));
        String[] names = { "Home", "Search", "Me", "Settings" };
        for (int i = 0; i < names.length; i++) {
            final int t = i;
            Button b = small(names[i], i == active);
            b.setTextSize(13);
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
            return "The phone ran out of memory. Try a smaller picture or a lower photo quality.";
        }
        if (!online()) {
            return "No internet connection.";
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
        if (m.indexOf("exceeded the maximum allowed size") >= 0) {
            return "That file is too big (limit 5 MB).";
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

    private static Date parseTime(String ts) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            return in.parse(ts.substring(0, 19));
        } catch (Exception e) {
            return null;
        }
    }

    private static String timeAgo(String ts) {
        Date d = parseTime(ts);
        if (d == null) {
            return ts;
        }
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
    }

    private static long ageMinutes(String ts) {
        Date d = parseTime(ts);
        if (d == null) {
            return 9999L;
        }
        return (System.currentTimeMillis() - d.getTime()) / 60000L;
    }

    private int accentColor(String key) {
        for (int i = 0; i < ACCENT_KEYS.length; i++) {
            if (ACCENT_KEYS[i].equals(key)) {
                return ACCENT_COLORS[i];
            }
        }
        return ACCENT;
    }

    private String mediaTag(JSONObject o) {
        String mt = str(o, "media_type");
        if (mt.equals("photo")) {
            return "[photo]";
        }
        if (mt.equals("video")) {
            return "[video]";
        }
        return "";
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

    private void fillPosts(JSONArray a, boolean reset, ArrayList<JSONObject> store) {
        if (reset) {
            store.clear();
        }
        if (a == null) {
            return;
        }
        try {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (delPost != null && o.optLong("id") == delPost.optLong("id")) {
                    continue;
                }
                store.add(o);
            }
        } catch (Exception ignore) {
        }
    }

    private void fillPeople(JSONArray a, ArrayList<JSONObject> store, ArrayList<String> labels) {
        store.clear();
        labels.clear();
        if (a == null) {
            return;
        }
        try {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                store.add(o);
                labels.add(describePerson(o));
            }
        } catch (Exception ignore) {
        }
    }

    // Makes @mentions and web links tappable.
    private CharSequence linkify(String body, final Runnable returnTo) {
        SpannableStringBuilder sb = new SpannableStringBuilder(body);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(@[A-Za-z0-9_]{3,20})|(https?://[^\\s]+)").matcher(body);
        while (m.find()) {
            final String hit = m.group();
            ClickableSpan span = new ClickableSpan() {
                public void onClick(View v) {
                    if (hit.startsWith("@")) {
                        showProfile(hit.substring(1).toLowerCase(), returnTo);
                    } else {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(hit)));
                        } catch (Exception e) {
                            toast("No web browser could open that link.");
                        }
                    }
                }

                public void updateDrawState(TextPaint ds) {
                    ds.setColor(ACCENT);
                    ds.setUnderlineText(true);
                }
            };
            sb.setSpan(span, m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    // ==================== round profile pictures ====================
    private Bitmap circle(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint();
        p.setAntiAlias(true);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, null, new Rect(0, 0, size, size), p);
        return out;
    }

    private Bitmap letterAvatar(String name, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint();
        p.setAntiAlias(true);
        p.setColor(ACCENT);
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(0xFFFFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.5f);
        String letter = name.length() > 0 ? name.substring(0, 1).toUpperCase() : "?";
        c.drawText(letter, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2f, p);
        return out;
    }

    private void bindAvatar(final ImageView iv, final String path, final String name,
            final int size) {
        final String key = path.length() > 0 ? path : "letter:" + name;
        iv.setTag(key);
        Bitmap cached = avatarCache.get(key);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageBitmap(letterAvatar(name, size));
        if (path.length() == 0) {
            return;
        }
        avatarPool.execute(new Runnable() {
            public void run() {
                try {
                    File f = new File(getCacheDir(), "av_" + Math.abs(path.hashCode()) + ".jpg");
                    byte[] data;
                    if (f.exists() && f.length() > 0) {
                        data = readBytes(fileOpener(f), MAX_BYTES);
                    } else {
                        data = Api.download(path);
                        FileOutputStream out = new FileOutputStream(f);
                        try {
                            out.write(data);
                        } finally {
                            out.close();
                        }
                    }
                    Bitmap raw = decode(data, size);
                    if (raw == null) {
                        return;
                    }
                    final Bitmap round = circle(raw, size);
                    raw.recycle();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (avatarCache.size() > 40) {
                                avatarCache.clear();
                            }
                            avatarCache.put(key, round);
                            if (key.equals(iv.getTag())) {
                                iv.setImageBitmap(round);
                            }
                        }
                    });
                } catch (Throwable ignore) {
                }
            }
        });
    }

    // ==================== timeline rows ====================
    private class PostAdapter extends ArrayAdapter<JSONObject> {
        PostAdapter(ArrayList<JSONObject> list) {
            super(MainActivity.this, 0, list);
        }

        private View buildRow(Row h) {
            LinearLayout row = rowOf();
            row.setPadding(dp(10), dp(10), dp(10), dp(10));
            row.setBackgroundDrawable(box(CARD, 10));
            h.avatar = new ImageView(MainActivity.this);
            row.addView(h.avatar, new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout col = new LinearLayout(MainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(10), 0, 0, 0);
            LinearLayout head = rowOf();
            h.name = text("", 14);
            h.name.setTypeface(null, Typeface.BOLD);
            h.verified = tag("verified", 0xFF4EA8FF);
            h.time = sub("", 12);
            head.addView(h.name, wrapLp());
            head.addView(h.verified, wrapLp());
            head.addView(h.time, wrapLp());
            col.addView(head);
            h.body = text("", textSize());
            col.addView(h.body);
            h.tags = sub("", 12);
            col.addView(h.tags);
            LinearLayout foot = rowOf();
            h.like = text("", 13);
            h.like.setClickable(true);
            h.like.setBackgroundDrawable(pressable(CARD2, ACCENT_DARK, 8));
            h.like.setPadding(dp(10), dp(6), dp(10), dp(6));
            h.meta = sub("", 12);
            h.meta.setPadding(dp(10), 0, 0, 0);
            h.meta.setGravity(Gravity.CENTER_VERTICAL);
            foot.addView(h.like, wrapLp());
            foot.addView(h.meta, wrapLp());
            col.addView(foot);
            row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
            return row;
        }

        private void bindLike(Row h, JSONObject o) {
            boolean liked = o.optBoolean("liked_by_me", false);
            h.like.setText((liked ? "Liked " : "Like ") + o.optInt("like_count", 0));
            h.like.setTextColor(liked ? LIKE : LAV);
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            final Row h;
            View row = convertView;
            if (row == null) {
                h = new Row();
                row = buildRow(h);
                row.setTag(h);
            } else {
                h = (Row) row.getTag();
            }
            final JSONObject o = getItem(position);
            String uname = str(o, "username");
            bindAvatar(h.avatar, str(o, "avatar_path"), uname, dp(40));
            h.name.setText("@" + uname);
            h.verified.setVisibility(o.optBoolean("verified", false) ? View.VISIBLE : View.GONE);
            String when = timeAgo(str(o, "created_at"));
            if (!str(o, "edited_at").equals("")) {
                when += " (edited)";
            }
            h.time.setText(when);
            String body = str(o, "body");
            if (body.length() > 160) {
                body = body.substring(0, 160) + "...";
            }
            h.body.setText(body);
            h.body.setVisibility(body.length() == 0 ? View.GONE : View.VISIBLE);
            String mt = mediaTag(o);
            h.tags.setText(mt);
            h.tags.setVisibility(mt.length() == 0 ? View.GONE : View.VISIBLE);
            h.meta.setText("replies " + o.optInt("reply_count", 0) + "   views "
                    + o.optInt("views", 0));
            bindLike(h, o);
            h.like.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    final long id = o.optLong("id");
                    final boolean want = !o.optBoolean("liked_by_me", false);
                    final int before = o.optInt("like_count", 0);
                    try {
                        o.put("liked_by_me", want);
                        o.put("like_count", before + (want ? 1 : -1));
                    } catch (Exception ignore) {
                    }
                    bindLike(h, o);
                    async(new Work() {
                        public void run() throws Exception {
                            if (want) {
                                Api.like(id);
                            } else {
                                Api.unlike(id);
                            }
                        }
                    }, null, new Runnable() {
                        public void run() {
                            try {
                                o.put("liked_by_me", !want);
                                o.put("like_count", before);
                            } catch (Exception ignore) {
                            }
                            notifyDataSetChanged();
                        }
                    }, status);
                }
            });
            return row;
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

    private byte[] shrinkPhoto(Opener op, int maxSide, int quality, int degrees, boolean square)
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
        int x = 0;
        int y = 0;
        if (square) {
            int side = Math.min(w, h);
            x = (w - side) / 2;
            y = (h - side) / 2;
            w = side;
            h = side;
        }
        float scale = Math.min(1f, (float) maxSide / (float) Math.max(w, h));
        Bitmap out = bmp;
        if (scale < 1f || degrees != 0 || square) {
            Matrix m = new Matrix();
            if (scale < 1f) {
                m.postScale(scale, scale);
            }
            if (degrees != 0) {
                m.postRotate(degrees);
            }
            out = Bitmap.createBitmap(bmp, x, y, w, h, m, true);
            if (out != bmp) {
                bmp.recycle();
            }
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        out.recycle();
        return bos.toByteArray();
    }

    // Returns {full photo, small preview} according to the photo quality setting.
    private byte[][] preparePhoto(Opener op, int degrees) throws IOException {
        byte[] thumb = shrinkPhoto(op, 640, 55, degrees, false);
        int q = Api.prefs.getInt("photoq", 1);
        byte[] full;
        if (q <= 0) {
            full = thumb;
        } else if (q == 1) {
            full = shrinkPhoto(op, 1024, 70, degrees, false);
        } else if (q == 2) {
            full = shrinkPhoto(op, 1600, 82, degrees, false);
        } else {
            full = null;
            if (degrees == 0) {
                try {
                    byte[] raw = readBytes(op, MAX_BYTES);
                    if (raw.length > 2 && (raw[0] & 0xFF) == 0xFF && (raw[1] & 0xFF) == 0xD8) {
                        full = raw;
                    }
                } catch (IOException tooBigOrUnreadable) {
                    full = null;
                }
            }
            if (full == null) {
                full = shrinkPhoto(op, 1600, 82, degrees, false);
            }
        }
        return new byte[][] { full, thumb };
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
                if (bmpCache.size() > 6) {
                    bmpCache.clear();
                }
                bmpCache.put(path, holder[0]);
                iv.setImageBitmap(holder[0]);
                iv.setVisibility(View.VISIBLE);
            }
        }, null, err);
    }

    // Loads the small preview; if an old post has none, loads the full photo instead.
    private void loadPreview(final String fullPath, final ImageView iv, final TextView err) {
        final String thumb = Api.thumbPath(fullPath);
        Bitmap cached = bmpCache.get(thumb);
        if (cached != null) {
            iv.setImageBitmap(cached);
            iv.setVisibility(View.VISIBLE);
            return;
        }
        final Bitmap[] holder = new Bitmap[1];
        async(new Work() {
            public void run() throws Exception {
                byte[] d;
                try {
                    d = Api.download(thumb);
                } catch (Exception missing) {
                    d = Api.download(fullPath);
                }
                holder[0] = decode(d, 640);
                if (holder[0] == null) {
                    throw new Exception("Could not read that picture.");
                }
            }
        }, new Runnable() {
            public void run() {
                if (bmpCache.size() > 6) {
                    bmpCache.clear();
                }
                bmpCache.put(thumb, holder[0]);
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

    // Full-screen photo with zoom buttons and a Save button.
    private void showViewer(final String path, final Runnable back) {
        LinearLayout l = column();
        final TextView st = sub("Downloading the photo...", 13);
        add(l, st);
        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.MATRIX);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(iv);
        ScrollView sv = new ScrollView(this);
        sv.addView(hs);
        l.addView(sv, fill());
        Button zoomOut = styled("Zoom -", false, 14);
        Button zoomIn = styled("Zoom +", false, 14);
        final Button save = styled("Save", true, 14);
        Button close = styled("Back", false, 14);
        LinearLayout row = rowOf();
        row.addView(zoomOut, weighted());
        row.addView(zoomIn, weighted());
        row.addView(save, weighted());
        row.addView(close, weighted());
        add(l, row);
        go(l, back);

        final byte[][] data = new byte[1][];
        final Bitmap[] base = new Bitmap[1];
        final Bitmap[] shown = new Bitmap[1];
        final int[] zoom = { 1 };
        final int screenW = getResources().getDisplayMetrics().widthPixels;

        final Runnable render = new Runnable() {
            public void run() {
                if (base[0] == null) {
                    return;
                }
                int tw = Math.min(screenW * zoom[0], 1800);
                int th = Math.round((float) base[0].getHeight() * tw / base[0].getWidth());
                Bitmap next = Bitmap.createScaledBitmap(base[0], tw, th, true);
                iv.setImageBitmap(next);
                if (shown[0] != null && shown[0] != base[0]) {
                    shown[0].recycle();
                }
                shown[0] = next;
            }
        };

        async(new Work() {
            public void run() throws Exception {
                data[0] = Api.download(path);
                base[0] = decode(data[0], 1400);
                if (base[0] == null) {
                    throw new Exception("Could not read that picture.");
                }
            }
        }, new Runnable() {
            public void run() {
                st.setText("");
                render.run();
            }
        }, null, st);

        zoomIn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (zoom[0] < 4) {
                    zoom[0]++;
                    render.run();
                }
            }
        });
        zoomOut.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (zoom[0] > 1) {
                    zoom[0]--;
                    render.run();
                }
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (data[0] == null) {
                    return;
                }
                st.setText("Saving...");
                final File[] out = new File[1];
                async(new Work() {
                    public void run() throws Exception {
                        if (!Environment.MEDIA_MOUNTED.equals(
                                Environment.getExternalStorageState())) {
                            throw new Exception("The SD card is not available.");
                        }
                        File dir = new File(Environment.getExternalStorageDirectory(), "Chirp");
                        dir.mkdirs();
                        out[0] = new File(dir, "chirp_" + System.currentTimeMillis() + ".jpg");
                        FileOutputStream fo = new FileOutputStream(out[0]);
                        try {
                            fo.write(data[0]);
                        } finally {
                            fo.close();
                        }
                    }
                }, new Runnable() {
                    public void run() {
                        st.setText("Saved to the Chirp folder.");
                        try {
                            MediaScannerConnection.scanFile(MainActivity.this,
                                    new String[] { out[0].getAbsolutePath() }, null, null);
                        } catch (Exception ignore) {
                        }
                    }
                }, null, st);
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                back.run();
            }
        });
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
                    byte[][] pair = preparePhoto(op, exifDegrees(path));
                    pendingData = pair[0];
                    pendingThumb = pair[1];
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
                    byte[] b = readBytes(uriOpener(u), MAX_BYTES);
                    String mime = getContentResolver().getType(u);
                    boolean mp4 = mime != null && mime.indexOf("mp4") >= 0;
                    pendingData = b;
                    pendingThumb = null;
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
                    byte[] b = shrinkPhoto(uriOpener(u), 200, 70, exifDegrees(pathOf(u)), true);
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
                pendingThumb = null;
                showAttachment();
            }
        });
    }

    // ==================== drafts ====================
    private ArrayList<String> loadDrafts() {
        ArrayList<String> out = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(Api.prefs.getString("drafts", "[]"));
            for (int i = 0; i < a.length(); i++) {
                out.add(a.getString(i));
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    private void saveDrafts(ArrayList<String> list) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < list.size(); i++) {
            a.put(list.get(i));
        }
        Api.prefs.edit().putString("drafts", a.toString()).commit();
    }

    private void draftsDialog(final EditText compose) {
        final ArrayList<String> drafts = loadDrafts();
        String[] labels = new String[drafts.size() + 1];
        labels[0] = "+ Save what I wrote as a draft";
        for (int i = 0; i < drafts.size(); i++) {
            String d = drafts.get(i).replace('\n', ' ');
            labels[i + 1] = d.length() > 40 ? d.substring(0, 40) + "..." : d;
        }
        new AlertDialog.Builder(this).setTitle("Drafts")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            String t = compose.getText().toString().trim();
                            if (t.length() == 0) {
                                toast("Write something first.");
                                return;
                            }
                            drafts.add(0, t);
                            while (drafts.size() > 20) {
                                drafts.remove(drafts.size() - 1);
                            }
                            saveDrafts(drafts);
                            compose.setText("");
                            toast("Draft saved.");
                        } else {
                            compose.setText(drafts.get(which - 1));
                            drafts.remove(which - 1);
                            saveDrafts(drafts);
                        }
                    }
                }).show();
    }

    // ==================== undo for deleting a post ====================
    private void flushPendingDelete() {
        if (delRunnable != null) {
            handler.removeCallbacks(delRunnable);
            Runnable r = delRunnable;
            delRunnable = null;
            r.run();
        }
    }

    private void deleteWithUndo(final JSONObject p) {
        flushPendingDelete();
        final long id = p.optLong("id");
        delPost = p;
        delIndex = posts.indexOf(p);
        if (delIndex >= 0) {
            posts.remove(delIndex);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        delRunnable = new Runnable() {
            public void run() {
                delPost = null;
                delRunnable = null;
                refreshUndoBar();
                async(new Work() {
                    public void run() throws Exception {
                        Api.deletePost(id);
                    }
                }, null, null, null);
            }
        };
        handler.postDelayed(delRunnable, 5000);
        refreshUndoBar();
    }

    private void undoDelete() {
        if (delRunnable == null || delPost == null) {
            return;
        }
        handler.removeCallbacks(delRunnable);
        delRunnable = null;
        int at = delIndex >= 0 ? Math.min(delIndex, posts.size()) : 0;
        posts.add(at, delPost);
        delPost = null;
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        refreshUndoBar();
    }

    private void refreshUndoBar() {
        if (undoBar == null) {
            return;
        }
        undoBar.setVisibility(delPost != null ? View.VISIBLE : View.GONE);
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
                TransformationMethod tm = on ? HideReturnsTransformationMethod.getInstance()
                        : PasswordTransformationMethod.getInstance();
                pass.setTransformationMethod(tm);
                pass2.setTransformationMethod(tm);
            }
        });
        final CheckBox agree = checkbox("I have read and agree to the rules");
        Button rules = button2("Read the rules");
        final TextView msg = text("", 14);
        msg.setTextColor(LIKE);
        final Button create = button("Create account");
        final Button toLogin = button2("I already have an account");
        add(l, user);
        add(l, pass);
        add(l, pass2);
        add(l, email);
        add(l, show);
        add(l, rules);
        add(l, agree);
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

        rules.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Chirp rules")
                        .setMessage(RULES).setPositiveButton("OK", null).show();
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
                if (!agree.isChecked()) {
                    msg.setText("Please read and agree to the rules first.");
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

    private void showBanner() {
        if (banner == null) {
            return;
        }
        String msg = "";
        if (!online()) {
            msg = "No internet connection. Check your Wi-Fi or mobile data.";
        } else if (updateNote.length() > 0) {
            msg = updateNote;
        }
        banner.setText(msg);
        banner.setVisibility(msg.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void checkVersion() {
        if (versionChecked) {
            return;
        }
        versionChecked = true;
        final String[][] box = new String[1][];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.latestVersion();
            }
        }, new Runnable() {
            public void run() {
                try {
                    if (Integer.parseInt(box[0][0]) > Api.VERSION_CODE) {
                        updateNote = "New version " + box[0][1]
                                + " is available. Get it from the Chirp releases page.";
                        showBanner();
                    }
                } catch (Exception ignore) {
                }
            }
        }, null, null);
    }

    private void showHome() {
        LinearLayout l = column();
        banner = text("", 13);
        banner.setTextColor(0xFFFFFFFF);
        banner.setBackgroundDrawable(box(0xFFCC3F80, 8));
        banner.setPadding(dp(10), dp(6), dp(10), dp(6));
        banner.setVisibility(View.GONE);
        add(l, banner);

        LinearLayout top = rowOf();
        TextView logo = title("Chirp");
        logo.setTextSize(22);
        top.addView(logo, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Button tl = small(TIMELINES[timeline], false);
        Button refresh = small("Refresh", false);
        Button newPost = small("+ Post", true);
        top.addView(tl, wrapLp());
        top.addView(refresh, wrapLp());
        top.addView(newPost, wrapLp());
        l.addView(top, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout statusRow = rowOf();
        spinner = new ProgressBar(this, null, android.R.attr.progressBarStyleSmall);
        spinner.setVisibility(View.GONE);
        status = statusText();
        statusRow.addView(spinner, new LinearLayout.LayoutParams(dp(18), dp(18)));
        statusRow.addView(status, wrapLp());
        l.addView(statusRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        final ListView list = styledList();
        moreBtn = styled("Load more", false, 14);
        list.addFooterView(moreBtn);
        adapter = new PostAdapter(posts);
        list.setAdapter(adapter);
        l.addView(list, fill());
        undoBar = text("Post deleted. Tap here to undo.", 14);
        undoBar.setBackgroundDrawable(box(CARD2, 8));
        undoBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        undoBar.setTextColor(LAV);
        undoBar.setVisibility(View.GONE);
        undoBar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                undoDelete();
            }
        });
        add(l, undoBar);
        screen(l, 0, null);
        showBanner();
        refreshUndoBar();

        moreBtn.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        boolean stale = System.currentTimeMillis() - homeLoadedAt > 60000L;
        if (!homeLoaded || stale) {
            refreshFeed(true);
        } else {
            status.setText(posts.size() == 0 ? emptyMessage() : "");
            list.setSelection(homeFirst);
        }

        newPost.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showCompose();
            }
        });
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
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < posts.size()) {
                    homeFirst = list.getFirstVisiblePosition();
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

    // Writing a post gets its own screen, so the timeline can use the whole display.
    private void showCompose() {
        LinearLayout l = column();
        LinearLayout top = rowOf();
        TextView heading = title("New post");
        heading.setTextSize(22);
        top.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1f));
        Button cancel = small("Cancel", false);
        top.addView(cancel, wrapLp());
        l.addView(top, new LinearLayout.LayoutParams(MATCH, WRAP));

        final EditText compose = multiline("What's happening? (up to 1000 characters)", 1000);
        compose.setMinLines(5);
        compose.setText(Api.prefs.getString("draft_cur", ""));
        add(l, compose);
        final TextView counter = sub(compose.getText().length() + "/1000", 11);
        counter.setGravity(Gravity.RIGHT);
        add(l, counter);
        final LinearLayout mentionBox = rowOf();
        mentionBox.setVisibility(View.GONE);
        add(l, mentionBox);
        attachLabel = statusText();
        attachLabel.setTextSize(12);
        add(l, attachLabel);

        LinearLayout row = rowOf();
        Button photo = styled("Photo", false, 13);
        Button camera = styled("Camera", false, 13);
        Button video = styled("Video", false, 13);
        Button drafts = styled("Drafts", false, 13);
        row.addView(photo, weighted());
        row.addView(camera, weighted());
        row.addView(video, weighted());
        row.addView(drafts, weighted());
        add(l, row);
        final Button post = styled("Post", true, 16);
        add(l, post);
        final TextView cstatus = statusText();
        add(l, cstatus);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 0, toHome);
        showAttachment();

        compose.addTextChangedListener(new TextWatcher() {
            private Runnable pending;

            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                counter.setText(s.length() + "/1000");
                Api.prefs.edit().putString("draft_cur", s.toString()).commit();
                String t = s.toString();
                int pos = compose.getSelectionStart();
                if (pos < 0 || pos > t.length()) {
                    pos = t.length();
                }
                String before = t.substring(0, pos);
                final int at = before.lastIndexOf('@');
                String token = null;
                if (at >= 0 && (at == 0 || Character.isWhitespace(before.charAt(at - 1)))) {
                    String cand = before.substring(at + 1);
                    if (cand.matches("[A-Za-z0-9_]{1,20}")) {
                        token = cand.toLowerCase();
                    }
                }
                if (pending != null) {
                    handler.removeCallbacks(pending);
                }
                if (token == null) {
                    mentionBox.setVisibility(View.GONE);
                    return;
                }
                final String tok = token;
                pending = new Runnable() {
                    public void run() {
                        final JSONArray[] box = new JSONArray[1];
                        async(new Work() {
                            public void run() throws Exception {
                                box[0] = Api.search(tok);
                            }
                        }, new Runnable() {
                            public void run() {
                                mentionBox.removeAllViews();
                                try {
                                    for (int i = 0; i < box[0].length() && i < 3; i++) {
                                        final String name = box[0].getJSONObject(i)
                                                .getString("username");
                                        Button b = styled("@" + name, false, 12);
                                        b.setOnClickListener(new View.OnClickListener() {
                                            public void onClick(View v) {
                                                String cur = compose.getText().toString();
                                                int p = Math.min(compose.getSelectionStart(),
                                                        cur.length());
                                                if (p < at) {
                                                    p = cur.length();
                                                }
                                                String next = cur.substring(0, at) + "@" + name
                                                        + " " + cur.substring(p);
                                                compose.setText(next);
                                                compose.setSelection(Math.min(next.length(),
                                                        at + name.length() + 2));
                                                mentionBox.setVisibility(View.GONE);
                                            }
                                        });
                                        mentionBox.addView(b, weighted());
                                    }
                                } catch (Exception ignore) {
                                }
                                mentionBox.setVisibility(mentionBox.getChildCount() > 0
                                        ? View.VISIBLE : View.GONE);
                            }
                        }, null, null);
                    }
                };
                handler.postDelayed(pending, 450);
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showHome();
            }
        });
        photo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = cstatus;
                pickPhoto(REQ_PHOTO);
            }
        });
        camera.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = cstatus;
                takePhoto();
            }
        });
        video.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pickErr = cstatus;
                recordVideo();
            }
        });
        drafts.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                draftsDialog(compose);
            }
        });

        post.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final String t = compose.getText().toString().trim();
                if (t.length() == 0 && pendingData == null) {
                    return;
                }
                final byte[] data = pendingData;
                final byte[] thumb = pendingThumb;
                final String type = pendingType;
                final String ext = pendingExt;
                final String mime = pendingMime;
                post.setEnabled(false);
                cstatus.setText(data != null ? "Uploading (this can take a while)..."
                        : "Posting...");
                async(new Work() {
                    public void run() throws Exception {
                        String mp = null;
                        if (data != null) {
                            mp = thumb != null ? Api.uploadPhoto(data, thumb)
                                    : Api.upload(data, ext, mime);
                        }
                        Api.post(t, 0, mp, data != null ? type : null);
                    }
                }, new Runnable() {
                    public void run() {
                        Api.prefs.edit().putString("draft_cur", "").commit();
                        pendingData = null;
                        pendingThumb = null;
                        homeLoaded = false;
                        showHome();
                    }
                }, new Runnable() {
                    public void run() {
                        post.setEnabled(true);
                    }
                }, cstatus);
            }
        });
    }

    private void refreshFeed(final boolean reset) {
        final int off = reset ? 0 : posts.size();
        status.setText("Loading...");
        spinner.setVisibility(View.VISIBLE);
        showBanner();
        final JSONArray[] box = new JSONArray[1];
        async(new Work() {
            public void run() throws Exception {
                box[0] = Api.feed(feedView(), feedFilter(), PAGE, off);
            }
        }, new Runnable() {
            public void run() {
                fillPosts(box[0], reset, posts);
                hasMore = box[0].length() >= PAGE;
                moreBtn.setVisibility(hasMore ? View.VISIBLE : View.GONE);
                adapter.notifyDataSetChanged();
                homeLoaded = true;
                homeLoadedAt = System.currentTimeMillis();
                spinner.setVisibility(View.GONE);
                status.setText(posts.size() == 0 ? emptyMessage() : "");
                showBanner();
                checkVersion();
            }
        }, new Runnable() {
            public void run() {
                spinner.setVisibility(View.GONE);
                showBanner();
            }
        }, status);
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
                    deleteWithUndo(p);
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

        LinearLayout who = rowOf();
        ImageView av = new ImageView(this);
        bindAvatar(av, str(p, "avatar_path"), author, dp(44));
        who.addView(av, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout whoText = new LinearLayout(this);
        whoText.setOrientation(LinearLayout.VERTICAL);
        whoText.setPadding(dp(10), 0, 0, 0);
        LinearLayout nameRow = rowOf();
        TextView nm = text("@" + author, 16);
        nm.setTypeface(null, Typeface.BOLD);
        nameRow.addView(nm, wrapLp());
        if (p.optBoolean("verified", false)) {
            nameRow.addView(tag("verified", 0xFF4EA8FF), wrapLp());
        }
        whoText.addView(nameRow);
        String when = timeAgo(str(p, "created_at"));
        if (!str(p, "edited_at").equals("")) {
            when += " (edited)";
        }
        whoText.addView(sub(when + "   views " + p.optInt("views", 0), 12));
        who.addView(whoText, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(h, who);

        final TextView bodyView = text("", textSize() + 4);
        bodyView.setText(linkify(str(p, "body"), reopen));
        bodyView.setMovementMethod(LinkMovementMethod.getInstance());
        add(h, bodyView);
        final TextView st = statusText();

        if (mtype.equals("photo")) {
            final ImageView iv = imageView();
            add(h, iv);
            if (lowData()) {
                final Button load = styled("Load photo", false, 14);
                add(h, load);
                load.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        load.setVisibility(View.GONE);
                        loadPreview(mpath, iv, st);
                    }
                });
            } else {
                loadPreview(mpath, iv, st);
            }
            Button full = styled("View full photo", false, 14);
            add(h, full);
            full.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showViewer(mpath, reopen);
                }
            });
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
        row2.addView(backBtn, weighted());
        add(h, row2);

        if (mine) {
            LinearLayout row3 = rowOf();
            final boolean canEdit = ageMinutes(str(p, "created_at")) < 15;
            Button edit = styled(canEdit ? "Edit" : "Edit (15 min over)", false, 13);
            edit.setEnabled(canEdit);
            final Button pin = styled("Pin to profile", false, 13);
            Button del = styled("Delete", false, 13);
            row3.addView(edit, weighted());
            row3.addView(pin, weighted());
            row3.addView(del, weighted());
            add(h, row3);

            edit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    final EditText et = multiline("Your post", 1000);
                    et.setText(str(p, "body"));
                    LinearLayout box = new LinearLayout(MainActivity.this);
                    box.setPadding(dp(10), dp(10), dp(10), dp(10));
                    box.addView(et, new LinearLayout.LayoutParams(MATCH, WRAP));
                    new AlertDialog.Builder(MainActivity.this).setTitle("Edit post").setView(box)
                            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    final String nt = et.getText().toString().trim();
                                    if (nt.length() == 0 && mpath.length() == 0) {
                                        st.setText("A post cannot be empty.");
                                        return;
                                    }
                                    st.setText("Saving...");
                                    async(new Work() {
                                        public void run() throws Exception {
                                            Api.editPost(id, nt);
                                        }
                                    }, new Runnable() {
                                        public void run() {
                                            try {
                                                p.put("body", nt);
                                                p.put("edited_at", "2000-01-01T00:00:00");
                                            } catch (Exception ignore) {
                                            }
                                            homeLoaded = false;
                                            reopen.run();
                                        }
                                    }, null, st);
                                }
                            }).setNegativeButton("Cancel", null).show();
                }
            });
            pin.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    st.setText("Pinning...");
                    async(new Work() {
                        public void run() throws Exception {
                            Api.pinPost(Long.valueOf(id));
                        }
                    }, new Runnable() {
                        public void run() {
                            st.setText("Pinned to the top of your profile.");
                        }
                    }, null, st);
                }
            });
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(MainActivity.this).setTitle("Delete this post?")
                            .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    deleteWithUndo(p);
                                    back.run();
                                }
                            }).setNegativeButton("Cancel", null).show();
                }
            });
        }

        add(h, st);
        add(h, sub("Replies", 14));

        final ArrayList<JSONObject> rPosts = new ArrayList<JSONObject>();
        ListView rl = styledList();
        rl.addHeaderView(h, null, false);
        final PostAdapter rAdapter = new PostAdapter(rPosts);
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
                        fillPosts(box[0], true, rPosts);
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
                        try {
                            p.put("liked_by_me", want);
                            p.put("like_count", likes[0]);
                        } catch (Exception ignore) {
                        }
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
        async(new Work() {
            public void run() throws Exception {
                Api.recordView(id);
            }
        }, null, null, null);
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
        final ImageView avatar = new ImageView(this);
        bindAvatar(avatar, "", name, dp(72));
        top.addView(avatar, new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(10), 0, 0, 0);
        final TextView nameView = text("@" + name, 20);
        nameView.setTypeface(null, Typeface.BOLD);
        final TextView atView = sub("@" + name, 14);
        final LinearLayout badgeRow = rowOf();
        names.addView(nameView);
        names.addView(atView);
        names.addView(badgeRow);
        top.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(h, top);

        final TextView about = text("Loading...", 14);
        add(h, about);
        final Button postsB = small("Posts", false);
        final Button followersB = small("Followers", false);
        final Button followingB = small("Following", false);
        LinearLayout counts = rowOf();
        counts.addView(postsB, weighted());
        counts.addView(followersB, weighted());
        counts.addView(followingB, weighted());
        add(h, counts);

        final Button follow = styled("Follow", true, 14);
        final Button edit = styled("Edit profile", true, 14);
        follow.setVisibility(View.GONE);
        edit.setVisibility(View.GONE);
        add(h, follow);
        add(h, edit);
        final TextView st = statusText();
        add(h, st);
        add(h, sub("Posts", 14));

        final ArrayList<JSONObject> pPosts = new ArrayList<JSONObject>();
        ListView pl = styledList();
        pl.addHeaderView(h, null, false);
        final PostAdapter pAdapter = new PostAdapter(pPosts);
        pl.setAdapter(pAdapter);
        LinearLayout l = column();
        l.addView(pl, fill());
        screen(l, me ? 2 : -1, back);

        final JSONObject[] prof = new JSONObject[1];
        final JSONArray[] feed = new JSONArray[1];
        final JSONObject[] pinned = new JSONObject[1];
        final boolean[] following = new boolean[1];
        final int[] followers = new int[1];

        final Runnable render = new Runnable() {
            public void run() {
                JSONObject o = prof[0];
                String dn = str(o, "display_name");
                nameView.setText(dn.length() > 0 ? dn : "@" + name);
                nameView.setTextColor(accentColor(str(o, "accent")));
                badgeRow.removeAllViews();
                if (o.optBoolean("verified", false)) {
                    badgeRow.addView(tag("verified", 0xFF4EA8FF), wrapLp());
                }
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
                Date joined = parseTime(str(o, "created_at"));
                if (joined != null) {
                    s += "Joined " + new SimpleDateFormat("d MMM yyyy", Locale.US).format(joined);
                }
                about.setText(s.trim().length() == 0 ? "No bio yet." : s.trim());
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
                    long pid = prof[0].optLong("pinned_post_id", 0L);
                    if (!prof[0].isNull("pinned_post_id") && pid > 0) {
                        pinned[0] = Api.getPost(pid);
                    }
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
                    bindAvatar(avatar, ap, name, dp(72));
                }
                fillPosts(feed[0], true, pPosts);
                if (pinned[0] != null) {
                    long pid = pinned[0].optLong("id");
                    for (int i = pPosts.size() - 1; i >= 0; i--) {
                        if (pPosts.get(i).optLong("id") == pid) {
                            pPosts.remove(i);
                        }
                    }
                    pPosts.add(0, pinned[0]);
                    st.setText("The first post is pinned.");
                }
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
                    avatarCache.clear();
                    showEditProfile(box[0], done);
                }
            }
        }, null, status);
    }

    private void showEditProfile(final JSONObject prof, final Runnable done) {
        LinearLayout l = column();
        add(l, title("Edit profile"));

        LinearLayout top = rowOf();
        final ImageView avatar = new ImageView(this);
        bindAvatar(avatar, str(prof, "avatar_path"), Api.username, dp(96));
        top.addView(avatar, new LinearLayout.LayoutParams(dp(96), dp(96)));
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        final Button change = styled("Change picture", false, 13);
        final Button remove = styled("Remove picture", false, 13);
        side.addView(change, wide());
        side.addView(remove, wide());
        top.addView(side, new LinearLayout.LayoutParams(0, WRAP, 1f));
        add(l, top);
        final TextView st = sub("Changing or removing the picture saves right away. "
                + "Pictures are cropped to a square.", 12);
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
        final TextView st = statusText();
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
                        fillPeople(box[0], people, labels);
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
        add(l, sub("Signed in as @" + Api.username + "   (Chirp " + Api.VERSION_NAME + ")", 14));

        add(l, text("Look", 16));
        final Button theme = styled("Theme: " + THEMES[Api.prefs.getInt("theme", 0)], false, 14);
        final Button size = styled("Text size: " + SIZES[Api.prefs.getInt("textsize", 2)],
                false, 14);
        add(l, theme);
        add(l, size);

        add(l, text("Photos and data", 16));
        final Button quality = styled("Photo quality: " + QUALITY[Api.prefs.getInt("photoq", 1)],
                false, 14);
        final Button low = styled("Low data mode: " + (lowData() ? "ON" : "OFF"), false, 14);
        add(l, quality);
        add(l, sub("Higher quality uploads take longer. A small preview is always made for "
                + "the timeline.", 12));
        add(l, low);
        add(l, sub("Low data mode loads photos only when you tap them.", 12));

        add(l, text("Account", 16));
        Button rename = styled("Change username", false, 14);
        Button pw = styled("Change password", false, 14);
        Button mail = styled("Contact email", false, 14);
        Button del = styled("Delete my account", false, 14);
        add(l, rename);
        add(l, pw);
        add(l, mail);
        add(l, sub("Your contact email is private. It cannot recover a lost password yet.", 12));
        add(l, del);

        add(l, text("About", 16));
        Button rules = styled("Rules", false, 14);
        Button upd = styled("Check for updates", false, 14);
        Button out = styled("Log out", true, 15);
        add(l, rules);
        add(l, upd);
        add(l, out);
        final TextView st = statusText();
        add(l, st);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(l);
        screen(sv, 3, toHome);

        theme.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("theme", 0) + 1) % THEMES.length;
                Api.prefs.edit().putInt("theme", n).commit();
                applyTheme(n);
                showSettings();
            }
        });
        size.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("textsize", 2) + 1) % SIZES.length;
                Api.prefs.edit().putInt("textsize", n).commit();
                size.setText("Text size: " + SIZES[n]);
            }
        });
        quality.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int n = (Api.prefs.getInt("photoq", 1) + 1) % QUALITY.length;
                Api.prefs.edit().putInt("photoq", n).commit();
                quality.setText("Photo quality: " + QUALITY[n]);
            }
        });
        low.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !lowData();
                Api.prefs.edit().putBoolean("lowdata", on).commit();
                low.setText("Low data mode: " + (on ? "ON" : "OFF"));
            }
        });

        rules.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Chirp rules")
                        .setMessage(RULES).setPositiveButton("OK", null).show();
            }
        });
        upd.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                st.setText("Checking...");
                final String[][] box = new String[1][];
                async(new Work() {
                    public void run() throws Exception {
                        box[0] = Api.latestVersion();
                    }
                }, new Runnable() {
                    public void run() {
                        int latest = 0;
                        try {
                            latest = Integer.parseInt(box[0][0]);
                        } catch (Exception ignore) {
                        }
                        if (latest > Api.VERSION_CODE) {
                            st.setText("New version " + box[0][1] + " is available. " + box[0][2]
                                    + " Get it from the Chirp releases page.");
                        } else {
                            st.setText("You have the newest version (" + Api.VERSION_NAME + ").");
                        }
                    }
                }, null, st);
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
                pendingData = null;
                pendingThumb = null;
                avatarCache.clear();
                Api.prefs.edit().putString("draft_cur", "").commit();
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
  --version-code 9 --version-name 0.8.1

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
