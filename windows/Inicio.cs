using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using Microsoft.Win32;

namespace Verdy {
  /// Arranque, instalación por usuario (sin permisos de administrador) y desinstalación.
  static class Inicio {
    public const string Nombre = "Verdy", Correr = @"Software\Microsoft\Windows\CurrentVersion\Run", Quitar = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\Verdy";
    const string Aprob = @"Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run";
    static readonly string Local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
    public static readonly string Dir = Path.Combine(Local, "Programs", Nombre), Exe = Path.Combine(Dir, "Verdy.exe"), Datos = Path.Combine(Local, Nombre);
    public static int VC => Assembly.GetExecutingAssembly().GetName().Version.Minor;
    public static readonly JavaScriptSerializer Json = new JavaScriptSerializer { MaxJsonLength = int.MaxValue };
    static EventWaitHandle Ev(string n) => new EventWaitHandle(false, EventResetMode.AutoReset, @"Local\Verdy." + n);

    [STAThread] static int Main(string[] a) {
      AppDomain.CurrentDomain.AssemblyResolve += (s, e) => { var b = Rec(new AssemblyName(e.Name).Name + ".dll"); return b == null ? null : Assembly.Load(b); };
      ServicePointManager.SecurityProtocol |= SecurityProtocolType.Tls12;
      Application.EnableVisualStyles(); Application.SetCompatibleTextRenderingDefault(false);
      try {
        if (a.Contains("/quita")) return Desinstala(a.Contains("/callada"));
        if (!Igual(Application.ExecutablePath, Exe)) return Instala(a);
        return Abre(a);
      } catch (Exception x) { Nota(x); if (!a.Contains("/callada")) MessageBox.Show("Verdy no pudo abrir.\n\n" + x.Message, Nombre, MessageBoxButtons.OK, MessageBoxIcon.Warning); return 1; }
    }
    static bool Igual(string x, string y) => string.Equals(Path.GetFullPath(x), Path.GetFullPath(y), StringComparison.OrdinalIgnoreCase);
    public static byte[] Rec(string n) { using (var s = Assembly.GetExecutingAssembly().GetManifestResourceStream(n)) { if (s == null) return null; var m = new MemoryStream(); s.CopyTo(m); return m.ToArray(); } }
    public static void Nota(Exception x) { try { Directory.CreateDirectory(Datos); File.WriteAllText(Path.Combine(Datos, "error.txt"), DateTime.Now + "\r\n" + x); } catch { } }

    /* ---- abrir ---- */
    static int Abre(string[] a) {
      using (var abre = Ev("abre")) using (var cierra = Ev("cierra")) using (var uno = new Mutex(false, @"Local\Verdy.uno")) {
        bool mio; try { mio = uno.WaitOne(a.Contains("/nueva") ? 15000 : 0); } catch (AbandonedMutexException) { mio = true; }
        if (!mio) { if (!a.Contains("/oculto")) abre.Set(); return 0; }
        try {
          if (!Motor()) return 1;
          Archivos();
          cierra.Reset();
          using (var v = new Ventana(a.Contains("/oculto"))) {
            var h = v.Handle;
            var r1 = ThreadPool.RegisterWaitForSingleObject(abre, (o, t) => v.BeginInvoke((Action)v.Muestra), null, -1, false);
            var r2 = ThreadPool.RegisterWaitForSingleObject(cierra, (o, t) => v.BeginInvoke((Action)v.Sale), null, -1, true);
            Application.Run(v);
            r1.Unregister(null); r2.Unregister(null);
          }
        } finally { uno.ReleaseMutex(); }
      }
      return 0;
    }
    static bool Motor() {
      Cargador();
      try { if (!string.IsNullOrEmpty(Web.Version())) return true; } catch (Exception x) { Nota(x); }
      if (MessageBox.Show("A esta computadora le falta un componente gratis de Microsoft que Verdy necesita (WebView2).\n\n¿Quieres descargarlo? Instálalo y vuelve a abrir Verdy.", Nombre, MessageBoxButtons.YesNo, MessageBoxIcon.Information) == DialogResult.Yes) Process.Start("https://go.microsoft.com/fwlink/p/?LinkId=2124703");
      return false;
    }
    static void Cargador() {
      var n = !Environment.Is64BitProcess ? "x86" : Environment.GetEnvironmentVariable("PROCESSOR_ARCHITECTURE") == "ARM64" ? "arm64" : "x64";
      var d = Path.Combine(Dir, n); var f = Path.Combine(d, "WebView2Loader.dll"); var b = Rec(n + ".dll");
      if (!File.Exists(f) || new FileInfo(f).Length != b.Length) { Directory.CreateDirectory(d); File.WriteAllBytes(f, b); }
      Web.Carga(d);
    }
    public static string Pagina => Path.Combine(Dir, "web");
    static void Archivos() {
      var m = Path.Combine(Pagina, ".version"); var id = Module();
      if (File.Exists(m) && File.ReadAllText(m) == id) return;
      if (Directory.Exists(Pagina)) Directory.Delete(Pagina, true);
      Directory.CreateDirectory(Pagina);
      using (var z = new ZipArchive(new MemoryStream(Rec("web.zip")))) foreach (var e in z.Entries) e.ExtractToFile(Path.Combine(Pagina, e.Name), true);
      File.WriteAllText(m, id); Cambio = true;
    }
    public static bool Cambio;
    static string Module() => VC + " " + Assembly.GetExecutingAssembly().ManifestModule.ModuleVersionId;

