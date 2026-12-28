package app.quietstream.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/** A private certificate authority made on, and never leaving, this device. */
public final class Certs {
    private static final char[] PW = "local".toCharArray();   // the file itself sits in app-private storage
    private static final String NAME = "Quiet Owl (this phone only)";
    private static final long DAY = 86400000L;
    private final SecureRandom rnd = new SecureRandom();
    private final PrivateKey caKey;
    public final X509Certificate ca;
    private final KeyPair leaf;
    private final Map<String, SSLContext> cache = new LinkedHashMap<String, SSLContext>(64, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, SSLContext> e) { return size() > 200; }
    };

    public Certs(File store) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        if (store.exists()) {
            InputStream in = new FileInputStream(store);
            try { ks.load(in, PW); } finally { in.close(); }
        } else {
            KeyPair k = pair();
            X509Certificate c = make(k.getPublic(), null, k.getPrivate(), k.getPublic(), NAME, 3650);
            ks.load(null, PW);
            ks.setKeyEntry("ca", k.getPrivate(), PW, new Certificate[]{c});
            OutputStream o = new FileOutputStream(store);
            try { ks.store(o, PW); } finally { o.close(); }
        }
        caKey = (PrivateKey) ks.getKey("ca", PW);
        ca = (X509Certificate) ks.getCertificate("ca");
        leaf = pair();
    }

    private KeyPair pair() throws Exception { KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048, rnd); return g.generateKeyPair(); }

    public synchronized SSLContext contextFor(String host) throws Exception {
        SSLContext c = cache.get(host);
        if (c != null) return c;
        X509Certificate x = make(leaf.getPublic(), host, caKey, ca.getPublicKey(), host, 90);
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, PW);
        ks.setKeyEntry("k", leaf.getPrivate(), PW, new Certificate[]{x, ca});
        KeyManagerFactory f = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        f.init(ks, PW);
        c = SSLContext.getInstance("TLS");
        c.init(f.getKeyManagers(), null, rnd);
        cache.put(host, c);
        return c;
    }

    public String pem() throws Exception {
        String b = B64.encode(ca.getEncoded());
        StringBuilder s = new StringBuilder("-----BEGIN CERTIFICATE-----\n");
        for (int i = 0; i < b.length(); i += 64) s.append(b, i, Math.min(b.length(), i + 64)).append('\n');
        return s.append("-----END CERTIFICATE-----\n").toString();
    }

    // ------------------------------------------------------------ X.509 in DER

    private X509Certificate make(PublicKey pub, String host, PrivateKey signer, PublicKey signerPub, String cn, int days) throws Exception {
        byte[] alg = seq(oid(1, 2, 840, 113549, 1, 1, 11), new byte[]{5, 0});
        byte[] ski = keyId(signerPub), own = keyId(pub);
        byte[] exts;
        if (host == null) {
            exts = seq(ext(new int[]{2, 5, 29, 19}, true, seq(tlv(1, new byte[]{(byte) 255}), tlv(2, new byte[]{0}))),
                    ext(new int[]{2, 5, 29, 15}, true, tlv(3, new byte[]{1, 6})),
                    ext(new int[]{2, 5, 29, 14}, false, tlv(4, own)));
        } else {
            exts = seq(ext(new int[]{2, 5, 29, 19}, true, seq()),
                    ext(new int[]{2, 5, 29, 15}, true, tlv(3, new byte[]{5, (byte) 0xA0})),
                    ext(new int[]{2, 5, 29, 37}, false, seq(oid(1, 3, 6, 1, 5, 5, 7, 3, 1))),
                    ext(new int[]{2, 5, 29, 35}, false, seq(tlv(0x80, ski))),
                    ext(new int[]{2, 5, 29, 14}, false, tlv(4, own)),
                    ext(new int[]{2, 5, 29, 17}, false, seq(tlv(0x82, host.getBytes("US-ASCII")))));
        }
        long now = System.currentTimeMillis();
        byte[] tbs = seq(tlv(0xA0, tlv(2, new byte[]{2})), tlv(2, new BigInteger(120, rnd).add(BigInteger.ONE).toByteArray()), alg, ca == null ? name(NAME) : ca.getSubjectX500Principal().getEncoded(),   // an authority made by an older version keeps its name
                seq(time(now - 2 * DAY), time(now + days * DAY)), name(cn.length() > 64 ? cn.substring(0, 64) : cn), pub.getEncoded(), tlv(0xA3, exts));
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(signer);
        s.update(tbs);
        byte[] sig = s.sign(), bits = new byte[sig.length + 1];
        System.arraycopy(sig, 0, bits, 1, sig.length);
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(seq(tbs, alg, tlv(3, bits))));
    }

    private static byte[] keyId(PublicKey k) throws Exception { return MessageDigest.getInstance("SHA-1").digest(k.getEncoded()); }
    private static byte[] name(String cn) throws IOException { return seq(tlv(0x31, seq(oid(2, 5, 4, 3), tlv(12, cn.getBytes("UTF-8"))))); }
    private static byte[] time(long t) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return tlv(0x17, f.format(new Date(t)).getBytes());
    }
    private static byte[] ext(int[] id, boolean crit, byte[] v) {
        return crit ? seq(oid(id), tlv(1, new byte[]{(byte) 255}), tlv(4, v)) : seq(oid(id), tlv(4, v));
    }
    private static byte[] oid(int... v) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(v[0] * 40 + v[1]);
        for (int i = 2; i < v.length; i++) {
            int x = v[i], s = 28;
            while (s > 0 && x >> s == 0) s -= 7;
            for (; s >= 0; s -= 7) o.write(x >> s & 127 | (s > 0 ? 128 : 0));
        }
        return tlv(6, o.toByteArray());
    }
    private static byte[] seq(byte[]... p) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] b : p) o.write(b, 0, b.length);
        return tlv(0x30, o.toByteArray());
    }
    private static byte[] tlv(int tag, byte[] v) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag);
        int n = v.length;
        if (n < 128) o.write(n);
        else if (n < 256) { o.write(0x81); o.write(n); }
        else if (n < 65536) { o.write(0x82); o.write(n >> 8); o.write(n); }
        else { o.write(0x83); o.write(n >> 16); o.write(n >> 8); o.write(n); }
        o.write(v, 0, n);
        return o.toByteArray();
    }
}
