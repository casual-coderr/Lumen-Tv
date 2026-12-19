package app.lumentv;

/**
 * Just enough of a QR encoder for the setup address: byte mode, error correction M, versions 1 to 3
 * (up to 42 bytes, one error-correction block) and a fixed mask.
 */
final class QrCode {
    private static final int[] DATA = {16, 28, 44}, ECC = {10, 16, 26};

    /** Modules as [row][column], true = dark; null if the text is too long. No quiet zone included. */
    static boolean[][] encode(String text) {
        byte[] bytes;
        try { bytes = text.getBytes("UTF-8"); } catch (Exception e) { return null; }
        int v = 0;
        while (v < DATA.length && bytes.length > DATA[v] - 2) v++;
        if (v == DATA.length) return null;

        // bit stream: mode 0100, 8-bit length, the bytes, terminator, then pad bytes
        byte[] data = new byte[DATA[v]];
        int[] bit = {0};
        put(data, bit, 4, 4);
        put(data, bit, bytes.length, 8);
        for (byte b : bytes) put(data, bit, b & 0xff, 8);
        put(data, bit, 0, Math.min(4, data.length * 8 - bit[0]));
        for (int i = (bit[0] + 7) / 8, pad = 0xEC; i < data.length; i++, pad ^= 0xEC ^ 0x11) data[i] = (byte) pad;

        byte[] ecc = reedSolomon(data, ECC[v]);
        byte[] all = new byte[data.length + ecc.length];
        System.arraycopy(data, 0, all, 0, data.length);
        System.arraycopy(ecc, 0, all, data.length, ecc.length);

        int n = 21 + 4 * v;
        boolean[][] dark = new boolean[n][n], used = new boolean[n][n];
        finder(dark, used, 0, 0);
        finder(dark, used, 0, n - 7);
        finder(dark, used, n - 7, 0);
        for (int i = 8; i < n - 8; i++) {          // timing patterns
            set(dark, used, 6, i, i % 2 == 0);
            set(dark, used, i, 6, i % 2 == 0);
        }
        if (v > 0) {                               // alignment pattern
            int c = n - 7;
            for (int r = -2; r <= 2; r++)
                for (int k = -2; k <= 2; k++) set(dark, used, c + r, c + k, Math.max(Math.abs(r), Math.abs(k)) != 1);
        }
        format(dark, used, n);

        int i = 0;
        boolean up = true;
        for (int right = n - 1; right > 0; right -= 2) {   // zigzag, two columns at a time
            if (right == 6) right--;
            for (int step = 0; step < n; step++) {
                int r = up ? n - 1 - step : step;
                for (int c = right; c > right - 2; c--) {
                    if (used[r][c]) continue;
                    boolean on = i < all.length * 8 && ((all[i / 8] >> (7 - i % 8)) & 1) == 1;
                    i++;
                    dark[r][c] = on ^ ((r + c) % 2 == 0);   // mask 0
                }
            }
            up = !up;
        }
        return dark;
    }

    private static void put(byte[] out, int[] bit, int value, int length) {
        for (int i = length - 1; i >= 0; i--, bit[0]++) out[bit[0] / 8] |= ((value >> i) & 1) << (7 - bit[0] % 8);
    }

    private static void set(boolean[][] dark, boolean[][] used, int r, int c, boolean on) {
        dark[r][c] = on;
        used[r][c] = true;
    }

    /** A 7x7 finder with its light separator. */
    private static void finder(boolean[][] dark, boolean[][] used, int top, int left) {
        for (int r = -1; r <= 7; r++) {
            for (int c = -1; c <= 7; c++) {
                int y = top + r, x = left + c;
                if (y < 0 || x < 0 || y >= dark.length || x >= dark.length) continue;
                int d = Math.max(Math.abs(r - 3), Math.abs(c - 3));
                set(dark, used, y, x, d != 2 && d != 4);
            }
        }
    }

    /** The two copies of the format information for level M, mask 0. */
    private static void format(boolean[][] dark, boolean[][] used, int n) {
        int value = 0;   // level M is 00, mask 0 is 000
        int rem = value;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >> 9) * 0x537);
        int bits = ((value << 10) | rem) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            boolean on = ((bits >> i) & 1) == 1;
            if (i < 6) set(dark, used, i, 8, on);
            else if (i < 8) set(dark, used, i + 1, 8, on);
            else if (i == 8) set(dark, used, 8, 7, on);
            else set(dark, used, 8, 14 - i, on);
            if (i < 8) set(dark, used, 8, n - 1 - i, on);
            else set(dark, used, n - 15 + i, 8, on);
        }
        set(dark, used, n - 8, 8, true);
    }

    private static byte[] reedSolomon(byte[] data, int count) {
        int[] gen = new int[count];   // generator polynomial without its leading 1
        gen[count - 1] = 1;
        int root = 1;
        for (int i = 0; i < count; i++) {
            for (int j = 0; j < count; j++) {
                gen[j] = multiply(gen[j], root);
                if (j + 1 < count) gen[j] ^= gen[j + 1];
            }
            root = multiply(root, 2);
        }
        byte[] rem = new byte[count];
        for (byte b : data) {
            int factor = (b ^ rem[0]) & 0xff;
            System.arraycopy(rem, 1, rem, 0, count - 1);
            rem[count - 1] = 0;
            for (int j = 0; j < count; j++) rem[j] ^= (byte) multiply(gen[j], factor);
        }
        return rem;
    }

    /** Multiplication in GF(256) with the QR polynomial 0x11D. */
    private static int multiply(int a, int b) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >> 7) * 0x11D);
            z ^= ((b >> i) & 1) * a;
        }
        return z;
    }
}
