package app.nido;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.json.*;

/** Widgets de la pantalla de inicio. La página guarda aquí un resumen; cada widget se dibuja solo con él, sin internet. */
public abstract class Wid extends AppWidgetProvider {
  static final String GO = "app.nido.ir.", DAY = "app.nido.DIA", EYE = "app.nido.OJO", MON = "app.nido.MES", CAT = "app.nido.CAT", TIC = "app.nido.TIC.";
  static final Locale ES = new Locale("es");

  public static final class Fechas extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return fechas(c, id, d, h, ancho, now); } }
  public static final class Dinero extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return dinero(c, d, h, now); } }
  public static final class Cal extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return cal(c, id, d, h, now); } }

  public static final class Nota extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return nota(c, now); } }

  int ancho;
  abstract RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now);

  static SharedPreferences sp(Context c) { return c.getSharedPreferences("widgets", 0); }

  static void save(Context c, String json) {
    SharedPreferences.Editor e = sp(c).edit().putString("d", json);
    if (json.isEmpty()) e.remove("nota");
    else try { JSONObject o = new JSONObject(json); if (o.has("nota")) e.putString("nota", o.isNull("nota") ? "" : o.getJSONObject("nota").toString()); } catch (JSONException x) { }
    e.commit(); refresh(c);
  }
  /** Nota traída con la app cerrada; null si ya no hay. */
  static void note(Context c, JSONObject o) {
    String s = o == null ? "" : o.toString();
    if (s.equals(sp(c).getString("nota", ""))) return;
    sp(c).edit().putString("nota", s).commit(); refresh(c);
  }
  static final long H24 = 86400000L;
  /** La nota de la pareja, solo durante sus 24 horas. */
  static JSONObject note(Context c, long now) {
    try { String s = sp(c).getString("nota", ""); JSONObject o = s.isEmpty() ? null : new JSONObject(s); return o != null && now < o.optLong("at") + H24 ? o : null; } catch (JSONException e) { return null; }
  }

  static JSONObject data(Context c) {
    try { String s = sp(c).getString("d", ""); return s.isEmpty() ? null : new JSONObject(s); } catch (JSONException e) { return null; }
  }

  static void refresh(Context c) {
    AppWidgetManager m = c.getSystemService(AppWidgetManager.class);
    if (m == null) return;
    for (Wid w : new Wid[]{new Fechas(), new Dinero(), new Cal(), new Nota()}) w.draw(c, m, m.getAppWidgetIds(new ComponentName(c, w.getClass())));
  }

  void draw(Context c, AppWidgetManager m, int[] ids) {
    JSONObject d = data(c);
    for (int id : ids) {
      Bundle o = m.getAppWidgetOptions(id);
      ancho = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
      m.updateAppWidget(id, view(c, id, d, o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), LocalDateTime.now()));
    }
    if (ids.length > 0) {
      long t = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5000;
      JSONObject n = note(c, System.currentTimeMillis());
      if (n != null) t = Math.min(t, n.optLong("at") + H24 + 1000);
      c.getSystemService(AlarmManager.class).set(AlarmManager.RTC, t, send(c, DAY, 0, 0));
    }
  }

  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { draw(c, m, ids); }
  @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { draw(c, m, new int[]{id}); }
  @Override public void onDeleted(Context c, int[] ids) { SharedPreferences.Editor e = sp(c).edit(); for (int i : ids) e.remove("m" + i).remove("k" + i); e.apply(); }

  @Override public void onReceive(Context c, Intent i) {
    String a = String.valueOf(i.getAction());
    if (a.equals(DAY)) { SharedPreferences.Editor e = sp(c).edit(); for (String k : sp(c).getAll().keySet()) if (k.startsWith("m")) e.remove(k); e.commit(); refresh(c); }
    else if (a.equals(EYE)) { sp(c).edit().putBoolean("oculto", !sp(c).getBoolean("oculto", false)).commit(); refresh(c); }
    else if (a.startsWith(CAT)) {
      int id = i.getIntExtra("id", 0); java.util.List<String> l = cats(data(c)); int n = l.size();
      sp(c).edit().putString("k" + id, l.get(((Math.max(0, l.indexOf(sp(c).getString("k" + id, ""))) + i.getIntExtra("v", 0)) % n + n) % n)).commit(); refresh(c);
    } else if (a.startsWith(TIC)) { Tic.marca(c, a.substring(TIC.length()), String.valueOf(i.getStringExtra("d"))); refresh(c); }
    else if (a.startsWith(MON)) {
      String k = "m" + i.getIntExtra("id", 0);
      sp(c).edit().putInt(k, Math.max(-11, Math.min(11, sp(c).getInt(k, 0) + i.getIntExtra("v", 0)))).commit(); refresh(c);
    } else super.onReceive(c, i);
  }

  static PendingIntent send(Context c, String action, int id, int v) {
    return PendingIntent.getBroadcast(c, id, new Intent(c, Cal.class).setAction(action.equals(MON) || action.equals(CAT) ? action + v : action).putExtra("id", id).putExtra("v", v), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  static PendingIntent open(Context c, String where) {
    return PendingIntent.getActivity(c, 3, new Intent(c, Main.class).setAction(GO + where).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  /** Categorías con algo pendiente; la primera, vacía, es Todo. */
  static java.util.List<String> cats(JSONObject d) {
    java.util.List<String> l = new ArrayList<>(); l.add("");
    JSONArray a = d == null ? null : d.optJSONArray("cats");
    for (int i = 0; a != null && i < a.length(); i++) l.add(a.optJSONObject(i).optString("k"));
    return l;
  }
  static PendingIntent tic(Context c, String id, String fecha) {
    return PendingIntent.getBroadcast(c, 5, new Intent(c, Fechas.class).setAction(TIC + id).putExtra("d", fecha), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  /** Desde Android 12 el color sigue solo al modo claro u oscuro. */
  static void color(Context c, RemoteViews v, int id, int res) {
    if (android.os.Build.VERSION.SDK_INT >= 31) v.setColor(id, "setTextColor", res); else v.setTextColor(id, c.getColor(res));
  }
  static String up(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(ES) + s.substring(1); }
  static String fmt(LocalDate d, String p) { return d.format(DateTimeFormatter.ofPattern(p, ES)); }
  static String rel(LocalDate d, LocalDate h) {
    long n = ChronoUnit.DAYS.between(h, d);
    return n == 0 ? "Hoy" : n == 1 ? "Mañana" : n < 0 ? "Atrasado" : n < 7 ? up(fmt(d, "EEEE")) : "En " + n + " días";
  }
  static final String NONE = "Abre Verdy y entra a tu cuenta para ver tus datos.";

  static RemoteViews fechas(Context c, int id, JSONObject d, int h, int w, LocalDateTime now) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_fechas);
    LocalDate hoy = now.toLocalDate();
    java.util.List<String> cs = cats(d);
    String cat = sp(c).getString("k" + id, ""), nom = "Todo";
    int ci = cs.indexOf(cat);
    if (ci < 0) { ci = 0; cat = ""; }
    if (ci > 0) nom = d.optJSONArray("cats").optJSONObject(ci - 1).optString("n");
    int fl = cs.size() > 1 ? View.VISIBLE : View.GONE;
    v.setViewVisibility(R.id.ant, fl); v.setViewVisibility(R.id.sig, fl);
    v.setOnClickPendingIntent(R.id.ant, send(c, CAT, id, -1));
    v.setOnClickPendingIntent(R.id.sig, send(c, CAT, id, 1));
    v.setViewVisibility(R.id.mas, w > 0 && w < 250 && cs.size() > 1 ? View.GONE : View.VISIBLE);
    v.setOnClickPendingIntent(R.id.raiz, open(c, cat.equals("par") ? "pareja" : "hoy"));
    v.setOnClickPendingIntent(R.id.mas, open(c, "pendiente"));
    v.removeAllViews(R.id.filas);
    JSONObject cola = Tic.cola(c);
    int max = h <= 0 ? 2 : Math.max(1, Math.min(10, (h - 62) / 46)), n = 0, pend = 0;
    JSONArray l = d == null ? new JSONArray() : d.optJSONArray("items");
    for (int i = 0; l != null && i < l.length(); i++) {
      JSONObject o = l.optJSONObject(i);
      String k = o.optString("k"), hora = o.optString("h"), fin = o.optString("e"), it = o.optString("i"), dia = o.optString("d"), oc = o.optString("c");
      LocalDate f = dia.isEmpty() ? null : LocalDate.parse(dia);
      boolean tarea = k.equals("t") && o.optInt("v") == 1 && !it.isEmpty(), hecha = tarea && cola.has(it) && cola.optJSONObject(it).optString("d").equals(dia);
      if (f != null && f.isBefore(hoy) && !(k.equals("t") && o.optInt("v") == 1)) continue;
      if (f != null && f.equals(hoy) && !fin.isEmpty() && fin.compareTo(now.format(DateTimeFormatter.ofPattern("HH:mm"))) <= 0) continue;
      if (!cat.isEmpty() && !(oc.equals(cat) && (tarea || k.equals("h")))) continue;
      if (!oc.isEmpty() && !hecha && (tarea || k.equals("h"))) pend++;
      if (n >= max) continue;
      RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.w_fila);
      r.setTextViewText(R.id.num, f == null ? "–" : String.valueOf(f.getDayOfMonth()));
      if (f == null) r.setViewVisibility(R.id.mes, View.GONE); else r.setTextViewText(R.id.mes, fmt(f, "MMM").replace(".", ""));
      r.setTextViewText(R.id.t, o.optString("t"));
      String cuando = f == null ? "Sin fecha" : rel(f, hoy) + (hora.isEmpty() ? "" : ", " + hora);
      r.setTextViewText(R.id.s, hecha ? "Hecha. Toca el círculo para deshacer" : cuando + (cat.isEmpty() || !o.optString("l").equals(nom) ? " · " + o.optString("l") : ""));
      color(c, r, R.id.s, !hecha && f != null && f.isBefore(hoy) ? R.color.whot : R.color.wmut);
      if (hecha) color(c, r, R.id.t, R.color.wmut);
      r.setInt(R.id.chip, "setBackgroundResource", k.equals("h") ? R.drawable.w_chip_h : k.equals("c") ? R.drawable.w_chip_c : R.drawable.w_chip_t);
      if (tarea) {
        r.setViewVisibility(R.id.ck, View.VISIBLE);
        r.setImageViewResource(R.id.ck, hecha ? R.drawable.w_hec : R.drawable.w_cir);
        r.setContentDescription(R.id.ck, (hecha ? "Deshacer " : "Completar ") + o.optString("t"));
        r.setOnClickPendingIntent(R.id.ck, tic(c, it, dia));
      }
      r.setOnClickPendingIntent(R.id.fila, open(c, it.isEmpty() ? "calendario" : "ver:" + it));
      v.addView(R.id.filas, r); n++;
    }
    v.setTextViewText(R.id.tit, d == null ? "Verdy" : nom);
    String cta = pend == 0 ? "" : pend == 1 ? "1 pendiente" : pend + " pendientes";
    v.setTextViewText(R.id.sub, cat.isEmpty() ? up(fmt(hoy, "EEEE d MMM")).replace(".", "") + (cta.isEmpty() ? "" : " · " + cta) : cta);
    if (n == 0) { RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.w_vacio); r.setTextViewText(R.id.t, d == null ? NONE : "Nada pendiente."); v.addView(R.id.filas, r); }
    return v;
  }

  static RemoteViews nota(Context c, LocalDateTime now) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_nota);
    ZonedDateTime z = now.atZone(ZoneId.systemDefault());
    JSONObject o = note(c, z.toInstant().toEpochMilli());
    boolean dentro = data(c) != null;
    if (o != null) {
      ZonedDateTime a = Instant.ofEpochMilli(o.optLong("at")).atZone(ZoneId.systemDefault());
      v.setTextViewText(R.id.tit, o.optString("n"));
      v.setTextViewText(R.id.s, (a.toLocalDate().isBefore(now.toLocalDate()) ? "Ayer, " : "") + a.format(DateTimeFormatter.ofPattern("HH:mm")));
      v.setTextViewText(R.id.t, o.optString("t"));
    } else {
      v.setTextViewText(R.id.tit, "Mi pareja");
      v.setTextViewText(R.id.s, "");
      v.setTextViewText(R.id.t, dentro ? "Sin notas por ahora." : "Abre Verdy y entra a tu cuenta.");
    }
    v.setOnClickPendingIntent(R.id.raiz, open(c, "pareja"));
    v.setOnClickPendingIntent(R.id.mas, open(c, "nota"));
    return v;
  }

  static RemoteViews dinero(Context c, JSONObject d, int h, LocalDateTime now) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_dinero);
    boolean off = sp(c).getBoolean("oculto", false), same = d != null && fmt(now.toLocalDate(), "yyyy-MM").equals(d.optString("mes"));
    String x = "••••", z = d == null ? "" : d.optString("cero");
    String total = d == null ? "Abre Verdy para verlo" : off ? x : d.optString("tot");
    v.setTextViewText(R.id.tot, total);
    if (h > 0 && h < 150) { // Poco alto: el total sube al lugar del título.
      v.setTextViewText(R.id.tit, total);
      v.setTextViewTextSize(R.id.tit, android.util.TypedValue.COMPLEX_UNIT_SP, d == null ? 16 : 24);
      color(c, v, R.id.tit, d != null && !off && d.optBoolean("neg") ? R.color.whot : R.color.wink);
      v.setViewVisibility(R.id.tot, View.INVISIBLE);
    }
    color(c, v, R.id.tot, d != null && !off && d.optBoolean("neg") ? R.color.whot : R.color.wink);
    v.setTextViewText(R.id.inn, d == null ? "" : "Entró " + (off ? x : same ? d.optString("inn") : z));
    v.setTextViewText(R.id.out, d == null ? "" : "Salió " + (off ? x : same ? d.optString("out") : z));
    v.setImageViewResource(R.id.ojo, off ? R.drawable.w_ojono : R.drawable.w_ojo);
    v.setOnClickPendingIntent(R.id.ojo, send(c, EYE, 0, 0));
    v.setOnClickPendingIntent(R.id.raiz, open(c, "dinero"));
    v.setOnClickPendingIntent(R.id.gaste, open(c, "gaste"));
    v.setOnClickPendingIntent(R.id.mic, open(c, "dictar"));
    return v;
  }

  static RemoteViews cal(Context c, int id, JSONObject d, int h, LocalDateTime now) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_cal);
    LocalDate hoy = now.toLocalDate(), m = hoy.withDayOfMonth(1).plusMonths(sp(c).getInt("m" + id, 0));
    v.setTextViewText(R.id.tit, up(fmt(m, "MMMM yyyy")));
    v.setOnClickPendingIntent(R.id.raiz, open(c, "calendario"));
    v.setOnClickPendingIntent(R.id.ant, send(c, MON, id, -1));
    v.setOnClickPendingIntent(R.id.sig, send(c, MON, id, 1));
    Map<String, String> hol = new HashMap<>(); Set<String> marks = new HashSet<>(); String next = "";
    JSONArray l = d == null ? null : d.optJSONArray("hol"), k = d == null ? null : d.optJSONArray("marks");
    boolean cur = m.equals(hoy.withDayOfMonth(1));
    String desde = (cur ? hoy : m).toString(), best = "9";
    for (int i = 0; l != null && i < l.length(); i++) {
      JSONObject o = l.optJSONObject(i); String f = o.optString("d"), t = o.optString("k");
      if (!t.equals(hol.get(f)) && !"a".equals(hol.get(f))) hol.put(f, t);
      if (!t.equals("t") && !t.equals("s") && f.compareTo(desde) >= 0 && f.compareTo(best) < 0) { best = f; next = o.optString("n"); }
    }
    for (int i = 0; k != null && i < k.length(); i++) marks.add(k.optString(i));
    v.setTextViewText(R.id.pie, d == null ? NONE : next.isEmpty() ? "" : best.equals(hoy.toString()) ? "Hoy: " + next : "Próximo asueto: " + next + ", " + fmt(LocalDate.parse(best), "d MMM").replace(".", ""));
    v.setViewVisibility(R.id.pie, h > 0 && h < 290 ? View.GONE : View.VISIBLE);
    v.removeAllViews(R.id.filas);
    LocalDate f = m.minusDays(m.getDayOfWeek().getValue() - 1);
    while (f.isBefore(m.plusMonths(1))) {
      RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.w_sem);
      for (int i = 0; i < 7; i++, f = f.plusDays(1)) {
        RemoteViews x = new RemoteViews(c.getPackageName(), R.layout.w_dia);
        if (f.getMonthValue() == m.getMonthValue()) {
          String z = f.toString(), t = hol.get(z);
          boolean asu = "a".equals(t) || "s".equals(t), today = f.equals(hoy);
          x.setTextViewText(R.id.n, String.valueOf(f.getDayOfMonth()));
          if (today || asu) x.setInt(R.id.n, "setBackgroundResource", today ? R.drawable.w_hoy : R.drawable.w_asu);
          if (today) color(c, x, R.id.n, R.color.wprik);
          if (marks.contains(z) || t != null) { x.setViewVisibility(R.id.p, View.VISIBLE); x.setImageViewResource(R.id.p, t != null ? R.drawable.w_dotf : R.drawable.w_dot); }
        }
        s.addView(R.id.sem, x);
      }
      v.addView(R.id.filas, s);
    }
    return v;
  }
}
