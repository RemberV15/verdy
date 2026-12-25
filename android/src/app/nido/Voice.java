package app.nido;
import android.app.Activity;
import android.content.*;
import android.net.*;
import android.os.*;
import android.speech.*;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.Locale;

/** Dictado. Sin internet usa el reconocimiento del propio teléfono; todo corre en el hilo de la pantalla. */
final class Voice implements RecognitionListener {
  final Activity a; final WebView w;
  SpeechRecognizer rec, model;
  boolean local, retried, active;
  String heard = "";
  int tries;
  static final String[] ES = {"", "es-US", "es-MX", "es-ES"};

  Voice(Activity a, WebView w) { this.a = a; this.w = w; }

  void send(String kind, String text) {
    w.evaluateJavascript("window.verdyVoz&&verdyVoz(" + org.json.JSONObject.quote(kind) + "," + org.json.JSONObject.quote(text) + ")", null);
  }

  boolean online() {
    ConnectivityManager c = a.getSystemService(ConnectivityManager.class);
    NetworkCapabilities n = c.getNetworkCapabilities(c.getActiveNetwork());
    return n != null && n.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
  }

  boolean onDevice() { return Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(a); }

  Intent intent(boolean offline) {
    Locale l = Locale.getDefault();
    return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tries > 0 ? ES[tries] : !saved().isEmpty() && offline ? saved() : "es".equals(l.getLanguage()) && !l.getCountry().isEmpty() ? l.toLanguageTag() : "es-SV")
      .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
      .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName());
  }

  String saved() { return a.getSharedPreferences("voz", 0).getString("lang", ""); }

  void start() { boolean on = online(); retried = false; tries = 0; open(!on && onDevice(), !on); }

  void open(boolean device, boolean offline) {
    close(); heard = ""; local = device;
    if (!device && !SpeechRecognizer.isRecognitionAvailable(a)) { send("error", "12"); return; }
    rec = device && Build.VERSION.SDK_INT >= 31 ? SpeechRecognizer.createOnDeviceSpeechRecognizer(a) : SpeechRecognizer.createSpeechRecognizer(a);
    rec.setRecognitionListener(this);
    active = true;
    rec.startListening(intent(offline));
  }

  void finish() { if (active && rec != null) rec.stopListening(); }
  void cancel() { if (active) { close(); send("error", "6"); } }
  void close() { active = false; if (rec != null) { rec.destroy(); rec = null; } }

  void download() {
    if (Build.VERSION.SDK_INT >= 33 && onDevice()) {
      if (model != null) model.destroy();
      model = SpeechRecognizer.createOnDeviceSpeechRecognizer(a);
      final SpeechRecognizer m = model;
      // El paquete sin internet no existe para todos los países: se elige un español disponible.
      m.checkRecognitionSupport(intent(true), a.getMainExecutor(), new RecognitionSupportCallback() {
        @Override public void onSupportResult(RecognitionSupport s) {
          java.util.List<String> all = new ArrayList<>(s.getInstalledOnDeviceLanguages());
          all.addAll(s.getPendingOnDeviceLanguages()); all.addAll(s.getSupportedOnDeviceLanguages());
          String pick = "";
          for (String x : all) if (x.startsWith("es") && (pick.isEmpty() || x.equals(Locale.getDefault().toLanguageTag()))) pick = x;
          if (!pick.isEmpty()) a.getSharedPreferences("voz", 0).edit().putString("lang", pick).apply();
          m.triggerModelDownload(intent(true));
        }
        @Override public void onError(int e) { m.triggerModelDownload(intent(true)); }
      });
    } else {
      try { a.startActivity(new Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS)); }
      catch (ActivityNotFoundException e) { a.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
    }
  }

  static String best(Bundle b) {
    ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
    return r == null || r.isEmpty() ? "" : r.get(0);
  }

  @Override public void onPartialResults(Bundle b) { String t = best(b); if (active && !t.isEmpty()) { heard = t; send("parcial", t); } }
  @Override public void onResults(Bundle b) {
    if (!active) return;
    String t = best(b); if (t.isEmpty()) t = heard;
    close();
    if (t.isEmpty()) send("error", "7"); else send("final", t);
  }
  @Override public void onError(int e) {
    if (!active) return;
    if (!heard.isEmpty()) { String t = heard; close(); send("final", t); return; }
    // Ese español no está en el teléfono: se prueba con otro.
    if ((e == 12 || e == 13) && tries < ES.length - 1) { tries++; boolean d = local; open(d, !online()); return; }
    // El reconocedor local no pudo: un intento más con el normal en modo sin internet.
    if (!retried && local && e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { retried = true; open(false, true); return; }
    close(); send("error", String.valueOf(e));
  }
  @Override public void onReadyForSpeech(Bundle b) { }
  @Override public void onBeginningOfSpeech() { }
  @Override public void onRmsChanged(float v) { }
  @Override public void onBufferReceived(byte[] b) { }
  @Override public void onEndOfSpeech() { }
  @Override public void onEvent(int t, Bundle b) { }
}
