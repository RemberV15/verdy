package app.nido;
/** Cálculo de avisos: at = primer aviso (ms), nag = repetir cada N minutos (0 = una vez). */
final class Occ {
  static long last(long at, long nag, long now) {
    if (at > now) return 0;
    return nag <= 0 ? at : at + (now - at) / (nag * 60000L) * (nag * 60000L);
  }
  static long next(long at, long nag, long now) {
    if (at > now) return at;
    return nag <= 0 ? Long.MAX_VALUE : last(at, nag, now) + nag * 60000L;
  }
}
