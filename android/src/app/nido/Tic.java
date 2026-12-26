package app.nido;

import android.app.job.*;
import android.content.*;
import android.os.*;
import android.webkit.*;
import org.json.*;

/** Tareas completadas desde el widget. Quedan en una lista y la misma página las aplica, sin abrir Verdy: así cuentan los puntos y las que se repiten. */
public class Tic extends JobService {
  static final int JOB = 42, DIBUJA = 43, TRAE = 44, SUBE = 45;
  static final long PAUSA = 8000; // tiempo para deshacer
  static SharedPreferences sp(Context c) { return c.getSharedPreferences("widgets", 0); }

  static synchronized JSONObject cola(Context c) { try { return new JSONObject(sp(c).getString("cola", "{}")); } catch (JSONException e) { return new JSONObject(); } }
  /** Marca o desmarca una tarea; la fecha evita completar por error la siguiente repetición. */
  static synchronized void marca(Context c, String id, String fecha) {
    JSONObject q = cola(c);
    try { if (q.has(id)) q.remove(id); else q.put(id, new JSONObject().put("d", fecha).put("at", System.currentTimeMillis())); } catch (JSONException e) { return; }
    guarda(c, q);
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (q.length() == 0) js.cancel(JOB);
    else js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, Tic.class)).setMinimumLatency(PAUSA).setOverrideDeadline(PAUSA + 7000).build());
  }
  static synchronized void quita(Context c, String id) { JSONObject q = cola(c); if (q.remove(id) != null) guarda(c, q); }
  private static void guarda(Context c, JSONObject q) { sp(c).edit().putString("cola", q.toString()).commit(); }
  /** Lo que ya se puede aplicar. Lo que nadie encontró en una semana se olvida. */
  static synchronized String lista(Context c, boolean ya) {
    JSONObject q = cola(c), r = new JSONObject(); long t = System.currentTimeMillis(); boolean cambia = false;
    for (String id : new java.util.ArrayList<>(claves(q))) {
      JSONObject o = q.optJSONObject(id); long at = o == null ? 0 : o.optLong("at");
      if (t - at > 7 * 86400000L) { q.remove(id); cambia = true; }
      else if (ya || t - at >= PAUSA - 500) try { r.put(id, o); } catch (JSONException e) { }
    }
    if (cambia) guarda(c, q);
    return r.toString();
  }
  static java.util.List<String> claves(JSONObject q) { java.util.List<String> l = new java.util.ArrayList<>(); for (java.util.Iterator<String> i = q.keys(); i.hasNext(); ) l.add(i.next()); return l; }

  /** Con algún widget puesto: cada hora se vuelve a dibujar, aun sin internet, y cada 3 horas trae lo nuevo. */
  static void repasa(Context c) {
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (js.getPendingJob(DIBUJA) == null) js.schedule(new JobInfo.Builder(DIBUJA, new ComponentName(c, Tic.class)).setPeriodic(3600000L).setPersisted(true).build());
    if (js.getPendingJob(TRAE) == null) js.schedule(new JobInfo.Builder(TRAE, new ComponentName(c, Tic.class)).setPeriodic(3 * 3600000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
  }
  static boolean hay(Context c) {
    android.appwidget.AppWidgetManager m = c.getSystemService(android.appwidget.AppWidgetManager.class);
    if (m != null) for (Class<?> k : new Class<?>[]{Wid.Fechas.class, Wid.Agenda.class, Wid.Dinero.class, Wid.Cal.class, Wid.Nota.class}) if (m.getAppWidgetIds(new ComponentName(c, k)).length > 0) return true;
    return false;
  }

  WebView w; JobParameters p; boolean trae;
  final Handler h = new Handler(Looper.getMainLooper());

  @Override public boolean onStartJob(JobParameters q) {
    if (q.getJobId() == DIBUJA) {
      if (hay(this)) Wid.refresh(this); else { JobScheduler js = getSystemService(JobScheduler.class); js.cancel(DIBUJA); js.cancel(TRAE); }
      return false;
    }
    trae = q.getJobId() != JOB;
    if (q.getJobId() == SUBE) sp(this).edit().remove("sube").apply();
    if (trae ? w != null || Sol.read(this).isEmpty() : cola(this).length() == 0) return false;
    if (w != null) { jobFinished(p, false); fin(); }
    Main m = Main.yo.get();
    if (m != null && !m.isDestroyed() && m.w != null) { // la página ya está abierta: se le da tiempo de guardar
      m.w.evaluateJavascript("window.verdyCola&&verdyCola()", null);
      h.postDelayed(() -> jobFinished(q, false), 10000);
      return true;
    }
    p = q;
    try {
      w = new WebView(getApplicationContext());
      w.getSettings().setJavaScriptEnabled(true);
      w.getSettings().setDomStorageEnabled(true);
      w.getSettings().setAllowFileAccess(false);
      w.setWebViewClient(new WebViewClient() {
        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return Main.sirve(getApplicationContext(), r); }
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return !Main.HOST.equals(r.getUrl().getHost()); }
        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { fin(); return true; }
      });
      w.addJavascriptInterface(new Puente(), "NidoApp");
      w.loadUrl(Main.HOME);
    } catch (RuntimeException e) { android.util.Log.w("Nido", "completar", e); w = null; return false; }
    h.postDelayed(this::fin, 40000); // si no alcanza, se aplica al abrir Verdy
    return true;
  }
  void fin() {
    h.removeCallbacksAndMessages(null);
    if (w == null) return;
    w.destroy(); w = null;
    if (sp(this).getBoolean("sube", false)) getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(SUBE, new ComponentName(this, Tic.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build()); // sin internet: se sube cuando vuelva
    jobFinished(p, false);
  }
  @Override public boolean onStopJob(JobParameters q) { h.removeCallbacksAndMessages(null); if (w != null) { w.destroy(); w = null; } return false; }

  /** Lo mínimo que la página necesita para completar, actualizar los widgets y reprogramar avisos. */
  class Puente {
    @JavascriptInterface public String cola() { return lista(getApplicationContext(), false); }
    @JavascriptInterface public void colaQuita(String id) { sp(getApplicationContext()).edit().putBoolean("sube", true).commit(); quita(getApplicationContext(), id); }
    @JavascriptInterface public void colaFin() { sp(getApplicationContext()).edit().remove("sube").commit(); h.postDelayed(Tic.this::fin, trae ? 12000 : 500); }
    @JavascriptInterface public void widgets(String json) { if (!json.isEmpty()) Wid.save(getApplicationContext(), json); }
    @JavascriptInterface public void schedule(String json) { if (!json.equals("[]")) try { Alarm.replace(getApplicationContext(), json); } catch (JSONException e) { } }
  }
}
