package app.nido;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

/** Presta la imagen de una tarjeta a la app elegida, sin guardarla en la galería. */
public class Img extends ContentProvider {
  static final String A = "app.nido.img";

  static Uri guarda(Context c, byte[] d) throws IOException {
    File dir = new File(c.getCacheDir(), "img");
    dir.mkdirs();
    File[] viejas = dir.listFiles();
    if (viejas != null) for (File f : viejas) if (System.currentTimeMillis() - f.lastModified() > 86400000L) f.delete();
    File f = new File(dir, "verdy-" + System.currentTimeMillis() + ".png");
    try (FileOutputStream o = new FileOutputStream(f)) { o.write(d); }
    return Uri.parse("content://" + A + "/" + f.getName());
  }

  private File de(Uri u) throws FileNotFoundException {
    String n = u.getLastPathSegment();
    if (n == null || !n.matches("verdy-\\d+\\.png")) throw new FileNotFoundException();
    File f = new File(new File(getContext().getCacheDir(), "img"), n);
    if (!f.isFile()) throw new FileNotFoundException();
    return f;
  }

  @Override public boolean onCreate() { return true; }
  @Override public String getType(Uri u) { return "image/png"; }
  @Override public ParcelFileDescriptor openFile(Uri u, String m) throws FileNotFoundException {
    if (!"r".equals(m)) throw new FileNotFoundException("solo lectura");
    return ParcelFileDescriptor.open(de(u), ParcelFileDescriptor.MODE_READ_ONLY);
  }
  @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    if (p == null) p = new String[]{"_display_name", "_size"};
    MatrixCursor c = new MatrixCursor(p);
    try {
      File f = de(u);
      Object[] r = new Object[p.length];
      for (int i = 0; i < p.length; i++) r[i] = "_display_name".equals(p[i]) ? f.getName() : "_size".equals(p[i]) ? f.length() : "mime_type".equals(p[i]) ? "image/png" : null;
      c.addRow(r);
    } catch (FileNotFoundException e) { }
    return c;
  }
  @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
  @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
  @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
