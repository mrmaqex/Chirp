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
        public byte[] bodyBytes;
    }

    public static Resp request(String method, String path, String bearer,
            String json, String extraHeader) throws IOException {
        byte[] payload = json == null ? null : json.getBytes("UTF-8");
        return requestBytes(method, path, bearer, payload, "application/json", extraHeader);
    }

    public static Resp requestBytes(String method, String path, String bearer,
            byte[] payload, String contentType, String extraHeader) throws IOException {
        Socket sock = new Socket(HOST, 443);
        try {
            sock.setSoTimeout(30000);
            TlsClientProtocol proto = new TlsClientProtocol(
                    sock.getInputStream(), sock.getOutputStream());
            proto.connect(new Client(new BcTlsCrypto(new SecureRandom())));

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
                h.append("Content-Type: ")
                        .append(contentType == null ? "application/json" : contentType)
                        .append("\r\n");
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
        r.bodyBytes = body;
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
