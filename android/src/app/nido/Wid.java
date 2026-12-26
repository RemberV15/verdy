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
  static final String GO = "app.nido.ir.", DAY = "app.nido.DIA", EYE = "app.nido.OJO", MON = "app.nido.MES", TIC = "app.nido.TIC";
  static final Locale ES = new Locale("es");

  public static final class Fechas extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return fechas(c, id, d, h, now); } }
  public static final class Agenda extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return agenda(c, d, h, now); } }
  public static final class Dinero extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return dinero(c, d, h, now); } }
  public static final class Cal extends Wid { RemoteViews view(Context c, int id, JSONObject d, int h, LocalDateTime now) { return cal(c, id, d, ancho, h, now); } }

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
    for (Wid w : new Wid[]{new Fechas(), new Agenda(), new Dinero(), new Cal(), new Nota()}) w.draw(c, m, m.getAppWidgetIds(new ComponentName(c, w.getClass())));
  }

  void draw(Context c, AppWidgetManager m, int[] ids) {
    JSONObject d = data(c);
    for (int id : ids) {
      Bundle o = m.getAppWidgetOptions(id);
      ancho = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
      m.updateAppWidget(id, view(c, id, d, o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT), LocalDateTime.now()));
    }
    if (ids.length > 0) {
      Tic.repasa(c);
      long t = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5000;
      JSONObject n = note(c, System.currentTimeMillis());
      if (n != null) t = Math.min(t, n.optLong("at") + H24 + 1000);
      c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC, t, PendingIntent.getBroadcast(c, 0, new Intent(c, Cal.class).setAction(DAY), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }
  }

  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { draw(c, m, ids); }
  @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { draw(c, m, new int[]{id}); }
  @Override public void onDeleted(Context c, int[] ids) { SharedPreferences.Editor e = sp(c).edit(); for (int i : ids) e.remove("m" + i).remove("k" + i); e.apply(); }

  @Override public void onReceive(Context c, Intent i) {
    String a = String.valueOf(i.getAction());
    if (a.equals(DAY)) { SharedPreferences.Editor e = sp(c).edit(); for (String k : sp(c).getAll().keySet()) if (k.startsWith("m")) e.remove(k); e.commit(); refresh(c); }
    else super.onReceive(c, i);
  }
  /** Un toque en un widget que no abre Verdy. */
  static void hace(Context c, String a, Intent i) {
    if (a.equals(EYE)) sp(c).edit().putBoolean("oculto", !sp(c).getBoolean("oculto", false)).commit();
    else if (a.equals(TIC)) Tic.marca(c, String.valueOf(i.getStringExtra("i")), String.valueOf(i.getStringExtra("d")));
    else if (a.equals(MON)) { String k = "m" + i.getIntExtra("id", 0); sp(c).edit().putInt(k, Math.max(-11, Math.min(11, sp(c).getInt(k, 0) + i.getIntExtra("v", 0)))).commit(); }
    refresh(c);
  }

  static PendingIntent send(Context c, String action, int id, int v) {
    return PendingIntent.getActivity(c, id, new Intent(c, Toque.class).setAction(action + v).putExtra("a", action).putExtra("id", id).putExtra("v", v).addFlags(SOLO), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  static final int SOLO = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS;
  static final boolean LISTA = android.os.Build.VERSION.SDK_INT >= 31;
  /** Toque de una fila. Dentro de una lista cada fila solo aporta sus datos a un toque común. */
  static void toca(Context c, RemoteViews r, int view, boolean lista, Intent x) {
    if (lista) r.setOnClickFillInIntent(view, x);
    else r.setOnClickPendingIntent(view, PendingIntent.getActivity(c, 6, new Intent(c, Toque.class).setAction(x.getStringExtra("ir") + "|" + x.getStringExtra("i")).putExtras(x).addFlags(SOLO), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
  }
  static Intent ir(String a) { return new Intent().putExtra("ir", a); }
  /** Desde Android 12 las filas viajan con el widget: se desplazan aunque Verdy esté cerrada. Antes, solo las que caben. */
  static void pon(Context c, RemoteViews v, java.util.List<RemoteViews> l, int caben, boolean lista) {
    v.setViewVisibility(R.id.lista, lista ? View.VISIBLE : View.GONE);
    v.setViewVisibility(R.id.filas, lista ? View.GONE : View.VISIBLE);
    v.removeAllViews(R.id.filas);
    if (!lista) { for (int i = 0; i < l.size() && i < caben; i++) v.addView(R.id.filas, l.get(i)); return; }
    RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(false).setViewTypeCount(4);
    for (int i = 0; i < l.size(); i++) b.addItem(i, l.get(i));
    v.setRemoteAdapter(R.id.lista, b.build());
    v.setPendingIntentTemplate(R.id.lista, PendingIntent.getActivity(c, 7, new Intent(c, Toque.class).setAction("fila").addFlags(SOLO), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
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
  static String nom(JSONObject d, String k) {
    JSONArray a = d == null ? null : d.optJSONArray("cats");
    for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i).optString("k").equals(k)) return a.optJSONObject(i).optString("n");
    return "Mis tareas";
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

  /** Tareas y momentos de pareja de una categoría; vacía, todas. */
  static java.util.List<JSONObject> tareas(Context c, JSONObject d, String cat, LocalDate hoy) {
    java.util.List<JSONObject> r = new ArrayList<>();
    JSONArray l = d == null ? null : d.optJSONArray("items");
    for (int i = 0; l != null && i < l.length() && r.size() < 40; i++) {
      JSONObject o = l.optJSONObject(i);
      String oc = o.optString("c"), dia = o.optString("d");
      if (oc.isEmpty() || o.optString("i").isEmpty() || !cat.isEmpty() && !oc.equals(cat)) continue;
      if (o.optString("k").equals("t") ? o.optInt("v") == 1 : dia.compareTo(hoy.toString()) >= 0) r.add(o);
    }
    return r;
  }

  static RemoteViews fechas(Context c, int id, JSONObject d, int h, LocalDateTime now) { return fechas(c, id, d, h, now, LISTA); }
  static RemoteViews fechas(Context c, int id, JSONObject d, int h, LocalDateTime now, boolean lista) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_fechas);
    LocalDate hoy = now.toLocalDate();
    java.util.List<String> cs = cats(d);
    String cat = sp(c).getString("k" + id, "");
    if (!cs.contains(cat)) cat = "";
    String nom = nom(d, cat);
    v.setTextViewText(R.id.tit, d == null ? "Verdy" : nom);
    v.setViewVisibility(R.id.baja, cs.size() > 1 ? View.VISIBLE : View.GONE);
    v.setOnClickPendingIntent(R.id.cab, cs.size() > 1 ? PendingIntent.getActivity(c, id, new Intent(c, Elige.class).setAction("elige").putExtra("id", id).addFlags(SOLO), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE) : open(c, "hoy"));
    v.setOnClickPendingIntent(R.id.raiz, open(c, cat.equals("par") ? "pareja" : "hoy"));
    v.setOnClickPendingIntent(R.id.mas, open(c, "pendiente"));
    JSONObject cola = Tic.cola(c);
    java.util.List<RemoteViews> fs = new ArrayList<>();
    for (JSONObject o : tareas(c, d, cat, hoy)) {
      String it = o.optString("i"), dia = o.optString("d"), hora = o.optString("h");
      LocalDate f = dia.isEmpty() ? null : LocalDate.parse(dia);
      boolean tarea = o.optString("k").equals("t"), hecha = tarea && cola.has(it) && cola.optJSONObject(it).optString("d").equals(dia), tarde = !hecha && f != null && f.isBefore(hoy);
      RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.w_fila);
      r.setTextViewText(R.id.t, o.optString("t"));
      color(c, r, R.id.t, hecha ? R.color.wmut : R.color.wink);
      String de = cat.isEmpty() || !o.optString("l").equals(nom) ? o.optString("l") : "";
      String cuando = f == null ? "" : rel(f, hoy) + (hora.isEmpty() ? "" : ", " + hora);
      r.setTextViewText(R.id.s, hecha ? "Hecha. Toca otra vez para deshacer" : cuando + (cuando.isEmpty() || de.isEmpty() ? "" : " · ") + de);
      color(c, r, R.id.s, tarde ? R.color.whot : R.color.wmut);
      r.setViewVisibility(R.id.sub, !hecha && cuando.isEmpty() && de.isEmpty() ? View.GONE : View.VISIBLE);
      r.setViewVisibility(R.id.rel, hecha || cuando.isEmpty() ? View.GONE : View.VISIBLE);
      r.setImageViewResource(R.id.ck, !tarea ? R.drawable.w_cor : hecha ? R.drawable.w_hec : R.drawable.w_cir);
      r.setContentDescription(R.id.ck, (!tarea ? "Abrir " : hecha ? "Deshacer " : "Completar ") + o.optString("t"));
      toca(c, r, R.id.fila, lista, ir("ver:" + it));
      toca(c, r, R.id.ck, lista, tarea ? new Intent().putExtra("a", TIC).putExtra("i", it).putExtra("d", dia) : ir("ver:" + it));
      fs.add(r);
    }
    if (fs.isEmpty()) fs.add(vacio(c, d == null ? NONE : "Nada pendiente."));
    pon(c, v, fs, h <= 0 ? 2 : Math.max(1, (h - 66) / 56), lista);
    return v;
  }
  static RemoteViews vacio(Context c, String s) { RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.w_vacio); r.setTextViewText(R.id.t, s); return r; }

  static int bloque(String k) { return k.equals("t") ? R.drawable.w_bt : k.equals("c") ? R.drawable.w_bc : k.equals("p") ? R.drawable.w_bp : R.drawable.w_bh; }

  static RemoteViews agenda(Context c, JSONObject d, int h, LocalDateTime now) { return agenda(c, d, h, now, LISTA); }
  static RemoteViews agenda(Context c, JSONObject d, int h, LocalDateTime now, boolean lista) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_agenda);
    v.setOnClickPendingIntent(R.id.raiz, open(c, "calendario"));
    v.setOnClickPendingIntent(R.id.mas, open(c, "pendiente"));
    String hoy = now.toLocalDate().toString(), ya = now.format(DateTimeFormatter.ofPattern("HH:mm")), dia = hoy;
    JSONObject cola = Tic.cola(c);
    java.util.List<RemoteViews> fs = new ArrayList<>();
    JSONArray l = d == null ? null : d.optJSONArray("items");
    for (int i = 0; l != null && i < l.length() && fs.size() < 50; i++) {
      JSONObject o = l.optJSONObject(i);
      String f = o.optString("d"), k = o.optString("k"), a = o.optString("h"), z = o.optString("e"), it = o.optString("i");
      boolean tarea = k.equals("t");
      if (f.isEmpty() || f.compareTo(hoy) < 0 && !(tarea && o.optInt("v") == 1) || f.equals(hoy) && z.compareTo(a) > 0 && z.compareTo(ya) <= 0) continue;
      if (tarea && cola.has(it) && cola.optJSONObject(it).optString("d").equals(f)) continue;
      if (f.compareTo(dia) > 0) {
        if (fs.isEmpty()) fs.add(vacio(c, "Nada para hoy."));
        dia = f; LocalDate x = LocalDate.parse(f);
        RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.w_dianom);
        s.setTextViewText(R.id.t, (rel(x, now.toLocalDate()).equals("Mañana") ? "Mañana" : up(fmt(x, "EEEE"))) + ", " + fmt(x, "d MMM").replace(".", ""));
        fs.add(s);
      }
      RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.w_bloque);
      r.setInt(R.id.fila, "setBackgroundResource", bloque(o.optString("c").equals("par") && !tarea ? "p" : k));
      r.setTextViewText(R.id.t, o.optString("t"));
      r.setViewVisibility(R.id.ck, tarea ? View.VISIBLE : View.GONE);
      String s = f.compareTo(hoy) < 0 ? "Atrasado" : a.isEmpty() ? "" : a + (z.isEmpty() ? "" : " – " + z);
      r.setTextViewText(R.id.s, s);
      r.setViewVisibility(R.id.s, s.isEmpty() ? View.GONE : View.VISIBLE);
      toca(c, r, R.id.fila, lista, ir(it.isEmpty() ? "dia:" + f : "ver:" + it));
      fs.add(r);
    }
    if (fs.isEmpty()) fs.add(vacio(c, d == null ? NONE : "Nada pendiente."));
    pon(c, v, fs, h <= 0 ? 2 : Math.max(1, (h - 66) / 44), lista);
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

  static RemoteViews cal(Context c, int id, JSONObject d, int w, int h, LocalDateTime now) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_cal);
    LocalDate hoy = now.toLocalDate(), m = hoy.withDayOfMonth(1).plusMonths(sp(c).getInt("m" + id, 0));
    boolean chico = w > 0 && w < 290; // angosto: mes corto y sin botón de agregar
    v.setTextViewText(R.id.tit, up(fmt(m, chico ? "MMM yyyy" : "MMMM yyyy")).replace(".", ""));
    v.setViewVisibility(R.id.mas, chico ? View.GONE : View.VISIBLE);
    v.setOnClickPendingIntent(R.id.raiz, open(c, "calendario"));
    v.setOnClickPendingIntent(R.id.ant, send(c, MON, id, -1));
    v.setOnClickPendingIntent(R.id.sig, send(c, MON, id, 1));
    JSONObject ev = d == null ? null : d.optJSONObject("ev");
    v.setTextViewText(R.id.pie, NONE);
    v.setViewVisibility(R.id.pie, d == null ? View.VISIBLE : View.GONE);
    v.setOnClickPendingIntent(R.id.mas, open(c, "pendiente"));
    v.removeAllViews(R.id.filas);
    LocalDate f = m.minusDays(m.getDayOfWeek().getValue() - 1), fin = m.plusMonths(1);
    int sem = (int) ((ChronoUnit.DAYS.between(f, fin) + 6) / 7), alto = ((h <= 0 ? 340 : h) - 84) / sem, caben = Math.max(0, Math.min(5, (alto - 23) / 14));
    while (f.isBefore(fin)) {
      RemoteViews s = new RemoteViews(c.getPackageName(), R.layout.w_sem);
      for (int i = 0; i < 7; i++, f = f.plusDays(1)) {
        RemoteViews x = new RemoteViews(c.getPackageName(), i == 0 ? R.layout.w_dia1 : R.layout.w_dia);
        boolean today = f.equals(hoy);
        x.setTextViewText(R.id.n, String.valueOf(f.getDayOfMonth()));
        if (today) x.setInt(R.id.n, "setBackgroundResource", R.drawable.w_hoy);
        color(c, x, R.id.n, today ? R.color.wprik : f.getMonthValue() == m.getMonthValue() ? R.color.wink : R.color.wmut);
        JSONArray e = ev == null ? null : ev.optJSONArray(f.toString());
        if (e != null && caben == 0) { x.setViewVisibility(R.id.p, View.VISIBLE); x.setImageViewResource(R.id.p, e.optJSONArray(0).optString(1).equals("t") ? R.drawable.w_dot : R.drawable.w_dotf); }
        for (int q = 0; e != null && q < e.length() && q < caben; q++) {
          RemoteViews b = new RemoteViews(c.getPackageName(), R.layout.w_barra);
          b.setTextViewText(R.id.t, e.optJSONArray(q).optString(0));
          b.setInt(R.id.t, "setBackgroundResource", barra(e.optJSONArray(q).optString(1)));
          x.addView(R.id.dia, b);
        }
        x.setOnClickPendingIntent(R.id.dia, open(c, "dia:" + f));
        s.addView(R.id.sem, x);
      }
      v.addView(R.id.filas, s);
    }
    return v;
  }
  static int barra(String k) { return k.equals("t") ? R.drawable.w_rt : k.equals("c") ? R.drawable.w_rc : k.equals("p") ? R.drawable.w_rp : R.drawable.w_rh; }
}
