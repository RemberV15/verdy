using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;

namespace Verdy {
  /// Recordatorios: la página manda la lista completa de pendientes con fecha; aquí se guarda y se avisa a la hora.
  class Avisos {
    public class Uno { public string id, title, body; public long at, nag; }
    public class Caja { public List<Uno> list = new List<Uno>(); public Dictionary<string, long> seen = new Dictionary<string, long>(); }
    readonly string f; Caja c;
    public Avisos(string archivo) { f = archivo; try { c = Inicio.Json.Deserialize<Caja>(File.ReadAllText(f)); } catch { } c = c ?? new Caja(); }
    static long Ms(DateTime u) => (u.Ticks - 621355968000000000L) / 10000;
    public static long Ahora => Ms(DateTime.UtcNow);
    static long Ultimo(long at, long nag, long now) => at > now ? 0 : nag <= 0 ? at : at + (now - at) / (nag * 60000) * (nag * 60000);
    void Guarda() { var t = f + ".n"; File.WriteAllText(t, Inicio.Json.Serialize(c)); File.Copy(t, f, true); File.Delete(t); }
    public void Pone(string json) {
      var L = new List<Uno>();
      foreach (var o in Inicio.Json.Deserialize<List<Dictionary<string, object>>>(json)) {
        long N(string k) => o.TryGetValue(k, out var v) && v != null ? Convert.ToInt64(v) : 0; string T(string k) => o.TryGetValue(k, out var v) ? v?.ToString() ?? "" : "";
        L.Add(new Uno { id = T("id"), title = T("title"), body = T("body"), at = N("at"), nag = N("nag") });
      }
      var prev = c.list.GroupBy(x => x.id).ToDictionary(g => g.Key, g => g.First().at); var s = new Dictionary<string, long>(); var t = Ahora;
      foreach (var x in L) s[x.id] = prev.TryGetValue(x.id, out var a) && a == x.at && c.seen.TryGetValue(x.id, out var v) ? v : Ultimo(x.at, x.nag, t);
      c = new Caja { list = L, seen = s }; Guarda();
    }
    /// Los que ya toca mostrar.
    public List<Uno> Toca() {
      var t = Ahora; var R = new List<Uno>();
      foreach (var x in c.list) { var u = Ultimo(x.at, x.nag, t); c.seen.TryGetValue(x.id, out var v); if (u > v) { c.seen[x.id] = u; R.Add(x); } }
      if (R.Count > 0) Guarda();
      return R;
    }
  }
}
