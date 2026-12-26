package app.nido;
import android.app.Activity;
import android.content.*;
import android.os.*;
import android.webkit.*;

public class Main extends Activity {
  static final String HOST = "nido.localhost", HOME = "https://" + HOST + "/index.html";
  WebView w;
  Voice voice;
  boolean asking;
  ValueCallback<android.net.Uri[]> pick;
  String go = "";
  volatile android.net.Uri pdf;

  /** Destino pedido por un widget. */
  static String dest(Intent i) {
    String a = i == null ? null : i.getAction();
    if (a == null || !a.startsWith(Wid.GO) || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return "";
    a = a.substring(Wid.GO.length());
    return java.util.Arrays.asList("hoy", "calendario", "dinero", "dictar", "gaste", "pendiente", "personas", "nota", "pareja", "version").contains(a) || a.matches("ver:[a-z0-9]{1,40}|dia:[0-9]{4}-[0-9]{2}-[0-9]{2}") ? a : "";
  }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    Alarm.channel(this);
    if (b == null) go = dest(getIntent());
    yo = new java.lang.ref.WeakReference<>(this);
    w = new WebView(this);
    w.setBackgroundColor(getColor(R.color.bg));
    w.setHorizontalScrollBarEnabled(false);
    w.setVerticalScrollBarEnabled(false);
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setDomStorageEnabled(true);
    w.getSettings().setAllowFileAccess(false);
    w.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        return sirve(Main.this, r);
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if (HOST.equals(r.getUrl().getHost())) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (ActivityNotFoundException e) { }
        return true;
      }
    });
    w.setWebChromeClient(new WebChromeClient() {
      /** Elegir una foto o un PDF del teléfono. */
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<android.net.Uri[]> cb, FileChooserParams p) {
        if (pick != null) pick.onReceiveValue(null);
        pick = cb;
        java.util.ArrayList<String> t = new java.util.ArrayList<>();
        if (p.getAcceptTypes() != null) for (String a : p.getAcceptTypes()) for (String s : a.split(",")) if (s.contains("/")) t.add(s.trim());
        Intent in = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(t.size() == 1 ? t.get(0) : "*/*");
        if (t.size() > 1) in.putExtra(Intent.EXTRA_MIME_TYPES, t.toArray(new String[0]));
        if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) in.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(in, 7); eligiendo = true; return true; }
        catch (ActivityNotFoundException e) { pick = null; return false; }
      }
    });
    w.addJavascriptInterface(new Bridge(), "NidoApp");
    voice = new Voice(this, w);
    setContentView(w);
    w.loadUrl(HOME);
  }

  @Override protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    String d = dest(i);
    if (!d.isEmpty()) w.evaluateJavascript("window.verdyIr&&verdyIr('" + d + "')", null);
  }

  @Override protected void onActivityResult(int code, int result, Intent d) {
    super.onActivityResult(code, result, d);
    if (code == 7) eligiendo = false;
    if (code != 7 || pick == null) return;
    java.util.LinkedHashSet<android.net.Uri> l = new java.util.LinkedHashSet<>();
    if (result == RESULT_OK && d != null) {
      if (d.getData() != null) l.add(d.getData());
      for (int i = 0; d.getClipData() != null && i < d.getClipData().getItemCount(); i++) l.add(d.getClipData().getItemAt(i).getUri());
    }
    l.removeIf(u -> u == null || !"content".equals(u.getScheme()));
    pick.onReceiveValue(l.isEmpty() ? null : l.toArray(new android.net.Uri[0]));
    pick = null;
  }

  @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
    if (code == 3) battery();
    if (code == 1 && !can(android.Manifest.permission.POST_NOTIFICATIONS) && !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) settings(true);
    if (code == 4 && !can(android.Manifest.permission.RECORD_AUDIO) && !shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO)) settings(false);
    told();
    if (code != 2) return;
    if (r.length > 0 && r[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) voice.start(); else voice.send("error", "9");
  }

  static volatile boolean visible; static volatile long oculta; static volatile boolean eligiendo;
  @Override protected void onStop() { super.onStop(); Act.alSalir(getApplicationContext()); }
  @Override protected void onPause() { super.onPause(); visible = false; oculta = System.currentTimeMillis(); if (voice != null && !asking) voice.cancel(); }
  @Override protected void onResume() { super.onResume(); visible = true; asking = false; Act.vivo(this); told(); if (w != null) w.postDelayed(() -> { if (visible) Act.sigue(this); }, 700); }
  @Override protected void onDestroy() { eligiendo = false; if (voice != null) voice.close(); super.onDestroy(); }

  // Permisos
  boolean can(String p) { return checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED; }
  boolean alerts() {
    Alarm.channel(this);
    android.app.NotificationManager m = getSystemService(android.app.NotificationManager.class);
    return m.areNotificationsEnabled() && m.getNotificationChannel(Alarm.CH).getImportance() != android.app.NotificationManager.IMPORTANCE_NONE;
  }
  boolean exact() { return Build.VERSION.SDK_INT < 31 || getSystemService(android.app.AlarmManager.class).canScheduleExactAlarms(); }
  boolean awake() { return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()); }
  static boolean xiaomi() { return java.util.Arrays.asList("xiaomi", "redmi", "poco").contains(Build.MANUFACTURER.toLowerCase(java.util.Locale.ROOT)); }
  android.net.Uri me() { return android.net.Uri.parse("package:" + getPackageName()); }
  boolean open(Intent i) { try { startActivity(i); return true; } catch (ActivityNotFoundException | SecurityException e) { return false; } }
  void settings(boolean alerts) {
    if (alerts && open(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()))) return;
    open(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me()));
  }
  void battery() {
    if (awake() || open(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me()))) return;
    open(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
  }
  /** Los archivos de la página salen del APK. */
  static WebResourceResponse sirve(Context c, WebResourceRequest r) {
    if (!HOST.equals(r.getUrl().getHost())) return null;
    try {
      String f = String.valueOf(r.getUrl().getPath());
      if (f.equals("/index.html")) return new WebResourceResponse("text/html", "utf-8", c.getAssets().open("index.html"));
      if (f.equals("/fb.js") || f.equals("/config.js") || f.equals("/pdf.js") || f.equals("/ocr.js") || f.equals("/ocrw.js")) return new WebResourceResponse("text/javascript", "utf-8", c.getAssets().open(f.substring(1)));
      if (f.equals("/spa.bin")) return new WebResourceResponse("application/octet-stream", null, c.getAssets().open("spa.bin"));
    } catch (java.io.IOException e) { android.util.Log.e("Nido", "página", e); }
    return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", null, new java.io.ByteArrayInputStream(new byte[0]));
  }
  static java.lang.ref.WeakReference<Main> yo = new java.lang.ref.WeakReference<>(null);
  /** La instalación no terminó: se le dice a la página. */
  static void act(int s) { Main m = yo.get(); if (m != null) m.js("actMalo", String.valueOf(s)); }
  void js(String f, String v) { runOnUiThread(() -> w.evaluateJavascript("window.verdyAct&&verdyAct." + f + "(" + v + ")", null)); }
  void told() { if (w != null) w.evaluateJavascript("window.verdyPerm&&verdyPerm()", null); }
  void ask(String k) {
    String n = android.Manifest.permission.POST_NOTIFICATIONS, a = android.Manifest.permission.RECORD_AUDIO;
    boolean pn = Build.VERSION.SDK_INT >= 33 && !can(n);
    if (k.equals("todo")) {
      java.util.List<String> l = new java.util.ArrayList<>();
      if (pn) l.add(n);
      if (!can(a)) l.add(a);
      if (l.isEmpty()) battery(); else requestPermissions(l.toArray(new String[0]), 3);
    } else if (k.equals("avisos")) { if (pn) requestPermissions(new String[]{n}, 1); else settings(true); }
    else if (k.equals("mic")) { if (!can(a)) requestPermissions(new String[]{a}, 4); }
    else if (k.equals("bateria")) battery();
    else if (k.equals("instalar")) { if (!open(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, me()))) settings(false); }
    else if (k.equals("alarma")) { if (Build.VERSION.SDK_INT < 31 || !open(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, me()))) settings(false); }
    else if (k.equals("inicio")) { if (!open(new Intent().setComponent(new ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))) settings(false); }
  }

  public class Bridge {
    @JavascriptInterface public String perms() {
      return "{\"avisos\":" + alerts() + ",\"bateria\":" + awake() + ",\"mic\":" + can(android.Manifest.permission.RECORD_AUDIO) + ",\"alarma\":" + exact() + ",\"instalar\":" + getPackageManager().canRequestPackageInstalls() + ",\"inicio\":" + xiaomi() + "}";
    }
    // Actualizaciones
    @JavascriptInterface public int version() { return Act.mia(Main.this); }
    @JavascriptInterface public boolean actSola() { return Act.sola(getApplicationContext()); }
    @JavascriptInterface public boolean actPuede(int vc) { return Act.puede(getApplicationContext(), vc); }
    @JavascriptInterface public void actModo(boolean auto) { Act.modo(getApplicationContext(), auto); }
    @JavascriptInterface public void actBusca() { new Thread(() -> { try { String s = Act.info(); js("actVer", s); org.json.JSONObject o = new org.json.JSONObject(s); Act.nueva(getApplicationContext(), o); } catch (Exception e) { js("actVer", "null"); } }).start(); }
    @JavascriptInterface public void actBaja(String f, String sha) {
      new Thread(() -> {
        String r;
        try { r = Act.baja(getApplicationContext(), f, sha, p -> js("actVa", String.valueOf(p))); } catch (Exception e) { android.util.Log.w("Nido", "descarga", e); r = "red"; }
        js("actFin", org.json.JSONObject.quote(r));
      }).start();
    }
    @JavascriptInterface public void actPara() { Act.turno++; }
    @JavascriptInterface public boolean actLista(String sha) { try { return Act.nuevo(Main.this).isFile() && Act.revisa(Main.this, sha).isEmpty(); } catch (Exception e) { return false; } }
    @JavascriptInterface public boolean actPide() { return Act.pide(getApplicationContext()); }
    @JavascriptInterface public void actMano(int vc) { Act.mano(getApplicationContext(), vc); }
    @JavascriptInterface public boolean actSigue() { return Act.pendiente(getApplicationContext()); }
    @JavascriptInterface public boolean actInstala() {
      if (!getPackageManager().canRequestPackageInstalls()) return false;
      try { Act.instala(getApplicationContext()); } catch (java.io.IOException | RuntimeException e) { android.util.Log.e("Nido", "instalar", e); act(1); }
      return true;
    }
    @JavascriptInterface public void pedir(String k) { runOnUiThread(() -> ask(k)); }
    @JavascriptInterface public void probar() { Alarm.show(getApplicationContext(), "prueba", "Los avisos funcionan", "Así te avisará Verdy."); }
    @JavascriptInterface public void vigila(String json) { Sol.watch(getApplicationContext(), json); }
    @JavascriptInterface public void solicitudes(String json) {
      try { Sol.tell(getApplicationContext(), new org.json.JSONArray(json)); } catch (org.json.JSONException e) { android.util.Log.e("Nido", "solicitudes", e); }
    }
    @JavascriptInterface public synchronized String launch() { String d = go; go = ""; return d; }
    @JavascriptInterface public String cola() { return Tic.lista(getApplicationContext(), visible); }
    @JavascriptInterface public void colaQuita(String id) { Tic.quita(getApplicationContext(), id); }
    @JavascriptInterface public void widgets(String json) { Wid.save(getApplicationContext(), json); }
    @JavascriptInterface public boolean pinWidget(String which) {
      android.appwidget.AppWidgetManager m = getSystemService(android.appwidget.AppWidgetManager.class);
      if (!m.isRequestPinAppWidgetSupported()) return false;
      Class<?> c = "nota".equals(which) ? Wid.Nota.class : "dinero".equals(which) ? Wid.Dinero.class : "cal".equals(which) ? Wid.Cal.class : "agenda".equals(which) ? Wid.Agenda.class : Wid.Fechas.class;
      return m.requestPinAppWidget(new ComponentName(Main.this, c), null, null);
    }
    @JavascriptInterface public void listen() {
      runOnUiThread(() -> {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) voice.start();
        else { asking = true; requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 2); }
      });
    }
    @JavascriptInterface public void endListen() { runOnUiThread(() -> voice.finish()); }
    @JavascriptInterface public void stopListen() { runOnUiThread(() -> voice.cancel()); }
    @JavascriptInterface public void voiceModel() { runOnUiThread(() -> voice.download()); }
    @JavascriptInterface public void bars(String top, String bottom, boolean light) {
      int t = android.graphics.Color.parseColor(top), b = android.graphics.Color.parseColor(bottom);
      runOnUiThread(() -> {
        w.setBackgroundColor(t);
        getWindow().setStatusBarColor(t);
        getWindow().setNavigationBarColor(b);
        android.view.View d = getWindow().getDecorView();
        int m = android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR, f = d.getSystemUiVisibility();
        d.setSystemUiVisibility(light ? f | m : f & ~m);
      });
    }
    @JavascriptInterface public void schedule(String json) {
      try { Alarm.replace(getApplicationContext(), json); } catch (org.json.JSONException e) { android.util.Log.e("Nido", "lista", e); }
    }
    /** Guarda un PDF en Descargas (no pide permiso desde Android 10). */
    @JavascriptInterface public boolean guardar(String name, String b64) {
      android.net.Uri u = null;
      ContentResolver r = getContentResolver();
      try {
        byte[] d = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
        ContentValues v = new ContentValues();
        v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
        v.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
        u = r.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (u == null) return false;
        try (java.io.OutputStream o = r.openOutputStream(u)) { o.write(d); }
        v.clear();
        v.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
        r.update(u, v, null, null);
        pdf = u;
        return true;
      } catch (Exception e) {
        android.util.Log.e("Nido", "pdf", e);
        if (u != null) try { r.delete(u, null, null); } catch (Exception x) { }
        return false;
      }
    }
    /** Abre o envía el último PDF guardado. */
    @JavascriptInterface public void archivo(boolean send) {
      android.net.Uri u = pdf;
      if (u == null) return;
      Intent i = send ? new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u) : new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf");
      i.setClipData(ClipData.newRawUri("PDF", u));
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      runOnUiThread(() -> {
        try { startActivity(Intent.createChooser(i, send ? "Enviar" : "Abrir")); } catch (ActivityNotFoundException e) { }
      });
    }
    /** Comparte una tarjeta como imagen; con wa intenta WhatsApp primero. */
    @JavascriptInterface public boolean imagen(String b64, boolean wa) {
      android.net.Uri u;
      try { u = Img.guarda(getApplicationContext(), android.util.Base64.decode(b64, android.util.Base64.DEFAULT)); }
      catch (Exception e) { android.util.Log.e("Nido", "imagen", e); return false; }
      Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      i.setClipData(ClipData.newRawUri("Verdy", u));
      runOnUiThread(() -> {
        if (wa) for (String p : new String[]{"com.whatsapp", "com.whatsapp.w4b"})
          try { startActivity(new Intent(i).setPackage(p)); return; } catch (ActivityNotFoundException e) { }
        try { startActivity(Intent.createChooser(i, "Compartir")); } catch (ActivityNotFoundException e) { }
      });
      return true;
    }
    @JavascriptInterface public void share(String text) {
      startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Enviar"));
    }
  }

  @Override public void onBackPressed() {
    w.evaluateJavascript("window.nidoBack&&nidoBack()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
  }
}
