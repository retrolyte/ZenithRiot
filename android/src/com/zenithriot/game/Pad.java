package com.zenithriot.game;

/** One controller's state in the web "standard gamepad" layout. No Android classes, so it can be tested on its own. */
final class Pad {
    final int slot; String key, name; int dev; boolean live = true, seen;
    final boolean[] down = new boolean[17], latch = new boolean[17];
    final float[] ax = new float[4]; float l2, r2, hx, hy; boolean trig;
    Pad(int slot, String key, String name, int dev) { this.slot = slot; this.key = key; this.name = name; this.dev = dev; }

    static int map(int code) {
        switch (code) {
            case 96: return 0;  case 97: return 1;  case 99: return 2;  case 100: return 3;   // A B X Y
            case 102: return 4; case 103: return 5; case 104: return 6; case 105: return 7;   // L1 R1 L2 R2
            case 109: case 4: return 8;  case 108: case 82: return 9;                         // select, start
            case 106: return 10; case 107: return 11;                                         // stick clicks
            case 19: return 12; case 20: return 13; case 21: return 14; case 22: return 15;   // d-pad
            case 110: return 16; case 23: return 0;
        }
        return -1;
    }
    synchronized boolean key(int code, boolean d) {
        int i = map(code); if (i < 0) return false;
        seen = true; down[i] = d; if (d) latch[i] = true; return true;
    }
    synchronized void axes(float x, float y, float rx, float ry, float lt, float rt, float hatx, float haty, boolean hasTrig) {
        ax[0] = x; ax[1] = y; ax[2] = rx; ax[3] = ry; l2 = lt; r2 = rt; trig = hasTrig;
        if (hatx < -.5f && hx >= -.5f) latch[14] = true; if (hatx > .5f && hx <= .5f) latch[15] = true;
        if (haty < -.5f && hy >= -.5f) latch[12] = true; if (haty > .5f && hy <= .5f) latch[13] = true;
        hx = hatx; hy = haty;
        if (Math.abs(x) > .4f || Math.abs(y) > .4f || lt > .4f || rt > .4f || hatx != 0 || haty != 0) seen = true;
    }
    synchronized void clear() {
        for (int i = 0; i < 17; i++) down[i] = latch[i] = false;
        for (int i = 0; i < 4; i++) ax[i] = 0; l2 = r2 = hx = hy = 0;
    }
    /** slot ; name ; 4 axes ; 17 button values in hundredths */
    synchronized void write(StringBuilder s) {
        s.append(slot).append('\t').append(name);
        for (int i = 0; i < 4; i++) s.append('\t').append(Math.round(ax[i] * 1000));
        for (int i = 0; i < 17; i++) {
            float v = down[i] || latch[i] ? 1 : 0;
            if (trig && i == 6) v = l2; if (trig && i == 7) v = r2;
            if (i == 12 && hy < -.5f || i == 13 && hy > .5f || i == 14 && hx < -.5f || i == 15 && hx > .5f) v = 1;
            s.append('\t').append(Math.round(v * 100)); latch[i] = false;
        }
        s.append('\n');
    }
}
