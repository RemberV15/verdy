package app.nido;
import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.*;

public class Alarm extends BroadcastReceiver {
  static final String CH = "avisos";
  static SharedPreferences sp(Context c) { return c.getSharedPreferences("avisos", 0); }

  @Override public void onReceive(Context c, Intent i) { if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) Act.lista(c);
    Act.vivo(c);
    if (Act.REVISA.equals(i.getAction())) { PendingResult r = goAsync(); new Thread(() -> { try { Act.mira(c.getApplicationContext()); } finally { if (r != null) r.finish(); } }).start(); return; }
    tick(c);
  }

  /** La página manda la lista completa de pendientes con fecha. */
  static synchronized void replace(Context c, String json) throws JSONException {
    JSONArray now = new JSONArray(json), old = new JSONArray(sp(c).getString("list", "[]"));
    JSONObject seen = new JSONObject(sp(c).getString("seen", "{}")), prev = new JSONObject(), keep = new JSONObject();
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    for (int i = 0; i < old.length(); i++) prev.put(old.getJSONObject(i).getString("id"), old.getJSONObject(i).getLong("at"));
    long t = System.currentTimeMillis();
    for (int i = 0; i < now.length(); i++) {
      JSONObject o = now.getJSONObject(i); String id = o.getString("id"); long at = o.getLong("at");
      if (prev.optLong(id, -1) == at) keep.put(id, seen.optLong(id));
      else { keep.put(id, Occ.last(at, o.optLong("nag"), t)); nm.cancel(id, 1); }
      prev.remove(id);
    }
    for (java.util.Iterator<String> k = prev.keys(); k.hasNext();) nm.cancel(k.next(), 1);
    sp(c).edit().putString("list", json).putString("seen", keep.toString()).commit();
    tick(c);
  }

  static synchronized void tick(Context c) {
    try {
      JSONArray l = new JSONArray(sp(c).getString("list", "[]"));
      JSONObject seen = new JSONObject(sp(c).getString("seen", "{}"));
      long t = System.currentTimeMillis(), next = Long.MAX_VALUE;
      for (int i = 0; i < l.length(); i++) {
        JSONObject o = l.getJSONObject(i); String id = o.getString("id"); long at = o.getLong("at"), nag = o.optLong("nag"), last = Occ.last(at, nag, t);
        if (last > seen.optLong(id)) { show(c, id, o.optString("title"), o.optString("body")); seen.put(id, last); }
        next = Math.min(next, Occ.next(at, nag, t));
      }
      sp(c).edit().putString("seen", seen.toString()).commit();
      AlarmManager am = c.getSystemService(AlarmManager.class);
      PendingIntent p = PendingIntent.getBroadcast(c, 1, new Intent(c, Alarm.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      if (next == Long.MAX_VALUE) am.cancel(p);
      else if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p);
      else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, p);
    } catch (JSONException e) { android.util.Log.e("Nido", "avisos", e); }
  }

  static void channel(Context c) {
    c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH, "Recordatorios", NotificationManager.IMPORTANCE_HIGH));
  }

  static void show(Context c, String id, String title, String body) {
    channel(c);
    PendingIntent open = PendingIntent.getActivity(c, 2, new Intent(c, Main.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    c.getSystemService(NotificationManager.class).notify(id, 1, new Notification.Builder(c, CH).setSmallIcon(R.drawable.bell).setColor(0xFFCF3C10)
      .setContentTitle(title).setContentText(body).setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open).build());
  }
}
