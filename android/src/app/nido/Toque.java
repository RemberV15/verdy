package app.nido;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Recibe los toques de los widgets sin mostrar nada. Es una pantalla y no un aviso interno porque un toque siempre puede abrir una pantalla, aunque el teléfono tenga dormida la app. */
public class Toque extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    Intent i = getIntent();
    String a = i.getStringExtra("a"), ir = i.getStringExtra("ir");
    if (ir != null) startActivity(new Intent(this, Main.class).setAction(Wid.GO + ir).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    else if (a != null) Wid.hace(getApplicationContext(), a, i);
    finish();
    overridePendingTransition(0, 0);
  }
}
