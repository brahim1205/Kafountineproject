// Compare, route par route, le JSON renvoyé par deux versions de l'API branchées sur la même base :
// une référence (REF, par exemple la branche main) et la version en cours (NEW). Sert à vérifier
// qu'une refonte ne change aucune réponse. Lecture seule : aucune donnée n'est modifiée.
//
//   REF=http://127.0.0.1:3401 NEW=http://127.0.0.1:3402 PASS='mot de passe des comptes de démo' node scripts/comparer-reponses-api.mjs
//
// Les deux serveurs doivent viser la même base (données de démonstration ou suite d'API), avec
// LOGIN_RATE_LIMIT_MAX et API_RATE_LIMIT_MAX relevés. Code de sortie 1 s'il y a une différence.
const REF = process.env.REF, NEW = process.env.NEW, ORIGIN = 'http://localhost:5173', PASS = process.env.PASS;
const ROLES = ['superadmin', 'regisseur', 'agent', 'etatcivil', 'finances', 'quaipeche', 'admin'];
async function login(base, who) {
  const r = await fetch(base + '/api/v1/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json', Origin: ORIGIN },
    body: JSON.stringify({ email: who + '@kafountine.gouv.sn', password: PASS }) });
  if (!r.ok) throw new Error('login ' + who + ' ' + r.status);
  return r.headers.getSetCookie().map(c => c.split(';')[0]).join('; ');
}
async function get(base, cookie, path) {
  const r = await fetch(base + path, { headers: { Cookie: cookie, Origin: ORIGIN } });
  const text = await r.text();
  return { status: r.status, text };
}
// Valeurs qui dépendent de l'instant de la requête.
const VOLATILE = /"(timestamp|requestId)":"[^"]*"/g;
const norm = t => t.replace(VOLATILE, '"$1":"…"');
const year = new Date().getUTCFullYear();
const today = new Date().toISOString().slice(0, 10);
let base = ['/api/v1/auth/me', '/api/v1/years', '/api/v1/years/current', `/api/v1/notifications?year=${year}&limit=50`,
  `/api/v1/audit?year=${year}&page=1&limit=50`, `/api/v1/budget/demandes?year=${year}`, `/api/v1/budget/lignes?year=${year}`, `/api/v1/budget/stats?year=${year}`,
  `/api/v1/caisse/activite?periode=mois&date=${today}`, `/api/v1/caisse/activite?periode=semaine`, '/api/v1/caisse/clotures', `/api/v1/caisse/journal?date=${today}`,
  `/api/v1/caisse/synthese?date=${today}`, '/api/v1/contribuables?page=1&limit=50', '/api/v1/contribuables?search=a&page=1&limit=20',
  `/api/v1/dashboard/statistiques?year=${year}`, `/api/v1/dashboard/top-contribuables?year=${year}`,
  `/api/v1/etat-civil?year=${year}`, `/api/v1/etat-civil?year=${year}&page=1&limit=20`, `/api/v1/etat-civil/statistiques?year=${year}`, '/api/v1/etat-civil/types-documents',
  `/api/v1/exports/report-data?year=${year}`, `/api/v1/formations?year=${year}`, `/api/v1/formations/statistiques?year=${year}`, '/api/v1/impayes',
  '/api/v1/incidents?page=1&limit=50', '/api/v1/incidents/stats', `/api/v1/jeunes?year=${year}`,
  `/api/v1/marche/paiements?year=${year}`, `/api/v1/marche/paiements?year=${year}&page=1&limit=20`, `/api/v1/marche/paiements?year=${year}&page=1&limit=20&statut=RETARD`,
  `/api/v1/marche/places?year=${year}`, `/api/v1/marche/statistiques?year=${year}`, `/api/v1/marche/statistiques/details?year=${year}`,
  `/api/v1/motos?year=${year}`, `/api/v1/motos?year=${year}&page=1&limit=20`, `/api/v1/motos?year=${year}&page=1&limit=20&etat=retard`, '/api/v1/motos/configuration',
  `/api/v1/motos/paiements?year=${year}`, `/api/v1/motos/paiements?year=${year}&page=1&limit=20`, `/api/v1/motos/statistiques?year=${year}`,
  `/api/v1/quai-peche/statistiques?year=${year}`, '/api/v1/settings/backups', '/api/v1/settings/penalites', '/api/v1/settings/tarifs',
  `/api/v1/transactions?year=${year}&page=1&limit=50`, `/api/v1/transactions?year=${year}&page=1&limit=20&search=a`, '/api/v1/transactions/categories',
  `/api/v1/transactions/categories-utilisees?year=${year}`, `/api/v1/transactions/statistiques?year=${year}`, `/api/v1/transactions/export?year=${year}`,
  `/api/v1/urbanisme?year=${year}`, `/api/v1/urbanisme/statistiques?year=${year}`, '/api/v1/users'];
for (const k of ['marche', 'etat-civil', 'stationnement-transport', 'transport', 'inexistante']) base.push(`/api/v1/transactions/categories/${k}/services`);
for (const c of ['pecheurs', 'embarcations', 'commissions', 'camions', 'expeditions']) base.push(`/api/v1/quai-peche/${c}?year=${year}`, `/api/v1/quai-peche/${c}?year=${year}&page=1&limit=20`);
let diffs = 0, compared = 0;
const ids = {};
for (const who of ROLES) {
  const [cr, cn] = [await login(REF, who), await login(NEW, who)];
  const paths = [...base];
  if (who === 'superadmin') {
    const motos = JSON.parse((await get(NEW, cn, `/api/v1/motos?year=${year}`)).text).data ?? [];
    for (const m of motos.slice(0, 3)) paths.push(`/api/v1/motos/${m.id}/historique`);
    const urb = JSON.parse((await get(NEW, cn, `/api/v1/urbanisme?year=${year}`)).text).data ?? [];
    for (const u of urb.slice(0, 2)) paths.push(`/api/v1/urbanisme/${u.id}`);
    const contrib = JSON.parse((await get(NEW, cn, '/api/v1/contribuables?page=1&limit=3')).text).data ?? [];
    for (const k of contrib) paths.push(`/api/v1/contribuables/${k.id}/situation?year=${year}`);
    const tx = JSON.parse((await get(NEW, cn, `/api/v1/transactions?year=${year}&page=1&limit=3`)).text).data ?? [];
    for (const t of tx) paths.push(`/api/v1/public/recus/${t.numero}`);
    for (const c of ['pecheurs', 'camions', 'expeditions']) {
      const l = JSON.parse((await get(NEW, cn, `/api/v1/quai-peche/${c}?year=${year}`)).text).data ?? [];
      for (const e of l.slice(0, 2)) paths.push(`/api/v1/quai-peche/${c}/${e.id}`);
    }
  }
  for (const path of paths) {
    const [a, b] = [await get(REF, cr, path), await get(NEW, cn, path)];
    compared++;
    if (a.status !== b.status || norm(a.text) !== norm(b.text)) {
      diffs++;
      const x = norm(a.text), y = norm(b.text);
      let i = 0; while (i < x.length && x[i] === y[i]) i++;
      console.log(`DIFF [${who}] ${path} (${a.status}/${b.status}) à ${i} :\n  ref: ${x.slice(Math.max(0, i - 80), i + 120)}\n  new: ${y.slice(Math.max(0, i - 80), i + 120)}`);
    }
  }
}
console.log(`${compared} réponses comparées, ${diffs} différence(s).`);
process.exit(diffs ? 1 : 0);
