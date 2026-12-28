package app.quietstream.core;

import java.util.Locale;

/** Just enough DNS and IPv4/UDP to answer lookups inside the local VPN. */
public final class Dns {
    private Dns() {}

    /** Payload offset if this is an unfragmented IPv4 UDP packet to port 53, else -1. */
    public static int payload(byte[] p, int n) {
        if (n < 28 || (p[0] & 0xF0) != 0x40 || p[9] != 17) return -1;
        if (((p[6] & 0x3F) << 8 | p[7] & 255) != 0) return -1;
        int ihl = (p[0] & 15) * 4;
        if (ihl < 20 || n < ihl + 8 + 12 || u16(p, ihl + 2) != 53) return -1;
        return ihl + 8;
    }

    static int u16(byte[] b, int i) { return (b[i] & 255) << 8 | b[i + 1] & 255; }

    public static String question(byte[] q, int off, int end) {
        if (end - off < 17 || u16(q, off + 4) < 1) return null;
        StringBuilder b = new StringBuilder();
        int i = off + 12;
        while (i < end) {
            int l = q[i++] & 255;
            if (l == 0) return i + 4 <= end ? b.toString().toLowerCase(Locale.ROOT) : null;
            if (l > 63 || i + l > end) return null;
            if (b.length() > 0) b.append('.');
            for (int k = 0; k < l; k++) b.append((char) (q[i + k] & 255));
            i += l;
        }
        return null;
    }

    /** Answer that sends an A lookup to 0.0.0.0 and says "no such record" to anything else. */
    public static byte[] blocked(byte[] q, int off, int end) {
        int i = off + 12;
        while (q[i] != 0) i += (q[i] & 255) + 1;
        i++;
        int type = u16(q, i), qlen = i + 4 - off;
        boolean a = type == 1;
        byte[] r = new byte[qlen + (a ? 16 : 0)];
        System.arraycopy(q, off, r, 0, qlen);
        r[2] = (byte) (0x80 | q[off + 2] & 1); r[3] = (byte) 0x80;
        r[4] = 0; r[5] = 1; r[6] = 0; r[7] = (byte) (a ? 1 : 0); r[8] = r[9] = r[10] = r[11] = 0;
        if (a) { byte[] ans = {(byte) 0xC0, 12, 0, 1, 0, 1, 0, 0, 1, 44, 0, 4, 0, 0, 0, 0}; System.arraycopy(ans, 0, r, qlen, 16); }
        return r;
    }

    /** Wraps a DNS answer as the reply to the given request packet. */
    public static byte[] reply(byte[] req, byte[] dns, int len) {
        int ihl = (req[0] & 15) * 4, n = 28 + len;
        byte[] p = new byte[n];
        p[0] = 0x45; p[2] = (byte) (n >> 8); p[3] = (byte) n; p[8] = 64; p[9] = 17;
        System.arraycopy(req, 16, p, 12, 4);
        System.arraycopy(req, 12, p, 16, 4);
        int s = sum(p, 0, 20, 0);
        p[10] = (byte) (s >> 8); p[11] = (byte) s;
        p[20] = req[ihl + 2]; p[21] = req[ihl + 3]; p[22] = req[ihl]; p[23] = req[ihl + 1];
        p[24] = (byte) (8 + len >> 8); p[25] = (byte) (8 + len);
        System.arraycopy(dns, 0, p, 28, len);
        s = sum(p, 12, n - 12, 17 + 8 + len);
        if (s == 0) s = 0xFFFF;
        p[26] = (byte) (s >> 8); p[27] = (byte) s;
        return p;
    }

    static int sum(byte[] b, int off, int len, long s) {
        for (int i = 0; i < len; i += 2) s += (b[off + i] & 255) << 8 | (i + 1 < len ? b[off + i + 1] & 255 : 0);
        while (s >> 16 != 0) s = (s & 0xFFFF) + (s >> 16);
        return (int) ~s & 0xFFFF;
    }
}
