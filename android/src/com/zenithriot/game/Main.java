package com.zenithriot.game;

import android.app.Activity;
import android.content.Context;
import android.hardware.input.InputManager;
import android.os.*;
import android.view.*;
import android.webkit.*;
import java.io.*;
import java.util.*;

public class Main extends Activity implements InputManager.InputDeviceListener {
    static final String HOST = "zenithriot.game.local", HOME = "https://" + HOST + "/index.html";
    final List<Pad> pads = new ArrayList<Pad>();
    WebView web; InputManager im;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(0xFFFF5A43);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false); web.setHorizontalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setTextZoom(100); s.setSupportZoom(false);
        web.addJavascriptInterface(new Bridge(), "ZRNative");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String path = r.getUrl().getPath();
                if (!HOST.equals(r.getUrl().getHost()) || path == null || path.contains("..")) return none();
                String type = path.endsWith(".html") ? "text/html" : path.endsWith(".woff2") ? "font/woff2" : "application/octet-stream";
                try { return new WebResourceResponse(type, path.endsWith(".html") ? "utf-8" : null, getAssets().open(path.substring(1))); }
                catch (IOException e) { return none(); }
            }
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !HOST.equals(r.getUrl().getHost()); }
        });
        setContentView(web);
        im = (InputManager) getSystemService(Context.INPUT_SERVICE);
        im.registerInputDeviceListener(this, null);
        web.loadUrl(HOME);
        web.requestFocus();
    }
    static WebResourceResponse none() { return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0])); }

    /* ---- controllers ---- */
    static boolean isPad(InputDevice d) {
        if (d == null || d.isVirtual()) return false;
        int s = d.getSources();
        return (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }
    Pad padFor(InputDevice d) {
        synchronized (pads) {
            for (Pad p : pads) if (p.live && p.dev == d.getId()) return p;
            String key = d.getDescriptor();
            for (Pad p : pads) if (!p.live && p.key.equals(key)) { p.live = true; p.dev = d.getId(); p.clear(); return p; }
            String nm = String.valueOf(d.getName()).replaceAll("[\\t\\n]", " ") + String.format(Locale.US, " (Vendor: %04x Product: %04x)", d.getVendorId(), d.getProductId());
            Pad p = new Pad(pads.size(), key, nm, d.getId()); pads.add(p); return p;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        InputDevice d = e.getDevice();
        if (isPad(d) && Pad.map(e.getKeyCode()) >= 0) { padFor(d).key(e.getKeyCode(), e.getAction() == KeyEvent.ACTION_DOWN); return true; }
        return super.dispatchKeyEvent(e);
    }
    static float pick(MotionEvent e, InputDevice d, int a, int b) {
        float v = 0; if (d.getMotionRange(a, e.getSource()) != null) v = e.getAxisValue(a);
        if (d.getMotionRange(b, e.getSource()) != null) v = Math.max(v, e.getAxisValue(b)); return Math.max(0, v);
    }
    static boolean has(MotionEvent e, InputDevice d, int a) { return d.getMotionRange(a, e.getSource()) != null; }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        InputDevice d = e.getDevice();
        if (isPad(d) && e.isFromSource(InputDevice.SOURCE_JOYSTICK) && e.getAction() == MotionEvent.ACTION_MOVE) {
            boolean trig = (has(e, d, MotionEvent.AXIS_LTRIGGER) || has(e, d, MotionEvent.AXIS_BRAKE)) && (has(e, d, MotionEvent.AXIS_RTRIGGER) || has(e, d, MotionEvent.AXIS_GAS));
            padFor(d).axes(e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y), e.getAxisValue(MotionEvent.AXIS_Z), e.getAxisValue(MotionEvent.AXIS_RZ),
                pick(e, d, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE), pick(e, d, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS),
                e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y), trig);
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    @Override public void onInputDeviceAdded(int id) {}
    @Override public void onInputDeviceChanged(int id) {}
    @Override public void onInputDeviceRemoved(int id) { synchronized (pads) { for (Pad p : pads) if (p.dev == id && p.live) { p.live = false; p.clear(); } } }

    final class Bridge {
        @JavascriptInterface public String pads() {
            StringBuilder s = new StringBuilder();
            synchronized (pads) { for (Pad p : pads) if (p.live && p.seen) p.write(s); }
            return s.toString();
        }
        @JavascriptInterface public void rumble(int slot, int strength, int ms) {
            int id = -1; synchronized (pads) { if (slot >= 0 && slot < pads.size() && pads.get(slot).live) id = pads.get(slot).dev; }
            InputDevice d = id < 0 ? null : InputDevice.getDevice(id); if (d == null) return;
            Vibrator v = d.getVibrator(); if (v == null || !v.hasVibrator()) return;
            ms = Math.max(10, Math.min(1000, ms)); int amp = Math.max(1, Math.min(255, strength));
            try {
                Class<?> c = Class.forName("android.os.VibrationEffect");
                Object fx = c.getMethod("createOneShot", long.class, int.class).invoke(null, (long) ms, amp);
                Vibrator.class.getMethod("vibrate", c).invoke(v, fx);
            } catch (Throwable t) { try { v.vibrate(ms); } catch (Throwable u) { } }
        }
        @JavascriptInterface public void copy(final String text) { runOnUiThread(new Runnable() { public void run() {
            ((android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Zenith Riot invite", text)); } }); }
        @JavascriptInterface public void exit() { runOnUiThread(new Runnable() { public void run() { moveTaskToBack(true); } }); }
    }

    /* ---- window ---- */
    @Override public void onBackPressed() { web.evaluateJavascript("window.zrBack&&zrBack()", null); }
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) { hideBars(); web.requestFocus(); } else synchronized (pads) { for (Pad p : pads) p.clear(); }
    }
    void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); hideBars(); }
    @Override protected void onDestroy() { im.unregisterInputDeviceListener(this); web.destroy(); super.onDestroy(); }
}
