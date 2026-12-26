package app.nido;
import android.app.Activity;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Menú de categorías del widget de tareas: sale pegado al título que se tocó y se cierra al tocar fuera. */
public class Elige extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    setContentView(R.layout.elige);
    int id = getIntent().getIntExtra("id", 0);
    JSONObject d = Wid.data(this);
    List<String> ks = Wid.cats(d);
    String cur = Wid.sp(this).getString("k" + id, "");
    if (!ks.contains(cur)) cur = "";
    LinearLayout l = findViewById(R.id.filas);
    for (String k : ks) {
      View r = getLayoutInflater().inflate(R.layout.elige_f, l, false);
      TextView t = r.findViewById(R.id.t);
      t.setText(Wid.nom(d, k));
      ((TextView) r.findViewById(R.id.s)).setText(String.valueOf(Wid.tareas(this, d, k, java.time.LocalDate.now()).size()));
      if (k.equals(cur)) { r.setBackgroundResource(R.drawable.w_mensel); r.setSelected(true); t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0)); }
      r.setOnClickListener(v -> { Wid.sp(this).edit().putString("k" + id, k).commit(); Wid.refresh(getApplicationContext()); finish(); });
      l.addView(r);
    }
    ubica(ks.size());
  }
  void ubica(int n) {
    android.util.DisplayMetrics m = getResources().getDisplayMetrics();
    float f = m.density; int orilla = (int) (12 * f);
    int an = Math.min((int) (216 * f), m.widthPixels - 2 * orilla), al = Math.min((int) ((n * 44 + 12) * f), (int) (m.heightPixels * .6));
    Window w = getWindow();
    w.setLayout(an, al);
    WindowManager.LayoutParams p = w.getAttributes();
    Rect r = getIntent().getSourceBounds();
    if (r != null) { // debajo del título; si no cabe, encima
      p.gravity = Gravity.TOP | Gravity.LEFT;
      p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
      p.x = Math.max(orilla, Math.min(r.left, m.widthPixels - an - orilla));
      p.y = r.bottom + al + orilla > m.heightPixels ? Math.max(orilla, r.top - al) : r.bottom;
    }
    w.setAttributes(p);
    // Vidrio esmerilado cuando el teléfono lo permite; si no, un fondo casi sólido para que se lea.
    boolean vidrio = Build.VERSION.SDK_INT >= 31 && getWindowManager().isCrossWindowBlurEnabled();
    w.setBackgroundDrawableResource(vidrio ? R.drawable.w_menv : R.drawable.w_men);
    if (vidrio) w.setBackgroundBlurRadius((int) (28 * f));
  }
}
