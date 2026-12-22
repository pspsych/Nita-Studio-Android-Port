package io.github.nitastudio.android;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.graphics.Rect;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Ventana única: abre el lienzo OpenGL, pide los permisos y conecta teclado, portapapeles y archivos con el editor. */
public class MainActivity extends Activity {
    static { System.loadLibrary("nitastudio"); }

    private static final int REQ_PERM = 10, REQ_ALL_FILES = 11, REQ_PICK = 12;

    private StudioView view;
    private AlertDialog dialog;
    private boolean asking, granted, deniedOnce;
    private volatile String clip = "";
    private int kbHeight;

    // ---- funciones de C++ (siempre en el hilo de OpenGL, salvo que se diga otra cosa) ----
    static native void nInit(MainActivity a, AssetManager am, String root, String fallback, String work, String ffmpeg, boolean granted);
    static native void nSurface(int w, int h, float density, boolean newContext);
    static native void nFrame();
    static native void nTouch(int action, int count, float x0, float y0, float x1, float y1);
    static native void nMouse(float x, float y, float wheel, int buttons);
    static native void nText(String s);
    static native void nKey(int code, boolean down, int meta);
    static native void nKeyboard(int h);
    static native void nBack();
    static native void nPicked(String path);
    static native void nPermission(boolean granted);
    static native void nPause(boolean p);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        granted = hasStorage();
        view = new StudioView(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        root.addView(view);
        setContentView(root);
        watchKeyboard(root);
        immersive();
        view.requestFocus();
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) { immersive(); readClip(); } }

    @SuppressWarnings("deprecation")
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override protected void onResume() {
        super.onResume();
        view.onResume();
        view.queueEvent(new Runnable() { @Override public void run() { nPause(false); } });
        checkPermission();
    }

    @Override protected void onPause() {
        view.queueEvent(new Runnable() { @Override public void run() { nPause(true); } });
        view.onPause();
        super.onPause();
    }

    // ---- permiso de archivos ----------------------------------------------------------------
    // Se comprueba cada vez que la app se abre o vuelve al frente. Si falta, se pide; si se niega, la app sigue
    // abierta con una carpeta privada y lo vuelve a pedir la próxima vez.
    private boolean hasStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            try { return (Boolean) Environment.class.getMethod("isExternalStorageManager").invoke(null); } catch (Exception e) { return false; }
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void checkPermission() {
        boolean has = hasStorage();
        if (has != granted) { granted = has; view.queueEvent(new Runnable() { @Override public void run() { nPermission(has); } }); }
        if (has) { if (dialog != null) { dialog.dismiss(); dialog = null; } return; }
        if (!asking) explain();
    }

    private void explain() {
        if (isFinishing() || (dialog != null && dialog.isShowing())) return;
        dialog = new AlertDialog.Builder(this)
                .setTitle("Permiso de archivos")
                .setMessage("Nita's Studio guarda tus mods en la carpeta NitaStudio de tu teléfono.\n\n"
                        + (Build.VERSION.SDK_INT >= 30 ? "En la siguiente pantalla activa \"Permitir acceso para administrar todos los archivos\" y vuelve atrás." : "En la siguiente ventana toca \"Permitir\"."))
                .setPositiveButton("Dar permiso", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { requestStorage(); } })
                .setNegativeButton("Ahora no", null)
                .setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface d) { immersive(); } })
                .create();
        dialog.show();
    }

    private void requestStorage() {
        asking = true;
        if (Build.VERSION.SDK_INT >= 30) {
            Uri me = Uri.parse("package:" + getPackageName());
            for (Intent i : new Intent[]{new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", me), new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"), new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)}) {
                try { startActivityForResult(i, REQ_ALL_FILES); return; } catch (Exception ignored) { }
            }
            asking = false;
        } else if (deniedOnce && !shouldShowRequestPermissionRationale(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            // "No volver a preguntar": Android ya no muestra la ventana, hay que ir a los ajustes de la app.
            Toast.makeText(this, "Entra en Permisos y activa Almacenamiento", Toast.LENGTH_LONG).show();
            try { startActivityForResult(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())), REQ_ALL_FILES); } catch (Exception e) { asking = false; }
        } else {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERM);
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code != REQ_PERM) return;
        asking = false;
        if (!hasStorage()) deniedOnce = true;
        checkPermission();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_ALL_FILES) { asking = false; return; }   // onResume comprueba el permiso a continuación
        if (code == REQ_PICK) {
            Uri u = result == RESULT_OK && data != null ? data.getData() : null;
            if (u == null) { picked(""); return; }
            new Thread(new Runnable() { @Override public void run() { picked(copyIn(u)); } }).start();
        }
    }

    // ---- lo que llama C++ (desde el hilo de OpenGL) -------------------------------------------
    void jRequestStorage() { runOnUiThread(new Runnable() { @Override public void run() { if (!hasStorage()) requestStorage(); else checkPermission(); } }); }
    void jToast(String s) { runOnUiThread(new Runnable() { @Override public void run() { Toast.makeText(MainActivity.this, s, Toast.LENGTH_SHORT).show(); } }); }
    void jQuit() { runOnUiThread(new Runnable() { @Override public void run() { finish(); } }); }
    void jKeepAwake(boolean on) { runOnUiThread(new Runnable() { @Override public void run() { if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); } }); }
    String jGetClip() { return clip; }
    void jSetClip(String s) {
        clip = s;
        runOnUiThread(new Runnable() { @Override public void run() { try { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Nita's Studio", s)); } catch (Exception ignored) { } } });
    }
    void jKeyboard(boolean show) {
        runOnUiThread(new Runnable() { @Override public void run() { InputMethodManager m = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            view.editing = show;
            if (show) { readClip(); view.requestFocus(); m.restartInput(view); m.showSoftInput(view, 0); }
            else { m.hideSoftInputFromWindow(view.getWindowToken(), 0); immersive(); } } });
    }
    void jPick(String mime) {
        runOnUiThread(new Runnable() { @Override public void run() { for (String a : new String[]{Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT}) {
                try { startActivityForResult(new Intent(a).addCategory(Intent.CATEGORY_OPENABLE).setType(mime), REQ_PICK); return; } catch (ActivityNotFoundException ignored) { }
            }
            Toast.makeText(MainActivity.this, "Este teléfono no tiene selector de archivos", Toast.LENGTH_LONG).show();
            picked(""); } });
    }
    void jShare(String path) {
        runOnUiThread(new Runnable() { @Override public void run() { String e = MimeTypeMap.getFileExtensionFromUrl(Uri.encode(new File(path).getName())), t = e == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(e.toLowerCase());
            Uri u = ShareProvider.uriFor(path);
            Intent i = new Intent(Intent.ACTION_SEND).setType(t == null ? "application/octet-stream" : t).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("", u));
            try { startActivity(Intent.createChooser(i, null)); } catch (Exception x) { Toast.makeText(MainActivity.this, "No se pudo compartir", Toast.LENGTH_SHORT).show(); } } });
    }
    boolean jLaunch(String packages) {
        for (String p : packages.split(";")) {
            Intent i = getPackageManager().getLaunchIntentForPackage(p);
            if (i != null) { runOnUiThread(new Runnable() { @Override public void run() { try { startActivity(i); } catch (Exception ignored) { } } }); return true; }
        }
        return false;
    }

    private void readClip() {
        try {
            ClipData d = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
            if (d != null && d.getItemCount() > 0) { CharSequence c = d.getItemAt(0).coerceToText(this); if (c != null) clip = c.toString(); }
        } catch (Exception ignored) { }
    }

    private void picked(String path) { view.queueEvent(new Runnable() { @Override public void run() { nPicked(path); } }); }

    private String copyIn(Uri u) {   // copia lo elegido a la carpeta de trabajo: C++ sólo entiende rutas
        String name = "archivo";
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0); } catch (Exception ignored) { }
        name = name.replaceAll("[/\\\\:*?\"<>|\\x00-\\x1f]", "_");
        File dir = new File(new File(getFilesDir(), "w/pick"), Long.toString(System.nanoTime(), 36));
        dir.mkdirs();
        File out = new File(dir, name);
        try (InputStream in = getContentResolver().openInputStream(u); OutputStream os = new FileOutputStream(out)) { pump(in, os); return out.getPath(); }
        catch (Exception e) { runOnUiThread(new Runnable() { @Override public void run() { Toast.makeText(MainActivity.this, "No se pudo leer ese archivo", Toast.LENGTH_LONG).show(); } }); return ""; }
    }
    private static void pump(InputStream in, OutputStream os) throws IOException {
        if (in == null) throw new IOException("sin datos");
        byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) os.write(b, 0, n);
    }

    // ---- primera ejecución: los recursos del editor pasan del APK a la carpeta de trabajo ---------
    void prepare() {
        File w = new File(getFilesDir(), "w"), mark = new File(w, "studio.ok");
        String id = "0";
        try { id = String.valueOf(getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime); } catch (Exception ignored) { }
        File[] old = w.listFiles();
        if (old != null) for (File f : old) if (!f.getName().equals("studio") && !f.getName().equals("studio.ok")) wipe(f);
        if (mark.exists() && mark.lastModified() / 1000 == Long.parseLong(id) / 1000) return;
        wipe(new File(w, "studio"));
        try { unpack("studio", new File(w, "studio")); mark.createNewFile(); mark.setLastModified(Long.parseLong(id)); } catch (IOException e) { android.util.Log.e("NitaStudio", "recursos", e); }
    }
    private void unpack(String a, File to) throws IOException {
        String[] l = getAssets().list(a);
        if (l != null && l.length > 0) { to.mkdirs(); for (String n : l) unpack(a + "/" + n, new File(to, n)); return; }
        try (InputStream in = getAssets().open(a); OutputStream os = new FileOutputStream(to)) { pump(in, os); }
    }
    private static void wipe(File f) { File[] l = f.listFiles(); if (l != null) for (File c : l) wipe(c); f.delete(); }

    void start() {
        File priv = getExternalFilesDir(null);
        if (priv == null) priv = getFilesDir();
        nInit(this, getAssets(), new File(Environment.getExternalStorageDirectory(), "NitaStudio").getPath(), new File(priv, "NitaStudio").getPath(), new File(getFilesDir(), "w").getPath(), getApplicationInfo().nativeLibraryDir + "/libffmpeg.so", granted);
    }

    // ---- teclado ----------------------------------------------------------------------------------
    @SuppressWarnings("deprecation")
    private void watchKeyboard(View root) {
        final int[] inset = {0};
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets in) { inset[0] = in.getSystemWindowInsetBottom(); return in; } });
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() { @Override public void onGlobalLayout() { Rect r = new Rect();
            root.getWindowVisibleDisplayFrame(r);
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            int h = Math.max(at[1] + view.getHeight() - r.bottom, Math.min(inset[0], view.getHeight() * 3 / 4));
            if (h < view.getHeight() / 7) h = 0;   // barras del sistema, no es el teclado
            if (h == kbHeight) return;
            kbHeight = h;
            final int k = h;
            view.queueEvent(new Runnable() { @Override public void run() { nKeyboard(k); } });
            if (k == 0) immersive(); } });
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) { view.queueEvent(new Runnable() { @Override public void run() { nBack(); } }); return true; }
        return super.onKeyDown(code, e);
    }

    /** Dibuja en su propio hilo y reanuda sin perder las texturas cuando el teléfono lo permite. */
    static final class Renderer implements GLSurfaceView.Renderer {
        private final MainActivity a;
        private boolean started, fresh;
        Renderer(MainActivity a) { this.a = a; }
        @Override public void onSurfaceCreated(GL10 g, EGLConfig c) { if (!started) { a.prepare(); a.start(); started = true; } fresh = true; }
        @Override public void onSurfaceChanged(GL10 g, int w, int h) { nSurface(w, h, a.getResources().getDisplayMetrics().density, fresh); fresh = false; }
        @Override public void onDrawFrame(GL10 g) { nFrame(); }
    }
}
