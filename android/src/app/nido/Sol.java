package app.nido;
import android.app.*;
import android.app.job.*;
import android.content.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.*;

/** Con la app cerrada, cada cierto tiempo: avisa a quien administra si alguien pidió entrar, avisa si hay versión nueva y trae la nota de la pareja al widget. */
public class Sol extends JobService {
  static final int JOB = 40;
  static final String CH = "personas";
  static String TOKEN = "https://securetoken.googleapis.com/v1/token?key=", BASE = "https://firestore.googleapis.com/v1/projects/";
  Thread th;

  /** Fuera de las copias de seguridad de Google: aquí va la sesión. */
  static File f(Context c) { return new File(c.getNoBackupFilesDir(), "sol"); }
  static String read(Context c) { try { return new String(Files.readAllBytes(f(c).toPath()), StandardCharsets.UTF_8); } catch (IOException e) { return ""; } }

  /** La página manda la sesión, o vacío al salir. */
  static synchronized void watch(Context c, String json) {
    if (json == null || json.isEmpty()) { f(c).delete(); return; }
    if (!json.equals(read(c))) try { Files.write(f(c).toPath(), json.getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { android.util.Log.e("Nido", "sesión", e); return; }
    pon(c);
  }
  /** Queda siempre puesto: sin sesión solo busca versión nueva. */
  static void pon(Context c) {
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (js.getPendingJob(JOB) == null) js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, Sol.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(JobInfo.getMinPeriodMillis()).setPersisted(true).build());
  }

  /** Una vuelta única, a los pocos minutos de salir de Verdy, para instalar lo que ya se descargó. */
  static void pronto(Context c) {
    c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(JOB + 1, new ComponentName(c, Sol.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(200000L).setOverrideDeadline(420000L).build());
  }

  @Override public boolean onStartJob(JobParameters p) {
    boolean ya = p.getJobId() == JOB + 1;
    Thread t = new Thread(() -> { Act.busca(getApplicationContext(), ya); if (!ya) check(getApplicationContext()); jobFinished(p, false); });
    if (ya) { t.start(); return true; }
    th = t;
    th.start();
    return true;
  }
  @Override public boolean onStopJob(JobParameters p) { if (p.getJobId() == JOB && th != null) th.interrupt(); return false; }

  static void check(Context c) {
    String cfg = read(c);
    if (cfg.isEmpty()) return;
    try {
      JSONObject s = new JSONObject(cfg);
      String r = post(TOKEN + s.getString("key"), "application/x-www-form-urlencoded", "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(s.getString("tok"), "UTF-8"), null);
      String id = new JSONObject(r).getString("id_token"), docs = BASE + s.getString("proj") + "/databases/(default)/documents";
      if (s.optBoolean("adm", true)) try { people(c, cfg, docs, id); } catch (IOException | JSONException e) { android.util.Log.w("Nido", "solicitudes: " + e.getClass().getSimpleName()); }
      if (!s.optString("par").isEmpty()) note(c, cfg, s, docs, id);
    } catch (FileNotFoundException e) { watch(c, ""); // la sesión ya no sirve: la página manda otra al abrirse
    } catch (IOException | JSONException e) { android.util.Log.w("Nido", "segundo plano: " + e.getClass().getSimpleName()); }
  }

  static void people(Context c, String cfg, String docs, String id) throws IOException, JSONException {
    String q = "{\"structuredQuery\":{\"from\":[{\"collectionId\":\"access\"}],\"where\":{\"fieldFilter\":{\"field\":{\"fieldPath\":\"ok\"},\"op\":\"EQUAL\",\"value\":{\"booleanValue\":false}}}}}";
    JSONArray a = new JSONArray(post(docs + ":runQuery", "application/json", q, id)), l = new JSONArray();
    for (int i = 0; i < a.length(); i++) {
      JSONObject d = a.getJSONObject(i).optJSONObject("document");
      if (d == null) continue;
      JSONObject x = d.getJSONObject("fields"), no = x.optJSONObject("no"), n = x.optJSONObject("name");
      if (no != null && no.optBoolean("booleanValue")) continue;
      l.put(new JSONObject().put("id", x.getJSONObject("uid").getString("stringValue")).put("n", n == null ? "" : n.optString("stringValue")));
    }
    if (cfg.equals(read(c))) tell(c, l);
  }

  /** La nota más reciente que escribió la otra persona, para el widget. */
  static void note(Context c, String cfg, JSONObject s, String docs, String id) throws IOException, JSONException {
    String q = "{\"structuredQuery\":{\"from\":[{\"collectionId\":\"items\"}],\"where\":{\"fieldFilter\":{\"field\":{\"fieldPath\":\"k\"},\"op\":\"EQUAL\",\"value\":{\"stringValue\":\"msg\"}}}}}";
    JSONArray a = new JSONArray(post(docs + "/families/" + s.getString("par") + ":runQuery", "application/json", q, id));
    JSONObject best = null;
    for (int i = 0; i < a.length(); i++) {
      JSONObject d = a.getJSONObject(i).optJSONObject("document");
      if (d == null) continue;
      JSONObject x = d.getJSONObject("fields");
      long at = (long) num(x, "at");
      if (str(x, "u").equals(s.optString("uid")) || best != null && best.getLong("at") >= at || at + Wid.H24 <= System.currentTimeMillis()) continue;
      best = new JSONObject().put("t", str(x, "title")).put("n", str(x, "n").isEmpty() ? "Tu pareja" : str(x, "n")).put("at", at);
    }
    if (cfg.equals(read(c))) Wid.note(c, best);
  }
  static String str(JSONObject x, String k) { JSONObject v = x.optJSONObject(k); return v == null ? "" : v.optString("stringValue"); }
  static double num(JSONObject x, String k) { JSONObject v = x.optJSONObject(k); return v == null ? 0 : v.optDouble("integerValue", v.optDouble("doubleValue", 0)); }

  static String post(String url, String type, String body, String bearer) throws IOException {
    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
    try {
      h.setConnectTimeout(15000); h.setReadTimeout(15000); h.setDoOutput(true); h.setRequestMethod("POST"); h.setRequestProperty("Content-Type", type);
      if (bearer != null) h.setRequestProperty("Authorization", "Bearer " + bearer);
      try (OutputStream o = h.getOutputStream()) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
      int k = h.getResponseCode();
      if (k == 400 && bearer == null) throw new FileNotFoundException();
      if (k != 200) throw new IOException("http " + k);
      ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] t = new byte[8192]; int n;
      try (InputStream i = h.getInputStream()) { while ((n = i.read(t)) > 0) b.write(t, 0, n); }
      return b.toString("UTF-8");
    } finally { h.disconnect(); }
  }

  /** Avisa una sola vez por persona y quita el aviso de las que ya se atendieron. */
  static synchronized void tell(Context c, JSONArray l) throws JSONException {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    if (!on(nm)) return;
    SharedPreferences sp = c.getSharedPreferences("personas", 0);
    java.util.Set<String> old = sp.getStringSet("v", new java.util.HashSet<>()), now = new java.util.HashSet<>(old), left = new java.util.HashSet<>(old);
    for (int i = 0; i < l.length(); i++) {
      JSONObject o = l.getJSONObject(i); String id = o.getString("id"), n = o.optString("n").trim();
      left.remove(id);
      if (!now.add(id)) continue;
      PendingIntent open = PendingIntent.getActivity(c, 5, new Intent(c, Main.class).setAction(Wid.GO + "personas"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      nm.notify(id, 2, new Notification.Builder(c, CH).setSmallIcon(R.drawable.bell).setColor(0xFF1B6B3A).setContentTitle((n.isEmpty() ? "Alguien" : n) + " quiere entrar a Verdy")
        .setContentText("Toca para aceptar o rechazar.").setAutoCancel(true).setContentIntent(open).build());
    }
    for (String id : left) nm.cancel(id, 2);
    sp.edit().putStringSet("v", now).commit();
  }

  static void channel(NotificationManager nm) { nm.createNotificationChannel(new NotificationChannel(CH, "Personas que quieren entrar", NotificationManager.IMPORTANCE_HIGH)); }
  static boolean on(NotificationManager nm) { channel(nm); return nm.areNotificationsEnabled() && nm.getNotificationChannel(CH).getImportance() != NotificationManager.IMPORTANCE_NONE; }
}
