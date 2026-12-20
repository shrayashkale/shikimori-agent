package com.shikimori.assistant;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Sec-MS-GEC v2 token for Microsoft Edge read-aloud (cloud voice).
 * The service expects "<16 hex>-<64 hex>": a CS64 digest plus a
 * modified-SHA-256 digest of (Windows-epoch ticks rounded down to
 * 5 minutes, concatenated with the trusted client token).
 * Algorithm ported to pure Java for interoperability with the
 * Edge read-aloud endpoint (same scheme the open-source edge-tts
 * client implements). No account or API key is involved.
 */
final class EdgeDrm {
    static final String TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
    static final String SEC_MS_GEC_VERSION = "2-143.0.3650.75";
    private static final long WIN_EPOCH = 11644473600L;

    private static final int[] SHA256_INITIAL = {
        0x6A09E667, 0xBB67AE85, 0x3C6EF372, 0xA54FF53A, 0x510E527F, 0x9B05688C, 0x1F83D9AB, 0x5BE0CD19, 
    };
    private static final int[] SHA256_STATE = {
        0xFD9FBEA2, 0x91243CE7, 0xBE499094, 0xCD2E1E0A, 0x6C006F49, 0x04BD35AB, 0xFEB0A7E4, 0x03EFFBD2, 
    };
    private static final int[] SHA256_SCHEDULE = {
        0xEB24BF9E, 0x1558691F, 0xA0C09EE2, 0x0CFA32BA, 0xA622EE8C, 0xD1DD9491, 0xC0DD25A0, 0xF9E70AB6, 
        0xF0C31573, 0x7058CE4E, 0x7188E606, 0x00E5AB33, 0xD258B060, 0x72766564, 
    };
    private static final int[] SHA256_ROUND_CONSTANTS = {
        0x428A2F98, 0x71374491, 0xB5C0FBCF, 0xE9B5DBA5, 0x3956C25B, 0x59F111F1, 0x923F82A4, 0xAB1C5ED5, 
        0xD807AA98, 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE, 0x9BDC06A7, 0xC19BF174, 
        0xE49B69C1, 0xEFBE4786, 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA, 
        0x983E5152, 0xA831C66D, 0xB00327C8, 0xBF597FC7, 0xC6E00BF3, 0xD5A79147, 0x06CA6351, 0x14292967, 
        0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E, 0x92722C85, 
        0xA2BFE8A1, 0xA81A664B, 0xC24B8B70, 0xC76C51A3, 0xD192E819, 0xD6990624, 0xF40E3585, 0x106AA070, 
        0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3, 
        0x748F82EE, 0x78A5636F, 0x84C87814, 0x8CC70208, 0x90BEFFFA, 0xA4506CEB, 0xBEF9A3F7, 0xC67178F2, 
    };
    private static final int[] CS64_COEFF_A = {0xE82E91B1, 0x44DE24C6, 0x3BEB65BC, 0xC89C5933, 0x8D1EC211, 0x314EF5D5, 0xE92491B1, 0xF0A5B9D5, 0x06064CF3, 0xDA79FA60, 0xBED20560, 0x89F9C9F8, 0x35FA38C6, 0xCB49E3C6};
    private static final int[] CS64_COEFF_B = {0xB32700D0, 0x88DFF51D, 0x29514038, 0xB328CBDF, 0xD405B4D5, 0x26E55F3C, 0x607801C6, 0x82B2C1FB, 0xFA51A3DA, 0x207CC464, 0x3C3C74F3, 0xD2D14B61, 0xBB04A2C1, 0xC5626167};
    private static final int SHA256_ADJUSTMENT = 0xC9DC06A7;
    private static final int SHA256_SIGMA0_ADJUSTMENT = 0x059C0B80;
    private static final int SHA256_SIGMA1_ADJUSTMENT = 0x000B92C0;
    private static final int CS64_FACTOR = 0x82893933;
    private static final int CS64_ADJUSTMENT0 = 0xF2F90B1A;
    private static final int CS64_ADJUSTMENT1 = 0x0B1A0000;

