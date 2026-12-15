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
