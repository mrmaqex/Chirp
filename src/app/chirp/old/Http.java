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
