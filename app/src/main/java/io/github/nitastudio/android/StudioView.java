package io.github.nitastudio.android;

import android.opengl.GLSurfaceView;
import android.text.InputType;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/** Lienzo OpenGL ES 3 que recibe toques, ratón, teclado físico y teclado en pantalla. */
final class StudioView extends GLSurfaceView {
    volatile boolean editing;

    StudioView(MainActivity a) {
        super(a);
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8, 8, 8, 0, 0, 0);
        setPreserveEGLContextOnPause(true);
        setRenderer(new MainActivity.Renderer(a));
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.isFromSource(InputDevice.SOURCE_MOUSE) && e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) { mouse(e); return true; }
        int act, n = Math.min(e.getPointerCount(), 2);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN: act = 0; break;
            case MotionEvent.ACTION_MOVE: act = 1; break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: act = 2; break;
            case MotionEvent.ACTION_CANCEL: act = 3; break;
            default: return true;
        }
        final float x0 = e.getX(0), y0 = e.getY(0), x1 = n > 1 ? e.getX(1) : 0, y1 = n > 1 ? e.getY(1) : 0;
        final int a = act, c = n;
        queueEvent(new Runnable() { @Override public void run() { MainActivity.nTouch(a, c, x0, y0, x1, y1); } });
        return true;
    }

    private void mouse(MotionEvent e) {
        final float x = e.getX(), y = e.getY(), w = e.getActionMasked() == MotionEvent.ACTION_SCROLL ? e.getAxisValue(MotionEvent.AXIS_VSCROLL) : 0;
        final int b = e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL ? 0 : e.getButtonState();
        queueEvent(new Runnable() { @Override public void run() { MainActivity.nMouse(x, y, w, b); } });
    }
    @Override public boolean onHoverEvent(MotionEvent e) { if (e.isFromSource(InputDevice.SOURCE_MOUSE)) { mouse(e); return true; } return super.onHoverEvent(e); }
    @Override public boolean onGenericMotionEvent(MotionEvent e) { if (e.isFromSource(InputDevice.SOURCE_MOUSE)) { mouse(e); return true; } return super.onGenericMotionEvent(e); }

    @Override public boolean onKeyDown(int code, KeyEvent e) { return key(code, e, true) || super.onKeyDown(code, e); }
    @Override public boolean onKeyUp(int code, KeyEvent e) { return key(code, e, false) || super.onKeyUp(code, e); }
    @Override public boolean onKeyMultiple(int code, int n, KeyEvent e) { if (code == KeyEvent.KEYCODE_UNKNOWN && e.getCharacters() != null) { text(e.getCharacters()); return true; } return super.onKeyMultiple(code, n, e); }

    private boolean key(int code, KeyEvent e, boolean down) {
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE || code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_POWER) return false;
        final int meta = (e.isCtrlPressed() ? 1 : 0) | (e.isShiftPressed() ? 2 : 0) | (e.isAltPressed() ? 4 : 0);
        queueEvent(new Runnable() { @Override public void run() { MainActivity.nKey(code, down, meta); } });
        int u = e.getUnicodeChar();
        if (down && u >= 32 && u != 127 && !e.isCtrlPressed() && (u & android.view.KeyCharacterMap.COMBINING_ACCENT) == 0) text(new String(Character.toChars(u)));
        return true;
    }
    private void text(String s) { queueEvent(new Runnable() { @Override public void run() { MainActivity.nText(s); } }); }
    private void press(int code, int times) { queueEvent(new Runnable() { @Override public void run() { for (int i = 0; i < times; i++) { MainActivity.nKey(code, true, 0); MainActivity.nKey(code, false, 0); } } }); }

    @Override public boolean onCheckIsTextEditor() { return editing; }
    @Override public InputConnection onCreateInputConnection(EditorInfo o) {
        if (!editing) return null;
        o.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        o.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_FLAG_NO_ENTER_ACTION | EditorInfo.IME_ACTION_DONE;
        return new Typing();
    }

    /** Convierte lo que escribe el teclado en letras y pulsaciones; lo que está a medio componer se corrige sobre la marcha. */
    private final class Typing extends BaseInputConnection {
        private String comp = "";
        Typing() { super(StudioView.this, false); }
        private void update(String n) {
            int p = 0;
            while (p < comp.length() && p < n.length() && comp.charAt(p) == n.charAt(p)) p++;
            if (p > 0 && Character.isHighSurrogate(comp.charAt(p - 1))) p--;
            int del = comp.codePointCount(p, comp.length());
            if (del > 0) press(KeyEvent.KEYCODE_DEL, del);
            String[] lines = n.substring(p).split("\n", -1);
            for (int i = 0; i < lines.length; i++) { if (i > 0) press(KeyEvent.KEYCODE_ENTER, 1); if (!lines[i].isEmpty()) text(lines[i]); }
            comp = n;
        }
        @Override public boolean setComposingText(CharSequence t, int c) { update(t.toString()); return true; }
        @Override public boolean commitText(CharSequence t, int c) { update(t.toString()); comp = ""; return true; }
        @Override public boolean finishComposingText() { comp = ""; return true; }
        @Override public boolean setComposingRegion(int a, int b) { return true; }
        @Override public boolean deleteSurroundingText(int before, int after) { if (before > 0) press(KeyEvent.KEYCODE_DEL, before); if (after > 0) press(KeyEvent.KEYCODE_FORWARD_DEL, after); return true; }
        @Override public boolean performEditorAction(int a) { press(KeyEvent.KEYCODE_ENTER, 1); return true; }
        @Override public boolean sendKeyEvent(KeyEvent e) { if (e.getAction() == KeyEvent.ACTION_DOWN) onKeyDown(e.getKeyCode(), e); else if (e.getAction() == KeyEvent.ACTION_UP) onKeyUp(e.getKeyCode(), e); return true; }
    }
}
