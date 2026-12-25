// Conexión con Firebase: cuentas, datos privados y familia. Se compila a fb.js con esbuild.
import {initializeApp} from 'firebase/app';
import {initializeAuth, indexedDBLocalPersistence, browserLocalPersistence, browserSessionPersistence, setPersistence, connectAuthEmulator, onAuthStateChanged, signInWithEmailAndPassword, createUserWithEmailAndPassword, sendPasswordResetEmail, signOut, EmailAuthProvider, reauthenticateWithCredential, updatePassword, verifyBeforeUpdateEmail, deleteUser, sendEmailVerification, reload, getIdToken} from 'firebase/auth';
import {initializeFirestore, persistentLocalCache, persistentMultipleTabManager, connectFirestoreEmulator, collection, doc, onSnapshot, waitForPendingWrites, setDoc, updateDoc, deleteDoc, getDoc, getDocsFromServer, writeBatch, query, where} from 'firebase/firestore';
const rnd = () => { const a = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789', r = crypto.getRandomValues(new Uint32Array(8)); return [...r].map(n => a[n % a.length]).join(''); };
window.VFB = config => {
  const app = initializeApp(config);
  const auth = initializeAuth(app, {persistence: [indexedDBLocalPersistence, browserLocalPersistence, browserSessionPersistence]});
  auth.languageCode = 'es'; // los correos de Firebase llegan en español
  const db = initializeFirestore(app, {ignoreUndefinedProperties: true, localCache: persistentLocalCache({tabManager: persistentMultipleTabManager()})});
  if (config.emu) { connectAuthEmulator(auth, 'http://127.0.0.1:9099', {disableWarnings: true}); connectFirestoreEmulator(db, '127.0.0.1', 8080); }
  const uid = () => auth.currentUser.uid, prof = () => doc(db, 'users', uid(), 'meta', 'profile'), fam = f => doc(db, 'families', f), mem = (f, u) => doc(db, 'families', f, 'members', u);
  const keep = async r => { for (const x of r === false ? [browserSessionPersistence] : [indexedDBLocalPersistence, browserLocalPersistence]) try { return await setPersistence(auth, x); } catch (e) { } };
  const again = pw => reauthenticateWithCredential(auth.currentUser, EmailAuthProvider.credential(auth.currentUser.email, pw));
  const wipe = async c => { const d = (await getDocsFromServer(c)).docs; for (let i = 0; i < d.length; i += 400) { const b = writeBatch(db); d.slice(i, i + 400).forEach(x => b.delete(x.ref)); await b.commit(); } };
  const gone = async f => { await wipe(collection(db, 'families', f.id, 'items')); const ms = (await getDocsFromServer(collection(db, 'families', f.id, 'members'))).docs.filter(d => d.id != uid()); for (const m of ms) await deleteDoc(m.ref); await deleteDoc(fam(f.id)); await setDoc(prof(), {[f.kind]: ''}, {merge: true}); await deleteDoc(mem(f.id, uid())); };
  return {
    onUser: cb => onAuthStateChanged(auth, cb),
    // «Recordarme»: la sesión queda en el teléfono; sin marcar, termina al cerrar la app.
    login: async (e, p, r) => { await keep(r); return signInWithEmailAndPassword(auth, e, p); },
    signup: async (e, p, r) => { await keep(r); return createUserWithEmailAndPassword(auth, e, p); },
    reset: e => sendPasswordResetEmail(auth, e),
    // La usa el teléfono con la app cerrada: solicitudes (quien administra) y notas de la pareja (widget).
    sesion: () => ({key: config.apiKey, proj: config.projectId, tok: auth.currentUser.refreshToken}),
    // Termina cuando lo escrito ya llegó al servidor.
    espera: () => waitForPendingWrites(db),
    logout: () => signOut(auth),
    pass: async (old, nu) => { await again(old); await updatePassword(auth.currentUser, nu); },
    mail: async (nu, pw) => { await again(pw); await verifyBeforeUpdateEmail(auth.currentUser, nu); },
    // Borra primero los datos y al final la cuenta; si algo falla, se puede repetir.
    kill: async (pw, L) => { await again(pw); const u = uid(); for (const f of L) { if (f.solo) await gone(f); else await deleteDoc(mem(f.id, u)); } await wipe(collection(db, 'users', u, 'items')); await deleteDoc(prof()); await deleteDoc(doc(db, 'access', u)).catch(() => {}); await deleteUser(auth.currentUser); },
    // Cuenta nueva: correo verificado y visto bueno de quien administra.
    verified: () => auth.currentUser.emailVerified,
    verify: () => sendEmailVerification(auth.currentUser),
    check: async () => { await reload(auth.currentUser); if (auth.currentUser.emailVerified) await getIdToken(auth.currentUser, true); return auth.currentUser.emailVerified; },
    access: (n, e) => onSnapshot(query(collection(db, 'access'), where('uid', '==', uid())), {includeMetadataChanges: true}, s => { if (!s.metadata.hasPendingWrites) n(s.docs[0]?.data(), s.metadata.fromCache); }, e),
    // Solo a quien administra le permiten las reglas aprobarse; a los demás les queda la solicitud.
    ask: async name => { const d = {uid: uid(), email: auth.currentUser.email, name, at: Date.now()}, a = doc(db, 'access', uid()); try { await setDoc(a, {...d, ok: true, adm: true}); } catch (x) { if (x.code != 'permission-denied') throw x; await setDoc(a, {...d, ok: false}); } },
    people: (n, e) => onSnapshot(collection(db, 'access'), s => n(s.docs.map(d => d.data())), e),
    allow: (u, ok) => updateDoc(doc(db, 'access', u), {ok, no: !ok}),
    // Las escrituras no se esperan: sin internet quedan en cola y se suben al volver.
    col: (path, bad) => { const c = collection(db, path); return {
      onSnapshot: (n, e) => onSnapshot(c, {includeMetadataChanges: true}, n, e),
      doc: id => ({set: async v => { setDoc(doc(c, id), v).catch(bad); }, delete: async () => { deleteDoc(doc(c, id)).catch(bad); }})}; },
    // Se vigila la colección y no el documento: si aún no existe, Firestore podría guardar en la caché que está borrado.
    profile: (n, e) => onSnapshot(collection(db, 'users', uid(), 'meta'), {includeMetadataChanges: true}, s => n(s.docs.find(d => d.id == 'profile')?.data() || {}, s.metadata.fromCache), e),
    family: (f, n, e, end) => { let info, ms; const go = () => info && ms && n({...info, id: f, members: ms}); const a = onSnapshot(fam(f), s => { if (!s.exists()) { if (!s.metadata.fromCache) end(); return; } info = s.data(); go(); }, e), b = onSnapshot(collection(db, 'families', f, 'members'), s => { ms = s.docs.map(d => ({id: d.id, name: d.data().name, pic: d.data().pic || ''})); go(); }, e); return () => { a(); b(); }; },
    // kind: 'fam' (familia) o 'par' (pareja)
    create: async (kind, me, title) => { const f = rnd(), code = rnd(); await setDoc(fam(f), {owner: uid(), code, kind, name: title}); await setDoc(mem(f, uid()), {...me, code}); await setDoc(prof(), {[kind]: f}, {merge: true}); },
    join: async (kind, inv, me) => { const s = inv.toUpperCase().replace(/[^A-Z0-9]/g, ''); if (s.length != 16) throw {code: 'verdy/code'}; const f = s.slice(0, 8), code = s.slice(8); await setDoc(mem(f, uid()), {...me, code}); const g = await getDoc(fam(f)); if ((g.data().kind || 'fam') != kind) { await deleteDoc(mem(f, uid())); throw {code: 'verdy/kind'}; } if (kind == 'par') { const n = (await getDocsFromServer(collection(db, 'families', f, 'members'))).size; if (n > 2) { await deleteDoc(mem(f, uid())); throw {code: 'verdy/full'}; } } await setDoc(prof(), {[kind]: f}, {merge: true}); },
    me: async (f, me) => { const s = await getDoc(fam(f)); await setDoc(mem(f, uid()), {...me, code: s.data().code}); },
    look: (f, v) => updateDoc(fam(f), v),
    forget: kind => setDoc(prof(), {[kind]: ''}, {merge: true}),
    leave: async (kind, f) => { await setDoc(prof(), {[kind]: ''}, {merge: true}); await deleteDoc(mem(f, uid())); },
    purge: gone,
    kick: async (f, u) => { await updateDoc(fam(f), {code: rnd()}); await deleteDoc(mem(f, u)); }
  };
};
