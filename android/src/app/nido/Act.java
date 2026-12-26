package app.nido;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Actualizaciones: busca la versión nueva, la descarga, la revisa y la instala. */
class Act {
  static final String CH = "actualizaciones";

  static int mia(Context c) { try { return (int) c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode(); } catch (PackageManager.NameNotFoundException e) { return 0; } }
  static File nuevo(Context c) { File d = new File(c.getCacheDir(), "act"); d.mkdirs(); return new File(d, "verdy.apk"); }

  static String sha(File f) throws Exception {
    MessageDigest m = MessageDigest.getInstance("SHA-256"); byte[] t = new byte[65536]; int n;
    try (InputStream i = new FileInputStream(f)) { while ((n = i.read(t)) > 0) m.update(t, 0, n); }
    StringBuilder s = new StringBuilder(); for (byte b : m.digest()) s.append(String.format("%02x", b)); return s.toString();
  }
  /** Página pública con version.json y el APK. La firma se revisa antes de instalar. */
  static String WEB = "https://remberv15.github.io/verdy/";
  static HttpURLConnection abre(String f) throws IOException {
    HttpURLConnection h = (HttpURLConnection) new URL(WEB + f).openConnection(); h.setConnectTimeout(15000); h.setReadTimeout(20000); h.setUseCaches(false);
    if (h.getResponseCode() != 200) { int k = h.getResponseCode(); h.disconnect(); throw new IOException("http " + k); }
    return h;
  }
  static String info() throws IOException, JSONException {
    HttpURLConnection h = abre("version.json?t=" + System.currentTimeMillis() / 60000);
    try (InputStream i = h.getInputStream()) { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] t = new byte[4096]; int n; while ((n = i.read(t)) > 0 && b.size() < 20000) b.write(t, 0, n); return new JSONObject(b.toString("UTF-8")).toString(); } finally { h.disconnect(); }
  }
  static volatile int turno;
  /** Descarga y revisa; va contando el avance de 0 a 100. */
  static String baja(Context c, String f, String sha, java.util.function.IntConsumer va) throws Exception {
    if (!f.matches("Verdy-[0-9.]{1,12}\\.apk")) return "ajeno";
    int yo = ++turno;
    activas.incrementAndGet();
    try { synchronized (LLAVE) { return yo != turno ? "cancelada" : baja(c, f, sha, va, yo); } } finally { activas.decrementAndGet(); }
  }
  static final Object LLAVE = new Object();
  static final java.util.concurrent.atomic.AtomicInteger activas = new java.util.concurrent.atomic.AtomicInteger();
  /** Descarga callada: solo con wifi y sin estorbar a otra descarga. Dice si quedó lista. */
  static boolean prepara(Context c, JSONObject o) throws Exception {
    if (nuevo(c).isFile() && activas.get() == 0 && revisa(c, o.getString("sha")).isEmpty()) return true;
    if (activas.get() > 0 || c.getSystemService(android.net.ConnectivityManager.class).isActiveNetworkMetered()) return false;
    return baja(c, o.getString("f"), o.getString("sha"), p -> { }).isEmpty();
  }
  /** Descubierta con Verdy abierta: aviso en la barra y descarga callada; se instala al salir. */
  static void nueva(Context c, JSONObject o) throws Exception {
    int vc = o.getInt("vc");
    if (vc <= mia(c) || !sola(c)) return;
    c.getSharedPreferences("act", 0).edit().putInt("hay", vc).commit();
    avisa(c, vc, o.optString("v"), false);
    try { prepara(c, o); } catch (Exception e) { android.util.Log.w("Nido", "descarga: " + e.getClass().getSimpleName()); }
  }
  /** El teléfono pide confirmar aunque Verdy ya se instale a sí misma: no se promete ni se intenta más. */
  static boolean pide(Context c) { SharedPreferences sp = c.getSharedPreferences("act", 0); return sp.contains("pide") ? sp.getBoolean("pide", false) : sp.getInt("vl", 0) > 0; }
  static void pidio(Context c) {
    if (Build.VERSION.SDK_INT < 31) return;
    try { if (c.getPackageName().equals(c.getPackageManager().getInstallSourceInfo(c.getPackageName()).getInstallingPackageName())) c.getSharedPreferences("act", 0).edit().putBoolean("pide", true).commit(); } catch (PackageManager.NameNotFoundException e) { }
  }
  /** Si puede instalarse sola, sin botones. Se intenta una vez por versión; si el teléfono pide confirmar, ya no. */
  static boolean puede(Context c, int vc) {
    return Build.VERSION.SDK_INT >= 31 && sola(c) && !pide(c) && c.getPackageManager().canRequestPackageInstalls() && c.getSharedPreferences("act", 0).getInt("sola", 0) < vc;
  }
  /** Al salir de Verdy: si hay versión nueva pendiente, se instala a los pocos minutos. */
  static void alSalir(Context c) {
    int hay = c.getSharedPreferences("act", 0).getInt("hay", 0);
    if (hay > mia(c) && puede(c, hay)) Sol.pronto(c);
  }
  private static String baja(Context c, String f, String sha, java.util.function.IntConsumer va, int yo) throws Exception {
    File parte = new File(nuevo(c).getPath() + ".parte"); HttpURLConnection h = abre(f);
    try (InputStream i = h.getInputStream(); OutputStream o = new FileOutputStream(parte)) {
      long to = Math.max(1, h.getContentLengthLong()), k = 0; int n, u = -1; byte[] t = new byte[65536];
      while ((n = i.read(t)) > 0) { if (yo != turno) return "cancelada"; o.write(t, 0, n); k += n; int p = (int) Math.min(100, k * 100 / to); if (p != u) va.accept(u = p); }
    } finally { h.disconnect(); }
    if (!parte.renameTo(nuevo(c))) return "incompleto";
    return revisa(c, sha);
  }

  static Set<String> firmas(PackageInfo p) { Set<String> s = new HashSet<>(); if (p != null && p.signingInfo != null) for (Signature x : p.signingInfo.getApkContentsSigners()) s.add(x.toCharsString()); return s; }
  /** Vacío si el archivo llegó completo, es Verdy, está firmado igual y es más nuevo. */
  static String revisa(Context c, String sha) throws Exception {
    File f = nuevo(c); PackageManager m = c.getPackageManager();
    if (!sha.equals(sha(f))) { f.delete(); return "incompleto"; }
    PackageInfo n = m.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNING_CERTIFICATES), y = m.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
    if (n == null || !c.getPackageName().equals(n.packageName) || !firmas(y).equals(firmas(n))) { f.delete(); return "ajeno"; }
    if (n.getLongVersionCode() <= y.getLongVersionCode()) { f.delete(); return "vieja"; }
    return "";
  }
  /** Verdy se actualiza a sí misma: desde Android 12 no hace falta confirmar cada vez, si el teléfono lo permite. */
  static void instala(Context c) throws IOException {
    PackageInstaller pi = c.getPackageManager().getPackageInstaller();
    for (PackageInstaller.SessionInfo s : pi.getMySessions()) try { pi.abandonSession(s.getSessionId()); } catch (SecurityException e) { }
    PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    p.setAppPackageName(c.getPackageName()); p.setSize(nuevo(c).length());
    if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
    int id = pi.createSession(p);
    try (PackageInstaller.Session s = pi.openSession(id)) {
      try (OutputStream o = s.openWrite("verdy", 0, nuevo(c).length()); InputStream in = new FileInputStream(nuevo(c))) { byte[] t = new byte[65536]; int n; while ((n = in.read(t)) > 0) o.write(t, 0, n); s.fsync(o); }
      // Android agrega el resultado al aviso, por eso no puede ser inmutable; va dirigido solo a esta clase.
      s.commit(PendingIntent.getBroadcast(c, 7, new Intent(c, Rx.class), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
    } catch (IOException | RuntimeException e) { pi.abandonSession(id); throw e; }
  }

  /** Instalación pedida con el botón. Si el análisis del teléfono la interrumpe, se retoma al volver a Verdy. */
  static final long RATO = 600000L;
  static volatile Intent conf; static volatile long mano, abierto; static volatile int otra;
  static boolean enMano() { return System.currentTimeMillis() - mano < RATO; }
  static void mano(Context c, int vc) { mano = System.currentTimeMillis(); otra = 0; conf = null; c.getSharedPreferences("act", 0).edit().putLong("mano", mano).putInt("manoVc", vc).commit(); }
  /** La app se cerró a media instalación: al abrir se vuelve a mostrar la ventana. Solo una vez. */
  static boolean pendiente(Context c) {
    SharedPreferences sp = c.getSharedPreferences("act", 0); long t = sp.getLong("mano", 0);
    if (t == 0 || t == mano) return false;
    sp.edit().remove("mano").commit();
    return System.currentTimeMillis() - t < RATO && sp.getInt("manoVc", 0) > mia(c);
  }
  static boolean confirma(Context c, Intent q) {
    try { abierto = System.currentTimeMillis(); c.startActivity(new Intent(q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; } catch (ActivityNotFoundException | SecurityException e) { return false; }
  }
  /** Al volver a Verdy con la confirmación a medias: se abre otra vez, una sola vez; después queda el botón. */
  static void sigue(Context c) {
    if (conf == null || !enMano() || System.currentTimeMillis() - abierto < 1500) return;
    if (otra++ == 0 && confirma(c, conf)) return;
    Main.act(PackageInstaller.STATUS_FAILURE_ABORTED);
  }

  /** Lo que responde Android al instalar. */
  public static class Rx extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
      int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
      if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) pidio(c);
      if (enMano()) {
        Intent q = s == PackageInstaller.STATUS_PENDING_USER_ACTION ? i.getParcelableExtra(Intent.EXTRA_INTENT) : null;
        if (q != null && confirma(c, q)) { conf = q; return; }
        conf = null;
        if (s == PackageInstaller.STATUS_SUCCESS) return;
        // Duró lo suficiente para ser el análisis y no un "Cancelar": se intenta de nuevo una vez.
        if (s == PackageInstaller.STATUS_FAILURE_ABORTED && System.currentTimeMillis() - abierto > 6000 && otra++ == 0 && nuevo(c).isFile()) {
          Context a = c.getApplicationContext();
          new Thread(() -> { try { instala(a); } catch (IOException | RuntimeException e) { Main.act(PackageInstaller.STATUS_FAILURE_ABORTED); } }).start();
          return;
        }
        android.util.Log.w("Nido", "instalar " + s); Main.act(s == PackageInstaller.STATUS_PENDING_USER_ACTION ? PackageInstaller.STATUS_FAILURE : s); return;
      }
      if (s != PackageInstaller.STATUS_SUCCESS && !Main.visible) { // Verdy está cerrada: no se abre nada, queda el aviso
        SharedPreferences sp = c.getSharedPreferences("act", 0);
        if (s != PackageInstaller.STATUS_PENDING_USER_ACTION) android.util.Log.w("Nido", "instalar " + s);
        avisa(c, sp.getInt("sola", 0), sp.getString("nom", ""), true); return;
      }
      if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
        Intent q = i.getParcelableExtra(Intent.EXTRA_INTENT);
        if (q != null) try { c.startActivity(q.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (ActivityNotFoundException | SecurityException e) { }
        s = PackageInstaller.STATUS_FAILURE;
      }
      if (s != PackageInstaller.STATUS_SUCCESS) { android.util.Log.w("Nido", "instalar " + s + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)); Main.act(s); }
    }
  }

  /** Al actualizarse, Android cierra la app: se avisa para volver a entrar. */
  static void lista(Context c) {
    nuevo(c).delete(); NotificationManager nm = canal(c); nm.cancel("version", 3);
    if (!nm.areNotificationsEnabled()) return;
    nm.notify("version", 3, new Notification.Builder(c, CH).setSmallIcon(R.drawable.bell).setColor(0xFF1B6B3A).setContentTitle("Verdy se actualizó").setContentText("Toca para abrirla.").setAutoCancel(true)
      .setContentIntent(PendingIntent.getActivity(c, 8, new Intent(c, Main.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
  }
  static NotificationManager canal(Context c) { NotificationManager nm = c.getSystemService(NotificationManager.class); nm.createNotificationChannel(new NotificationChannel(CH, "Actualizaciones de Verdy", NotificationManager.IMPORTANCE_HIGH)); nm.deleteNotificationChannel("actualizacion"); return nm; }

  /** Cada persona elige: automática (lo normal), o a mano: solo un aviso cada 2 días y nada se descarga. */
  static boolean sola(Context c) { return c.getSharedPreferences("act", 0).getBoolean("auto", true); }
  static void modo(Context c, boolean auto) {
    c.getSharedPreferences("act", 0).edit().putBoolean("auto", auto).putLong("t", 0).putLong("tm", auto ? 0 : System.currentTimeMillis()).commit();
    vivo(c);
    if (!auto) canal(c).cancel("version", 3);
  }

  static final String REVISA = "app.nido.REVISA";
  static final long CADA = 1800000L, DOSDIAS = 172800000L; // automática cada 30 minutos; a mano cada 2 días
  /** Mantiene puesta la revisión. Las tareas de fondo se retrasan o se borran cuando el teléfono duerme la app; esta alarma, igual que la de los recordatorios, sí la despierta. */
  static void vivo(Context c) {
    Sol.pon(c);
    if (!c.getSharedPreferences("act", 0).contains("pide")) c.getSharedPreferences("act", 0).edit().putBoolean("pide", pide(c)).commit();
    AlarmManager am = c.getSystemService(AlarmManager.class);
    PendingIntent p = PendingIntent.getBroadcast(c, 9, new Intent(c, Alarm.class).setAction(REVISA), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    long at = System.currentTimeMillis() + CADA;
    if (!sola(c)) at = Math.max(at, c.getSharedPreferences("act", 0).getLong("tm", 0) + DOSDIAS);
    if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
  }
  /** Revisión corta: solo mira si hay versión nueva y avisa. En automático la descarga queda para la tarea de fondo; a mano no se descarga nada. */
  static void mira(Context c) {
    SharedPreferences sp = c.getSharedPreferences("act", 0); long t = System.currentTimeMillis();
    if (Math.abs(t - sp.getLong("tm", 0)) < (sola(c) ? 600000L : DOSDIAS)) return;
    try {
      JSONObject o = new JSONObject(info()); int vc = o.getInt("vc");
      sp.edit().putLong("tm", t).commit();
      if (!sola(c)) vivo(c); // la siguiente, dentro de 2 días
      if (vc <= mia(c)) return;
      avisa(c, vc, o.optString("v"), false);
      sp.edit().putInt("hay", vc).commit();
      if (!Main.visible && (puede(c, vc) || sola(c) && pide(c))) Sol.pronto(c);
    } catch (Exception e) { android.util.Log.w("Nido", "revisar: " + e.getClass().getSimpleName()); }
  }

  /** En segundo plano, cada 15 minutos: busca, avisa, descarga con wifi y, si Verdy está cerrada, se instala sola. */
  static void busca(Context c) { busca(c, false); }
  static void busca(Context c, boolean ya) {
    if (!sola(c)) return;
    SharedPreferences sp = c.getSharedPreferences("act", 0); long t = System.currentTimeMillis();
    if (!ya && Math.abs(t - sp.getLong("t", 0)) < 840000L) return;
    try {
      JSONObject o = new JSONObject(info()); int vc = o.getInt("vc");
      if (vc > mia(c)) {
        // Primero el aviso en la barra; instalarse sola espera a un turno siguiente para que se alcance a ver.
        avisa(c, vc, o.optString("v"), false);
        boolean visto = !canal(c).areNotificationsEnabled() || t - sp.getLong("nt", t) > 150000L;
        sp.edit().putInt("hay", vc).commit();
        boolean lista = prepara(c, o);
        if (!lista && !c.getSystemService(android.net.ConnectivityManager.class).isActiveNetworkMetered()) return; // se vuelve a intentar en el próximo turno
        // Recién salió de Verdy (quizá está eligiendo una foto): se espera al próximo turno.
        if (lista && !Main.visible && t - Main.oculta <= 180000L) return;
        // Una sola vez por versión: si el teléfono pide confirmar, queda el aviso.
        if (lista && visto && !Main.visible && !Main.eligiendo && t - Main.oculta > 180000L && puede(c, vc)) {
          sp.edit().putInt("sola", vc).putLong("t", t).putString("nom", o.optString("v")).commit();
          instala(c);
          return;
        }
        if (lista && visto && !Main.visible && pide(c)) { sp.edit().putBoolean("pide", true).commit(); avisa(c, vc, o.optString("v"), true); }
      }
      sp.edit().putLong("t", t).commit();
    } catch (Exception e) { android.util.Log.w("Nido", "versión: " + e.getClass().getSimpleName()); }
  }
  /** Aviso en la barra de notificaciones, una vez por versión; otra más si ya se descargó y el teléfono pide confirmar. */
  static synchronized void avisa(Context c, int vc, String v, boolean lista) {
    SharedPreferences sp = c.getSharedPreferences("act", 0);
    if (vc <= mia(c) || (sola(c) || lista) && sp.getInt(lista ? "vl" : "v", 0) >= vc) return; // a mano se recuerda en cada búsqueda
    NotificationManager nm = canal(c);
    if (!nm.areNotificationsEnabled()) return;
    PendingIntent open = PendingIntent.getActivity(c, 6, new Intent(c, Main.class).setAction(Wid.GO + "version"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    nm.notify("version", 3, new Notification.Builder(c, CH).setSmallIcon(R.drawable.bell).setColor(0xFF1B6B3A).setContentTitle(lista ? "La actualización de Verdy ya se descargó" : "Hay una actualización nueva de Verdy").setContentText(lista ? "Toca para instalar la " + v + "." : "Toca para actualizar a la " + v + ".").setAutoCancel(true).setContentIntent(open).build());
    sp.edit().putInt("v", vc).putInt(lista ? "vl" : "v", vc).putLong("nt", System.currentTimeMillis()).commit();
  }
}
