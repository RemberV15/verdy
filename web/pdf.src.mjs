import * as worker from 'pdfjs-dist/legacy/build/pdf.worker.min.mjs';
import * as pdfjs from 'pdfjs-dist/legacy/build/pdf.min.mjs';
globalThis.pdfjsWorker = worker;
const abre = bytes => pdfjs.getDocument({data: bytes, isEvalSupported: false, disableFontFace: true, useSystemFonts: false}).promise;
// Devuelve el texto de cada página con su posición. Todo ocurre en el teléfono.
window.VPDF = async bytes => {
  const doc = await abre(bytes), out = [];
  for (let i = 1; i <= Math.min(doc.numPages, 40); i++) {
    const p = await doc.getPage(i), v = p.getViewport({scale: 1}), t = await p.getTextContent();
    out.push(t.items.filter(x => x.str && x.str.trim()).map(x => { const m = pdfjs.Util.transform(v.transform, x.transform); return {s: x.str, x: m[4], y: m[5], w: x.width, h: Math.hypot(m[2], m[3])}; }));
  }
  return out;
};
// Convierte en imagen las páginas de un PDF escaneado.
window.VPDFI = async bytes => {
  const doc = await abre(bytes), out = [];
  for (let i = 1; i <= Math.min(doc.numPages, 12); i++) {
    const p = await doc.getPage(i), u = p.getViewport({scale: 1}), v = p.getViewport({scale: 1700 / Math.max(u.width, 1)});
    const c = document.createElement('canvas'); c.width = Math.round(v.width); c.height = Math.min(4000, Math.round(v.height));
    await p.render({canvas: c, canvasContext: c.getContext('2d'), viewport: v}).promise; out.push(c);
  }
  return out;
};
