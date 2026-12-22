package io.github.nitastudio.android;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Entrega a otra app sólo los archivos que el usuario ha elegido compartir en esta sesión. */
public class ShareProvider extends ContentProvider {
    private static final Map<String, File> shared = Collections.synchronizedMap(new LinkedHashMap<>());
    static Uri uriFor(String path) {
        File f = new File(path);
        String id = Long.toString(System.nanoTime(), 36);
        shared.put(id, f);
        return new Uri.Builder().scheme("content").authority("io.github.nitastudio.android.share").appendPath(id).appendPath(f.getName()).build();
    }
    private static File file(Uri u) { return u.getPathSegments().isEmpty() ? null : shared.get(u.getPathSegments().get(0)); }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { File f = file(u); if (f == null || !"r".equals(mode)) throw new FileNotFoundException(); return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        File f = file(u);
        if (p == null) p = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(p, 1);
        if (f != null) { MatrixCursor.RowBuilder r = c.newRow(); for (String k : p) r.add(OpenableColumns.DISPLAY_NAME.equals(k) ? f.getName() : OpenableColumns.SIZE.equals(k) ? (Object) f.length() : null); }
        return c;
    }
    @Override public String getType(Uri u) { File f = file(u); if (f == null) return null; int d = f.getName().lastIndexOf('.'); String t = d < 0 ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.getName().substring(d + 1).toLowerCase()); return t == null ? "application/octet-stream" : t; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