    /* ---- instalar o actualizar: se copia a la carpeta del usuario y se abre ---- */
    static int Instala(string[] a) {
      if (File.Exists(Exe)) try { var v = FileVersionInfo.GetVersionInfo(Exe); if (v.FileMinorPart > VC) { Process.Start(Exe); return 0; } } catch { }
      using (var cierra = Ev("cierra")) using (var uno = new Mutex(false, @"Local\Verdy.uno")) {
        bool mio; try { mio = uno.WaitOne(0); } catch (AbandonedMutexException) { mio = true; }
        if (!mio) { cierra.Set(); try { mio = uno.WaitOne(20000); } catch (AbandonedMutexException) { mio = true; } }
        if (!mio) throw new Exception("Verdy sigue abierta. Ciérrala desde el ícono junto al reloj y vuelve a intentar.");
        try {
          Directory.CreateDirectory(Dir);
          var nueva = !File.Exists(Exe);
          for (var i = 0; ; i++) try { File.Copy(Application.ExecutablePath, Exe, true); break; } catch (IOException) when (i < 20) { Thread.Sleep(300); }
          Marca(Exe);
          Acceso(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "Verdy.lnk"));
          if (nueva) Acceso(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory), "Verdy.lnk"));
          using (var k = Registry.CurrentUser.CreateSubKey(Quitar)) {
            k.SetValue("DisplayName", Nombre); k.SetValue("DisplayVersion", "1." + VC); k.SetValue("Publisher", "Rember"); k.SetValue("DisplayIcon", Exe); k.SetValue("InstallLocation", Dir);
            k.SetValue("UninstallString", "\"" + Exe + "\" /quita"); k.SetValue("QuietUninstallString", "\"" + Exe + "\" /quita /callada");
            k.SetValue("EstimatedSize", (int)(new FileInfo(Exe).Length * 2 / 1024), RegistryValueKind.DWord); k.SetValue("NoModify", 1, RegistryValueKind.DWord); k.SetValue("NoRepair", 1, RegistryValueKind.DWord);
          }
        } finally { uno.ReleaseMutex(); }
      }
      if (!a.Contains("/noabre")) Process.Start(new ProcessStartInfo(Exe, "/nueva" + (a.Contains("/oculto") ? " /oculto" : "")) { UseShellExecute = false, WorkingDirectory = Dir });
      return 0;
    }
    [DllImport("kernel32", CharSet = CharSet.Unicode)] static extern bool DeleteFile(string f);
    static void Marca(string f) => DeleteFile(f + ":Zone.Identifier"); // ya la aceptó la persona al abrirla
    [ComImport, Guid("00021401-0000-0000-C000-000000000046")] class EnlaceDirecto { }
    [ComImport, InterfaceType(ComInterfaceType.InterfaceIsIUnknown), Guid("000214F9-0000-0000-C000-000000000046")] interface IShellLinkW {
      void GetPath(IntPtr f, int n, IntPtr d, uint g); void GetIDList(out IntPtr p); void SetIDList(IntPtr p); void GetDescription(IntPtr n, int c); void SetDescription([MarshalAs(UnmanagedType.LPWStr)] string n);
      void GetWorkingDirectory(IntPtr d, int c); void SetWorkingDirectory([MarshalAs(UnmanagedType.LPWStr)] string d); void GetArguments(IntPtr a, int c); void SetArguments([MarshalAs(UnmanagedType.LPWStr)] string a);
      void GetHotkey(out short k); void SetHotkey(short k); void GetShowCmd(out int s); void SetShowCmd(int s); void GetIconLocation(IntPtr p, int c, out int i); void SetIconLocation([MarshalAs(UnmanagedType.LPWStr)] string p, int i);
      void SetRelativePath(IntPtr p, uint r); void Resolve(IntPtr h, uint f); void SetPath([MarshalAs(UnmanagedType.LPWStr)] string f);
    }
    static void Acceso(string f) {
      var l = (IShellLinkW)new EnlaceDirecto(); l.SetPath(Exe); l.SetWorkingDirectory(Dir); l.SetDescription("Tareas, estudio, dinero y familia"); l.SetIconLocation(Exe, 0);
      ((System.Runtime.InteropServices.ComTypes.IPersistFile)l).Save(f, true);
    }

    /* ---- abrir con Windows ---- */
    public static bool Arranca {
      get {
        using (var k = Registry.CurrentUser.OpenSubKey(Correr)) if (k?.GetValue(Nombre) == null) return false;
        using (var k = Registry.CurrentUser.OpenSubKey(Aprob)) return !(k?.GetValue(Nombre) is byte[] b) || b.Length == 0 || (b[0] & 1) == 0; // apagada desde el Administrador de tareas
      }
      set {
        using (var k = Registry.CurrentUser.CreateSubKey(Correr)) if (value) k.SetValue(Nombre, "\"" + Exe + "\" /oculto"); else k.DeleteValue(Nombre, false);
        using (var k = Registry.CurrentUser.OpenSubKey(Aprob, true)) k?.DeleteValue(Nombre, false);
      }
    }

    /* ---- desinstalar ---- */
    static int Desinstala(bool callada) {
      if (!callada && MessageBox.Show("¿Quitar Verdy de esta computadora?", Nombre, MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes) return 0;
      var datos = !callada && MessageBox.Show("¿Borrar también lo que Verdy guarda en esta computadora?\n\nLo que está en tu cuenta no se borra y lo ves al volver a entrar. Lo que solo se guarda aquí, como Mi ciclo, sí se pierde.", Nombre, MessageBoxButtons.YesNo, MessageBoxIcon.Question, MessageBoxDefaultButton.Button2) == DialogResult.Yes;
      using (var cierra = Ev("cierra")) using (var uno = new Mutex(false, @"Local\Verdy.uno")) {
        bool mio; try { mio = uno.WaitOne(0); } catch (AbandonedMutexException) { mio = true; }
        if (!mio) { cierra.Set(); try { mio = uno.WaitOne(15000); } catch (AbandonedMutexException) { mio = true; } }
        Arranca = false;
        foreach (var d in new[] { Environment.SpecialFolder.Programs, Environment.SpecialFolder.DesktopDirectory }) File.Delete(Path.Combine(Environment.GetFolderPath(d), "Verdy.lnk"));
        Registry.CurrentUser.DeleteSubKeyTree(Quitar, false);
        if (mio) uno.ReleaseMutex();
      }
      // el programa no puede borrarse a sí mismo mientras corre: lo termina el sistema unos segundos después
      var c = "/c ping -n 4 127.0.0.1 >nul & rd /s /q \"" + Dir + "\"" + (datos ? " & rd /s /q \"" + Datos + "\"" : "");
      Process.Start(new ProcessStartInfo("cmd.exe", c) { CreateNoWindow = true, UseShellExecute = false, WorkingDirectory = Path.GetTempPath() });
      if (!callada) MessageBox.Show("Verdy se quitó de esta computadora.", Nombre);
      return 0;
    }
  }
  /// Aparte para que las piezas de WebView2 se carguen después de preparar el arranque.
  static class Web {
    public static string Version() => Microsoft.Web.WebView2.Core.CoreWebView2Environment.GetAvailableBrowserVersionString();
    public static void Carga(string d) => Microsoft.Web.WebView2.Core.CoreWebView2Environment.SetLoaderDllFolderPath(d);
  }
}