    private static final int[] SHA256_BLOCK_CONSTANTS = blockConstants();

    private static int[] blockConstants() {
        int[] c = SHA256_ROUND_CONSTANTS.clone();
        c[14] = SHA256_ADJUSTMENT;
        return c;
    }

    private EdgeDrm() {}

    static String generateSecMsGec(long unixSeconds) {
        long ticks = unixSeconds + WIN_EPOCH;
        ticks -= ticks % 300;
        ticks *= 10_000_000L;
        byte[] data = (ticks + TRUSTED_CLIENT_TOKEN).getBytes(StandardCharsets.US_ASCII);
        byte[] digest = sha256Digest(data);
        int[] cs = cs64Digest(data, digest);
        StringBuilder sb = new StringBuilder(81);
        // CS64 words are packed little-endian, then hex-encoded uppercase.
        for (int word : cs) {
            for (int i = 0; i < 4; i++) appendHex(sb, (word >>> (8 * i)) & 0xFF);
        }
        sb.append('-');
        for (byte b : digest) appendHex(sb, b & 0xFF);
        return sb.toString();
    }

    private static void appendHex(StringBuilder sb, int v) {
        sb.append(Character.toUpperCase(Character.forDigit(v >>> 4, 16)));
        sb.append(Character.toUpperCase(Character.forDigit(v & 0xF, 16)));
    }

    private static int rol16(int v) {
        return (v << 16) | (v >>> 16);
    }

    private static int sigma0(int v) {
        return Integer.rotateRight(v, 7) ^ Integer.rotateRight(v, 18) ^ (v >>> 3);
    }

    private static int sigma1(int v) {
        return Integer.rotateRight(v, 17) ^ Integer.rotateRight(v, 19) ^ (v >>> 10);
    }

    private static List<Integer> wordsLe4Even(byte[] data) {
        int paddedLen = data.length + ((-data.length) % 4 + 4) % 4;
        List<Integer> words = new ArrayList<>();
        for (int i = 0; i < paddedLen; i += 4) {
            int w = 0;
            for (int j = 3; j >= 0; j--) {
                int idx = i + j;
                w = (w << 8) | (idx < data.length ? data[idx] & 0xFF : 0);
            }
            words.add(w);
        }
        if (words.size() % 2 == 1) words.add(0);
        return words;
    }

    private static void expandSchedule(List<Integer> words, int firstWord) {
        for (int i = firstWord; i < 64; i++) {
            int x = words.get(i - 2);
            int y = words.get(i - 15);
            words.add(sigma1(x) + words.get(i - 7) + sigma0(y) + words.get(i - 16));
        }
    }

