using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace Verdy {
  class Ajustes { public int x, y, w, h; public bool max, manual, dicho; public long mira; public string irA = ""; public List<string> piden = new List<string>(); }

  /// La ventana, el ícono junto al reloj y el paso entre la página y Windows.
  class Ventana : Form {
    const string CASA = "https://verdy.example/index.html";
    readonly WebView2 web = new WebView2 { Dock = DockStyle.Fill }; readonly NotifyIcon ico; readonly Avisos avisos; readonly System.Windows.Forms.Timer reloj = new System.Windows.Forms.Timer { Interval = 5000 };
    readonly Queue<string[]> cola = new Queue<string[]>(); DateTime libre = DateTime.MinValue; string tocado = "";
    internal readonly Actualiza act = new Actualiza(Inicio.Datos); internal Ajustes aj = new Ajustes(); readonly string fAj = Path.Combine(Inicio.Datos, "ajustes.json");
    bool oculta, sale, revisa; DateTime desde = DateTime.UtcNow; internal string irA = ""; internal Dictionary<string, object> nueva; internal string pdf;

    public Ventana(bool oculto) {
      oculta = oculto; Directory.CreateDirectory(Inicio.Datos);
      try { aj = Inicio.Json.Deserialize<Ajustes>(File.ReadAllText(fAj)) ?? aj; } catch { }
      Text = "Verdy"; Icon = new Icon(new MemoryStream(Inicio.Rec("verdy.ico"))); BackColor = Color.FromArgb(213, 240, 220); AutoScaleMode = AutoScaleMode.None;
      var k = Esc(); MinimumSize = new Size((int)(380 * k), (int)(520 * k)); Lugar(k);
      avisos = new Avisos(Path.Combine(Inicio.Datos, "avisos.json"));
      var m = new ContextMenuStrip(); m.Items.Add("Abrir Verdy", null, (s, e) => Muestra());
      var arr = new ToolStripMenuItem("Abrir con Windows", null, (s, e) => { Inicio.Arranca = !Inicio.Arranca; Permisos(); }); m.Items.Add(arr); m.Items.Add(new ToolStripSeparator()); m.Items.Add("Cerrar por completo", null, (s, e) => Sale());
      m.Opening += (s, e) => arr.Checked = Inicio.Arranca;
      ico = new NotifyIcon { Icon = new Icon(Icon, SystemInformation.SmallIconSize), Text = "Verdy", ContextMenuStrip = m, Visible = true };
      ico.MouseClick += (s, e) => { if (e.Button == MouseButtons.Left) Muestra(); };
      ico.BalloonTipClicked += (s, e) => { var r = tocado; libre = DateTime.UtcNow; Muestra(); if (r != "") Ir(r); };
      ico.BalloonTipClosed += (s, e) => libre = DateTime.UtcNow.AddMilliseconds(400);
      Controls.Add(web); reloj.Tick += (s, e) => Late(); reloj.Start();
      _ = Arma();
    }
    protected override void SetVisibleCore(bool v) { if (oculta && !IsHandleCreated) { CreateHandle(); v = false; } base.SetVisibleCore(v && !oculta); }

    /* ---- tamaño y lugar ---- */
    [DllImport("user32")] static extern IntPtr GetDC(IntPtr h); [DllImport("user32")] static extern int ReleaseDC(IntPtr h, IntPtr d); [DllImport("gdi32")] static extern int GetDeviceCaps(IntPtr d, int i);
    static double Esc() { var d = GetDC(IntPtr.Zero); try { return Math.Max(1, GetDeviceCaps(d, 88) / 96.0); } finally { ReleaseDC(IntPtr.Zero, d); } }
    void Lugar(double k) {
      var r = new Rectangle(aj.x, aj.y, aj.w, aj.h);
      if (r.Width >= MinimumSize.Width && r.Height >= MinimumSize.Height && Screen.AllScreens.Any(s => { var i = Rectangle.Intersect(s.WorkingArea, r); return i.Width > 200 && i.Height > 200; })) { StartPosition = FormStartPosition.Manual; Bounds = r; }
      else { var a = Screen.PrimaryScreen.WorkingArea; StartPosition = FormStartPosition.CenterScreen; Size = new Size(Math.Min(a.Width, (int)(1120 * k)), Math.Min(a.Height, (int)(800 * k))); }
      if (aj.max) WindowState = FormWindowState.Maximized;
    }
    internal void Guarda() {
      if (Visible && WindowState != FormWindowState.Minimized) { var r = WindowState == FormWindowState.Normal ? Bounds : RestoreBounds; aj.x = r.X; aj.y = r.Y; aj.w = r.Width; aj.h = r.Height; aj.max = WindowState == FormWindowState.Maximized; }
      try { File.WriteAllText(fAj, Inicio.Json.Serialize(aj)); } catch (IOException) { }
    }
    [DllImport("dwmapi")] static extern int DwmSetWindowAttribute(IntPtr h, int a, ref int v, int n);
    [DllImport("user32")] static extern bool SetForegroundWindow(IntPtr h);
    internal void Barra(string c, bool claro) {
      try { var z = ColorTranslator.FromHtml(c); int o = claro ? 0 : 1, b = z.R | z.G << 8 | z.B << 16, t = claro ? 0x1b2317 : 0xe8efe6; DwmSetWindowAttribute(Handle, 20, ref o, 4); DwmSetWindowAttribute(Handle, 35, ref b, 4); DwmSetWindowAttribute(Handle, 36, ref t, 4); BackColor = z; } catch { }
    }
    public void Muestra() { oculta = false; if (!Visible) Show(); if (WindowState == FormWindowState.Minimized) WindowState = aj.max ? FormWindowState.Maximized : FormWindowState.Normal; Activate(); SetForegroundWindow(Handle); web.Focus(); }
    public void Sale() { sale = true; Close(); }
    protected override void OnFormClosing(FormClosingEventArgs e) {
      Guarda();
      // al cerrar, sigue junto al reloj para avisar, solo si la persona activó «Abrir con Windows»
      if (!sale && e.CloseReason == CloseReason.UserClosing && Inicio.Arranca) { e.Cancel = true; oculta = true; Hide(); desde = DateTime.UtcNow; if (!aj.dicho) { aj.dicho = true; Guarda(); Globo("Verdy sigue junto al reloj", "Así te avisa a tiempo. Para cerrarla por completo, clic derecho en su ícono.", ""); } return; }
      base.OnFormClosing(e);
      if (!sale && e.CloseReason == CloseReason.UserClosing && Lista()) Pon("/oculto /noabre /callada");
    }
    protected override void Dispose(bool d) { if (d) { reloj.Dispose(); ico.Visible = false; ico.Dispose(); web.Dispose(); } base.Dispose(d); }

    /* ---- la página ---- */
    async Task Arma() {
      try {
        var env = await CoreWebView2Environment.CreateAsync(null, Path.Combine(Inicio.Datos, "web"), new CoreWebView2EnvironmentOptions { Language = "es" });
        _ = web.Handle; // aunque arranque escondida junto al reloj
        await web.EnsureCoreWebView2Async(env); var c = web.CoreWebView2; var s = c.Settings;
        s.AreDevToolsEnabled = false; s.IsStatusBarEnabled = false; s.IsSwipeNavigationEnabled = false; s.IsPasswordAutosaveEnabled = false; s.IsGeneralAutofillEnabled = false; s.AreBrowserAcceleratorKeysEnabled = false;
        if (Inicio.Cambio) await c.Profile.ClearBrowsingDataAsync(CoreWebView2BrowsingDataKinds.DiskCache);
        c.SetVirtualHostNameToFolderMapping("verdy.example", Inicio.Pagina, CoreWebView2HostResourceAccessKind.Deny);
        c.AddHostObjectToScript("verdy", new Puente(this));
        await c.AddScriptToExecuteOnDocumentCreatedAsync("(()=>{if(top!==self||location.host!='verdy.example')return;const h=chrome.webview.hostObjects.sync.verdy,o={win:1};for(const k of " + Inicio.Json.Serialize(Puente.Todo) + ")o[k]=(...a)=>h[k](...a);window.NidoApp=o})()");
        c.NavigationStarting += (x, e) => { if (!e.Uri.StartsWith("https://verdy.example/")) { e.Cancel = true; if (e.IsUserInitiated) Fuera(e.Uri); } };
        c.FrameNavigationStarting += (x, e) => { if (!e.Uri.StartsWith("https://verdy.example/") && !e.Uri.StartsWith("about:") && !e.Uri.StartsWith("blob:")) e.Cancel = true; };
        c.NewWindowRequested += (x, e) => { e.Handled = true; Fuera(e.Uri); };
        c.PermissionRequested += (x, e) => e.State = CoreWebView2PermissionState.Deny;
        c.ProcessFailed += (x, e) => { if (e.ProcessFailedKind == CoreWebView2ProcessFailedKind.RenderProcessExited || e.ProcessFailedKind == CoreWebView2ProcessFailedKind.RenderProcessUnresponsive) c.Reload(); else if (e.ProcessFailedKind == CoreWebView2ProcessFailedKind.BrowserProcessExited) { Process.Start(Inicio.Exe, "/nueva" + (oculta ? " /oculto" : "")); Sale(); } };
        c.Navigate(CASA);
      } catch (Exception x) { Inicio.Nota(x); MessageBox.Show(this, "Verdy no pudo abrir su pantalla. Reinicia la computadora y vuelve a intentar.\n\n" + x.Message, "Verdy"); Sale(); }
    }
    internal static void Fuera(string u) { if (Uri.TryCreate(u, UriKind.Absolute, out var z) && (z.Scheme == "https" || z.Scheme == "http" || z.Scheme == "mailto")) try { Process.Start(z.AbsoluteUri); } catch { } }
    internal void Js(string s) { if (IsHandleCreated && !IsDisposed) BeginInvoke((Action)(async () => { try { if (web.CoreWebView2 != null) await web.CoreWebView2.ExecuteScriptAsync(s); } catch { } })); }
    internal static string J(object o) => Inicio.Json.Serialize(o);
    internal void Permisos() => Js("window.verdyPerm&&verdyPerm()");
    void Ir(string r) { irA = r; Js("window.verdyIr&&(NidoApp.launch(),verdyIr(" + J(r) + "))"); }

    /* ---- avisos ---- */
    internal void Globo(string t, string b, string ir) => cola.Enqueue(new[] { t, b, ir });
    internal void Pone(string j) { avisos.Pone(j); }
    void Late() {
      try {
        var L = avisos.Toca();
        if (L.Count > 3) Globo($"Tienes {L.Count} recordatorios", string.Join("\n", L.Take(4).Select(x => x.title)), "hoy"); else foreach (var x in L) Globo(x.title, x.body, x.id == "personal" ? "" : x.id.StartsWith("bd") ? "calendario" : "ver:" + x.id);
        if (cola.Count > 0 && DateTime.UtcNow >= libre) { var g = cola.Dequeue(); tocado = g[2]; libre = DateTime.UtcNow.AddSeconds(9); ico.ShowBalloonTip(8000, Corta(g[0], 60), Corta(g[1] == "" ? "Verdy" : g[1], 240), ToolTipIcon.None); }
        var cada = aj.manual ? 48 : 6; if (!revisa && (Avisos.Ahora - aj.mira) / 36e5 >= cada) Revisa();
        if (oculta && !aj.manual && (DateTime.UtcNow - desde).TotalMinutes > 5 && cola.Count == 0 && Lista()) { Pon("/oculto /callada"); }
      } catch (Exception x) { Inicio.Nota(x); }
    }
    static string Corta(string s, int n) => s.Length <= n ? s : s.Substring(0, n - 1) + "…";

    /* ---- actualizaciones ---- */
    internal static int Vc(Dictionary<string, object> v) => v == null ? 0 : Convert.ToInt32(v["vc"]);
    bool Lista() => !aj.manual && Vc(nueva) > Inicio.VC && act.Lista(nueva["sha"] as string);
    /// En automática la baja sola; a mano solo avisa.
    void Revisa() {
      revisa = true; aj.mira = Avisos.Ahora; Guarda(); var man = aj.manual;
      Task.Run(() => { var v = act.Mira(); if (v != null) { nueva = v; if (Vc(v) > Inicio.VC) { if (!man) act.Baja(v["f"] as string, v["sha"] as string, null); else BeginInvoke((Action)(() => Globo("Ya está Verdy " + v["v"], v.TryGetValue("txt", out var t) ? t?.ToString() ?? "" : "", "version"))); } else act.Limpia(); } }).ContinueWith(t => { revisa = false; if (t.Exception != null) Inicio.Nota(t.Exception); });
    }
    internal bool Pon(string args) {
      var s = nueva?["sha"] as string; if (!act.Lista(s)) return false;
      sale = true; Process.Start(new ProcessStartInfo(act.Archivo(s), args) { UseShellExecute = false }); return true;
    }
  }

  /// Lo que la página puede pedirle a Windows.
  [ComVisible(true), ClassInterface(ClassInterfaceType.AutoDual)]
  public class Puente {
    internal static readonly string[] Todo = { "version", "launch", "schedule", "perms", "pedir", "probar", "bars", "guardar", "archivo", "imagen", "dictado", "solicitudes", "actBusca", "actBaja", "actLista", "actPara", "actSola", "actModo", "actPuede", "actInstala" };
    readonly Ventana v; internal Puente(object o) { v = (Ventana)o; }
    public int version() => Inicio.VC;
    public string launch() { var r = v.irA; v.irA = ""; return r; }
    public void schedule(string j) => v.Pone(j);
    public string perms() => Ventana.J(new { avisos = true, alarma = true, bateria = true, mic = true, win = true, arranca = Inicio.Arranca });
    public void pedir(string k) { if (k == "arranca") { Inicio.Arranca = !Inicio.Arranca; v.Permisos(); } }
    public void probar() => v.Globo("Aviso de prueba", "Así te llegarán los recordatorios.", "");
    public void bars(string t, string b, bool claro) => v.Barra(t, claro);
    public void solicitudes(string j) {
      var L = Inicio.Json.Deserialize<List<Dictionary<string, object>>>(j); var ids = L.Select(x => x["id"]?.ToString()).ToList();
      foreach (var x in L.Where(x => !v.aj.piden.Contains(x["id"]?.ToString()))) v.Globo("Alguien quiere entrar a Verdy", (x["n"]?.ToString() ?? "") == "" ? "Toca para ver" : x["n"].ToString(), "personas");
      if (!ids.SequenceEqual(v.aj.piden)) { v.aj.piden = ids; v.Guarda(); }
    }
    [DllImport("shell32")] static extern int SHGetKnownFolderPath([MarshalAs(UnmanagedType.LPStruct)] Guid g, uint f, IntPtr t, out IntPtr p);
    static string Descargas() { if (SHGetKnownFolderPath(new Guid("374DE290-123F-4565-9164-39C4925E467B"), 0, IntPtr.Zero, out var p) == 0) try { return Marshal.PtrToStringUni(p); } finally { Marshal.FreeCoTaskMem(p); } return Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments); }
    public bool guardar(string nom, string b64) {
      try {
        nom = string.Join(" ", Path.GetFileName(nom).Split(Path.GetInvalidFileNameChars())); var e = Path.GetExtension(nom).ToLowerInvariant(); if (e != ".pdf" && e != ".png") return false;
        var d = Descargas(); Directory.CreateDirectory(d); var f = Path.Combine(d, nom); for (var i = 2; File.Exists(f); i++) f = Path.Combine(d, Path.GetFileNameWithoutExtension(nom) + " (" + i + ")" + e);
        File.WriteAllBytes(f, Convert.FromBase64String(b64)); v.pdf = f; return true;
      } catch (Exception x) { Inicio.Nota(x); return false; }
    }
    public void archivo(bool carpeta) { if (v.pdf == null || !File.Exists(v.pdf)) return; if (carpeta) Process.Start("explorer.exe", "/select,\"" + v.pdf + "\""); else Process.Start(v.pdf); }
    /// Copia la imagen; con wa abre además WhatsApp para pegarla.
    public bool imagen(string b64, bool wa) {
      try {
        var b = Convert.FromBase64String(b64); using (var i = Image.FromStream(new MemoryStream(b))) using (var p = new Bitmap(i.Width, i.Height)) { using (var g = Graphics.FromImage(p)) { g.Clear(Color.White); g.DrawImage(i, 0, 0, i.Width, i.Height); } var d = new DataObject(); d.SetData(DataFormats.Bitmap, true, p); d.SetData("PNG", false, new MemoryStream(b)); Clipboard.SetDataObject(d, true, 5, 100); }
        if (wa) try { Process.Start("whatsapp:"); } catch { Process.Start("https://web.whatsapp.com/"); }
        return true;
      } catch (Exception x) { Inicio.Nota(x); return false; }
    }
    [DllImport("user32")] static extern void keybd_event(byte k, byte s, uint f, UIntPtr e);
    /// El dictado de Windows (tecla Windows + H) escribe donde está el cursor.
    public void dictado() { Task.Delay(250).ContinueWith(_ => { keybd_event(0x5B, 0, 1, UIntPtr.Zero); keybd_event(0x48, 0, 0, UIntPtr.Zero); keybd_event(0x48, 0, 2, UIntPtr.Zero); keybd_event(0x5B, 0, 3, UIntPtr.Zero); }); }
    public void actBusca() => Task.Run(() => { var n = v.act.Mira(); if (n != null) v.nueva = n; v.Js("window.verdyAct&&verdyAct.actVer(" + Ventana.J(n) + ")"); });
    public void actBaja(string f, string sha) => Task.Run(() => { var r = v.act.Baja(f, sha, p => v.Js("window.verdyAct&&verdyAct.actVa(" + p + ")")); v.Js("window.verdyAct&&verdyAct.actFin(" + Ventana.J(r) + ")"); });
    public bool actLista(string sha) => v.act.Lista(sha);
    public void actPara() => v.act.Para = true;
    public bool actSola() => !v.aj.manual;
    public void actModo(bool auto) { v.aj.manual = !auto; v.aj.mira = auto ? 0 : Avisos.Ahora; v.Guarda(); }
    public bool actPuede(int vc) => !v.aj.manual && Ventana.Vc(v.nueva) == vc && v.act.Lista(v.nueva["sha"] as string);
    public bool actInstala() => v.Pon("/callada");
  }
}
