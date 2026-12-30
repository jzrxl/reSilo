package com.jzrxl.resilo;

/**
 * Decoder for the text records of iSilo (SDoc / SilX) documents.
 *
 * A text record has a 36 byte header, followed by one set of Huffman trees and
 * a number of blocks. Each block is a DEFLATE-style stream (canonical Huffman,
 * LZ77 matches) that ends with symbol 256. The bit stream is read from 32 bit
 * big-endian words, least significant bit first, and every block starts on a
 * fresh word.
 */
public final class ISiloDecoder {

    public static final int HEADER = 36;

    private static final int[] ORDER = {0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15};
    private static final int[] LBASE = {
            11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227};
    private static final int[] DBASE = {
            5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049,
            3073, 4097, 6145, 8193, 12289, 16385};

    private final byte[] buf;
    private final int start;
    private int wordIdx;
    private int wordsLeft;
    private int cur;
    private int bitsLeft;
    private boolean eof;

    private final short[] clCount = new short[17];
    private final short[] clSym = new short[24];
    private final short[] litCount = new short[17];
    private final short[] litSym = new short[300];
    private final short[] distCount = new short[17];
    private final short[] distSym = new short[40];

    private byte[] out = new byte[40960];
    private int outLen;

    private ISiloDecoder(byte[] rec, int start) {
        this.buf = rec;
        this.start = start;
        this.wordsLeft = (rec.length - start + 3) / 4;
    }

    /** Returns the decoded text bytes of a text record, or null if it is not decodable. */
    public static byte[] decodeRecord(byte[] rec) {
        if (rec == null || rec.length < HEADER + 8) return null;
        ISiloDecoder d = new ISiloDecoder(rec, HEADER);
        if (!d.readTrees()) return null;
        d.bitsLeft = 0;
        while (d.wordsLeft > 0) {
            int base = d.outLen;
            d.bitsLeft = 0;
            if (!d.inflateBlock(base)) {
                d.outLen = base;
                break;
            }
        }
        byte[] r = new byte[d.outLen];
        System.arraycopy(d.out, 0, r, 0, d.outLen);
        return r;
    }

    private int byteAt(int o) {
        return o < buf.length ? (buf[o] & 0xff) : 0;
    }

    private boolean load() {
        if (wordsLeft <= 0) return false;
        int o = start + 4 * wordIdx;
        wordIdx++;
        wordsLeft--;
        cur = (byteAt(o) << 24) | (byteAt(o + 1) << 16) | (byteAt(o + 2) << 8) | byteAt(o + 3);
        bitsLeft = 32;
        return true;
    }

    private int bit() {
        if (bitsLeft == 0 && !load()) {
            eof = true;
            return 0;
        }
        int b = cur & 1;
        cur >>>= 1;
        bitsLeft--;
        return b;
    }

    private int bits(int n) {
        int v = 0;
        for (int i = 0; i < n; i++) v |= bit() << i;
        return v;
    }

    /** Builds a canonical Huffman table. Returns false if the code is over-subscribed. */
    private static boolean build(short[] count, short[] sym, int[] lens, int n) {
        for (int i = 0; i < count.length; i++) count[i] = 0;
        for (int i = 0; i < n; i++) count[lens[i]]++;
        int left = 1;
        for (int len = 1; len <= 16; len++) {
            left <<= 1;
            left -= count[len];
            if (left < 0) return false;
        }
        short[] offs = new short[18];
        for (int len = 1; len <= 16; len++) offs[len + 1] = (short) (offs[len] + count[len]);
        for (int i = 0; i < n; i++) {
            if (lens[i] != 0) sym[offs[lens[i]]++] = (short) i;
        }
        return true;
    }

    private int decode(short[] count, short[] sym) {
        int code = 0, first = 0, index = 0;
        for (int len = 1; len <= 16; len++) {
            code |= bit();
            int cnt = count[len];
            if (code - cnt < first) return sym[index + (code - first)];
            index += cnt;
            first += cnt;
            first <<= 1;
            code <<= 1;
        }
        return -1;
    }

    private boolean readLengths(int[] lens, int count) {
        int i = 0;
        int prev = 0;
        while (i < count) {
            int s = decode(clCount, clSym);
            if (s < 0 || eof) return false;
            if (s < 16) {
                lens[i++] = s;
                prev = s;
            } else {
                int rep;
                int val;
                if (s == 16) {
                    rep = 3 + bits(2);
                    val = prev;
                } else if (s == 17) {
                    rep = 3 + bits(3);
                    val = 0;
                } else {
                    rep = 11 + bits(7);
                    val = 0;
                }
                if (i + rep > lens.length) return false;
                while (rep-- > 0 && i < lens.length) lens[i++] = val;
            }
        }
        return !eof;
    }

    private boolean readTrees() {
        int nlit = bits(5);
        if (nlit > 29) return false;
        nlit += 257;
        int ndist = bits(5) + 1;
        if (ndist > 30) return false;
        int hclen = bits(4);
        int[] cl = new int[19];
        cl[16] = bits(3);
        cl[17] = bits(3);
        cl[18] = bits(3);
        for (int i = 0; i < hclen + 1; i++) cl[ORDER[i]] = bits(3);
        if (eof) return false;
        if (!build(clCount, clSym, cl, 19)) return false;

        int[] lit = new int[320];
        if (!readLengths(lit, nlit)) return false;
        for (int i = nlit; i < 286; i++) lit[i] = 0;
        if (!build(litCount, litSym, lit, 286)) return false;

        int[] dist = new int[40];
        if (!readLengths(dist, ndist)) return false;
        for (int i = ndist; i < 30; i++) dist[i] = 0;
        return build(distCount, distSym, dist, 30);
    }

    private void put(int b) {
        if (outLen == out.length) {
            byte[] n = new byte[out.length * 2];
            System.arraycopy(out, 0, n, 0, outLen);
            out = n;
        }
        out[outLen++] = (byte) b;
    }

    private boolean inflateBlock(int base) {
        while (true) {
            int s = decode(litCount, litSym);
            if (s < 0 || eof) return false;
            if (s < 256) {
                put(s);
            } else if (s == 256) {
                return true;
            } else {
                int t = s - 254;
                int len;
                if (t <= 10) {
                    len = t;
                } else if (t == 31) {
                    len = 258;
                } else if (t > 31) {
                    return false;
                } else {
                    int u = t - 7;
                    len = LBASE[u - 4] + bits(u >> 2);
                }
                int d = decode(distCount, distSym);
                if (d < 0 || eof || d >= 29) return false;
                int dist;
                if (d <= 3) {
                    dist = d + 1;
                } else {
                    dist = DBASE[d - 4] + bits((d - 2) >> 1);
                }
                if (dist > outLen - base) return false;
                for (int i = 0; i < len; i++) put(out[outLen - dist] & 0xff);
            }
        }
    }
}