    private static int[] sha256Rounds(int[] state, List<Integer> words, int firstRound) {
        int a = state[0], b = state[1], c = state[2], d = state[3];
        int e = state[4], f = state[5], g = state[6], h = state[7];
        int[] constants = firstRound == 14 ? SHA256_BLOCK_CONSTANTS : SHA256_ROUND_CONSTANTS;
        int aligned = Math.min(64, ((firstRound + 7) / 8) * 8);
        for (int index = firstRound; index < aligned; index++) {
            int t1 = h + bigSigma1(e) + (g ^ (e & (f ^ g)))
                    + constants[index] + words.get(index);
            int t2 = bigSigma0(a) + ((a & b) | (c & (a | b)));
            h = g; g = f; f = e; e = d + t1;
            d = c; c = b; b = a; a = t1 + t2;
        }
        // Eight rounds at a time; variable roles rotate instead of values.
        for (int index = aligned; index < 64; index += 8) {
            int t1 = h + bigSigma1(e) + (g ^ (e & (f ^ g)))
                    + constants[index] + words.get(index);
            d = d + t1;
            h = t1 + bigSigma0(a) + ((a & b) | (c & (a | b)));

            t1 = g + bigSigma1(d) + (f ^ (d & (e ^ f)))
                    + constants[index + 1] + words.get(index + 1);
            c = c + t1;
            g = t1 + bigSigma0(h) + ((h & a) | (b & (h | a)));

            t1 = f + bigSigma1(c) + (e ^ (c & (d ^ e)))
                    + constants[index + 2] + words.get(index + 2);
            b = b + t1;
            f = t1 + bigSigma0(g) + ((g & h) | (a & (g | h)));

            t1 = e + bigSigma1(b) + (d ^ (b & (c ^ d)))
                    + constants[index + 3] + words.get(index + 3);
            a = a + t1;
            e = t1 + bigSigma0(f) + ((f & g) | (h & (f | g)));

            t1 = d + bigSigma1(a) + (c ^ (a & (b ^ c)))
                    + constants[index + 4] + words.get(index + 4);
            h = h + t1;
            d = t1 + bigSigma0(e) + ((e & f) | (g & (e | f)));

            t1 = c + bigSigma1(h) + (b ^ (h & (a ^ b)))
                    + constants[index + 5] + words.get(index + 5);
            g = g + t1;
            c = t1 + bigSigma0(d) + ((d & e) | (f & (d | e)));

            t1 = b + bigSigma1(g) + (a ^ (g & (h ^ a)))
                    + constants[index + 6] + words.get(index + 6);
            f = f + t1;
            b = t1 + bigSigma0(c) + ((c & d) | (e & (c | d)));

            t1 = a + bigSigma1(f) + (h ^ (f & (g ^ h)))
                    + constants[index + 7] + words.get(index + 7);
            e = e + t1;
            a = t1 + bigSigma0(b) + ((b & c) | (d & (b | c)));
        }
        return new int[]{a, b, c, d, e, f, g, h};
    }

    private static int bigSigma0(int v) {
        return Integer.rotateRight(v, 2) ^ Integer.rotateRight(v, 13)
                ^ Integer.rotateRight(v, 22);
    }

    private static int bigSigma1(int v) {
        return Integer.rotateRight(v, 6) ^ Integer.rotateRight(v, 11)
                ^ Integer.rotateRight(v, 25);
    }

    /** Precomputed state for the token prefix (first 7 bytes of data). */
    private static int[] sha256Init(byte[] data) {
        List<Integer> words = new ArrayList<>();
        for (int i = 0; i < 14; i++) words.add(0);
        words.add(((data[0] & 0xFF) << 16) | ((data[1] & 0xFF) << 8) | (data[2] & 0xFF));
        words.add(((data[3] & 0xFF) << 24) | ((data[4] & 0xFF) << 16)
                | ((data[5] & 0xFF) << 8) | (data[6] & 0xFF));
        for (int index = 16; index < 30; index++) {
            int value = SHA256_SCHEDULE[index - 16];
            if (index - 2 >= 14) {
                value += index == 16
                        ? sigma1(words.get(index - 2)) ^ SHA256_SIGMA1_ADJUSTMENT
                        : sigma1(words.get(index - 2));
            }
            if (index - 7 >= 14) value += words.get(index - 7);
            if (index - 15 >= 14) {
                value += index == 29
                        ? sigma0(words.get(index - 15)) ^ SHA256_SIGMA0_ADJUSTMENT
                        : sigma0(words.get(index - 15));
            }
            words.add(value);
        }
        words.add(sigma1(words.get(28)) + words.get(23) + sigma0(words.get(15))
                + words.get(14) + SHA256_ADJUSTMENT - SHA256_ROUND_CONSTANTS[14]);
        expandSchedule(words, 31);
        int[] working = sha256Rounds(SHA256_STATE, words, 14);
        int[] out = new int[8];
        for (int i = 0; i < 8; i++) out[i] = SHA256_INITIAL[i] + working[i];
        return out;
    }

