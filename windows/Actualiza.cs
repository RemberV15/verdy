using System;
using System.Collections.Generic;
using System.IO;
using System.Net;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;

namespace Verdy {
  /// Busca la versión nueva en la página de descargas, la baja y comprueba que sea la publicada.
  class Actualiza {
    public static string WEB = "https://remberv15.github.io/verdy/";
    readonly string dir; public volatile bool Para; bool baja;
    public Actualiza(string d) { dir = Path.Combine(d, "nueva"); }
    /// Datos de la versión de Windows con la misma forma que usa la página; null si no se pudo.
    public Dictionary<string, object> Mira() {
      try {
        var r = Pide("version.json?" + DateTime.UtcNow.Ticks); string s; using (var q = r.GetResponse()) using (var l = new StreamReader(q.GetResponseStream(), Encoding.UTF8)) s = l.ReadToEnd();
        var v = Inicio.Json.Deserialize<Dictionary<string, object>>(s);
        if (!v.TryGetValue("win", out var o) || !(o is Dictionary<string, object> w)) return null;
        foreach (var k in new[] { "f", "sha", "sz" }) v[k] = w[k];
        v.Remove("win"); return Bien(v["f"] as string, v["sha"] as string) ? v : null;
      } catch (Exception x) { Inicio.Nota(x); return null; }
    }
    static HttpWebRequest Pide(string p) { var r = (HttpWebRequest)WebRequest.Create(WEB + p); r.UserAgent = "Verdy"; r.Timeout = r.ReadWriteTimeout = 20000; return r; }
    static bool Bien(string f, string sha) => f != null && sha != null && Regex.IsMatch(f, @"^Verdy-[\d.]+\.exe$") && Regex.IsMatch(sha, "^[0-9a-f]{64}$");
    public string Archivo(string sha) => Path.Combine(dir, "Verdy-" + sha.Substring(0, 12) + ".exe");
    static string Sha(string f) { using (var h = SHA256.Create()) using (var s = File.OpenRead(f)) return BitConverter.ToString(h.ComputeHash(s)).Replace("-", "").ToLowerInvariant(); }
    public bool Lista(string sha) { try { return Regex.IsMatch(sha ?? "", "^[0-9a-f]{64}$") && File.Exists(Archivo(sha)) && Sha(Archivo(sha)) == sha; } catch { return false; } }
    /// Devuelve "" si quedó lista, o el motivo.
    public string Baja(string f, string sha, Action<int> va) {
      if (!Bien(f, sha)) return "ajeno"; if (Lista(sha)) return ""; lock (this) { if (baja) return "red"; baja = true; } Para = false;
      try {
        if (Directory.Exists(dir)) Directory.Delete(dir, true); Directory.CreateDirectory(dir); var t = Archivo(sha) + ".p";
        using (var q = Pide(f).GetResponse()) using (var s = q.GetResponseStream()) using (var o = File.Create(t)) {
          var b = new byte[65536]; long n = 0, tot = q.ContentLength; int k, u = -1;
          while ((k = s.Read(b, 0, b.Length)) > 0) { if (Para) return "cancelada"; o.Write(b, 0, k); n += k; if (n > 200L << 20) return "ajeno"; var p = tot > 0 ? (int)(n * 100 / tot) : 0; if (p != u) va?.Invoke(u = p); }
          if (tot > 0 && n != tot) return "incompleto";
        }
        if (Sha(t) != sha) return "ajeno";
        File.Move(t, Archivo(sha)); return "";
      } catch (Exception x) { Inicio.Nota(x); return "red"; } finally { baja = false; }
    }
    public void Limpia() { try { if (Directory.Exists(dir)) Directory.Delete(dir, true); } catch { } }
  }
}
