package app.nido;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Lista de categorías que se abre desde el widget de tareas. */
public class Elige extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    setContentView(R.layout.elige);
    getWindow().setLayout(-1, -2);
    findViewById(R.id.equis).setOnClickListener(v -> finish());
    int id = getIntent().getIntExtra("id", 0);
    JSONObject d = Wid.data(this);
    List<String> ks = Wid.cats(d);
    String cur = Wid.sp(this).getString("k" + id, "");
    if (!ks.contains(cur)) cur = "";
    LinearLayout l = findViewById(R.id.filas);
    for (int i = 0; i < ks.size(); i++) {
      String k = ks.get(i);
      View r = getLayoutInflater().inflate(R.layout.elige_f, l, false);
      int n = Wid.tareas(this, d, k, java.time.LocalDate.now()).size();
      ((TextView) r.findViewById(R.id.t)).setText(Wid.nom(d, k));
      ((TextView) r.findViewById(R.id.s)).setText(String.valueOf(n));
      r.findViewById(R.id.ck).setVisibility(k.equals(cur) ? View.VISIBLE : View.INVISIBLE);
      r.setOnClickListener(v -> { Wid.sp(this).edit().putString("k" + id, k).commit(); Wid.refresh(getApplicationContext()); finish(); });
      l.addView(r);
    }
  }
}