    private static byte[] sha256Digest(byte[] data) {
        int length = 57 + data.length;
        int padZeros = ((55 - length) % 64 + 64) % 64;
        byte[] padded = new byte[data.length - 7 + 1 + padZeros + 8];
        System.arraycopy(data, 7, padded, 0, data.length - 7);
        int p = data.length - 7;
        padded[p++] = (byte) 0x80;
        p += padZeros;
        long bitLen = (long) length * 8;
        for (int i = 7; i >= 0; i--) padded[p++] = (byte) (bitLen >>> (8 * i));

        byte[] head = new byte[7];
        System.arraycopy(data, 0, head, 0, 7);
        int[] state = sha256Init(head);
        for (int offset = 0; offset < padded.length; offset += 64) {
            List<Integer> words = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                int o = offset + i * 4;
                words.add(((padded[o] & 0xFF) << 24) | ((padded[o + 1] & 0xFF) << 16)
                        | ((padded[o + 2] & 0xFF) << 8) | (padded[o + 3] & 0xFF));
            }
            expandSchedule(words, 16);
            int[] working = sha256Rounds(state, words, 0);
            for (int i = 0; i < 8; i++) state[i] += working[i];
        }
        byte[] out = new byte[32];
        for (int i = 0; i < 8; i++) {
            for (int j = 0; j < 4; j++) out[i * 4 + j] = (byte) (state[i] >>> (24 - 8 * j));
        }
        return out;
    }

    private static int[] cs64Digest(byte[] data, byte[] digest) {
        int keyA = leInt(digest, 0) | 1;
        int keyB = leInt(digest, 4) | 1;
        int[] factors = {keyA * CS64_FACTOR, keyB * CS64_FACTOR};
        List<Integer> terms = new ArrayList<>();
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < CS64_COEFF_A.length; i++) {
            terms.add(CS64_COEFF_A[i] * factors[i % 2]);
            offsets.add(CS64_COEFF_B[i]);
        }
        byte[] prefixed = new byte[data.length + 1];
        System.arraycopy(data, 0, prefixed, 1, data.length);
        List<Integer> words = wordsLe4Even(prefixed);
        for (int index = 0; index < words.size(); index++) {
            int word = words.get(index);
            int term = word * (index % 2 == 0 ? keyA : keyB);
            int offset = rol16(word) * (index % 2 == 0 ? 0xEF0569FB : 0xC31713DB);
            if (index == 0) {
                term += CS64_ADJUSTMENT0 * factors[0];
                offset += CS64_ADJUSTMENT1;
            }
            terms.add(term);
            offsets.add(offset);
        }
        int swapAcc = 0, swapLast = 0, state = 0, acc = 0;
        for (int index = 0; index < terms.size(); index += 2) {
            int x = terms.get(index);
            int y = terms.get(index + 1);
            int t = rol16(offsets.get(index) + x);
            int q = t * 0x76F50F34;
            swapAcc += rol16(q) * 0xC3EFEA97 + q;
            t = rol16(offsets.get(index + 1) + y);
            q = t * 0x1881CE3C;
            swapLast = rol16(q) * 0x35BD1EC9 + q;
            swapAcc += swapLast;

            state = state * keyA + x;
            state = rol16(state) * 0xCF98B111;
            state = rol16(state) * 0x87085B9F;
            state = rol16(state) * 0x12CEB96D;
            state = rol16(state) * 0x257E1D83;
            acc += state;
            t = state * keyB + y;
            t = rol16(t) * 0xA27416F5;
            t = rol16(t) * 0xD38396FF;
            state = rol16(rol16(t) * 0x7C932B89) * 0xBFA49F69;
            acc += state;
        }
        return new int[]{swapLast ^ state, swapAcc ^ acc};
    }

    private static int leInt(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8)
                | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }
}
