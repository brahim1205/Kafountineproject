// Rejoue les mêmes écritures sur deux versions de l'API branchées sur la même base (REF, NEW) et
// compare leurs réponses : contribuables (création, doublon de téléphone, modification, recherche, suppression),
// quai de pêche, taxe de passage, formations (pointage, clôture, attestation),
// reçu PDF, puis rapport annuel, journal et tableau de bord une fois toutes les écritures faites.
// Complète comparer-reponses-api.mjs (lecture seule).
//
//   REF=http://127.0.0.1:3401 NEW=http://127.0.0.1:3402 PASS='mot de passe des comptes de démo' node scripts/comparer-ecritures-api.mjs
//
// ÉCRIT DANS LA BASE : à lancer uniquement sur une base locale jetable (données de démonstration ou
// suite d'API), jamais en production. Les identifiants, numéros et dates générés sont normalisés avant
// comparaison. Code de sortie 1 s'il y a une différence.
const REF = process.env.REF, NEW = process.env.NEW, ORIGIN = 'http://localhost:5173', PASS = process.env.PASS;
async function login(base, who) {
  const r = await fetch(base + '/api/v1/auth/login', { method: 'POST', headers: { 'Content-Type': 'application/json', Origin: ORIGIN },
    body: JSON.stringify({ email: who + '@kafountine.gouv.sn', password: PASS }) });
  return r.headers.getSetCookie().map(c => c.split(';')[0]).join('; ');
}
function client(base, cookie) {
  return async (method, path, body) => {
    const r = await fetch(base + '/api/v1' + path, { method, headers: { Cookie: cookie, Origin: ORIGIN, 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body) });
    const text = await r.text();
    let json = null; try { json = JSON.parse(text); } catch {}
    return { status: r.status, text, json };
  };
}
const year = new Date().getUTCFullYear();
// Téléphone propre à chaque version (77… pour REF, 78… pour NEW) : sinon la seconde heurterait l'unicité du numéro.
const tel = (s, k) => (s[0] === 'r' ? '77' : '78') + s.slice(1) + k;
async function scenario(api, s, log) {
  const step = async (name, method, path, body) => { const r = await api(method, path, body); log.push([name, r]); return r.json?.data; };
  const contrib = (await api('GET', '/contribuables?page=1&limit=1')).json.data[0];
  // Contribuables
  const fiche = { nom: 'Sarr' + s, prenom: ' Moussa ', dateNaiss: '1985-03-15', lieuNaiss: 'Kafountine', adresse: 'Escale', telephone: tel(s, 1),
    email: 'Moussa.' + s + '@exemple.sn', profession: 'Pêcheur', montantImpot: 12500.5 };
  const k = await step('contribuable créé', 'POST', '/contribuables', fiche);
  await step('contribuable téléphone pris', 'POST', '/contribuables', { ...fiche, nom: 'Autre' + s, telephone: '+221 ' + tel(s, 1) });
  await step('téléphone vérifié', 'GET', `/contribuables/check-telephone?telephone=${tel(s, 1)}`);
  await step('contribuable modifié', 'PUT', `/contribuables/${k.id}`, { adresse: ' Abéné ', telephone: tel(s, 2), isActive: false, montantImpot: 0 });
  await step('même numéro écrit autrement', 'PUT', `/contribuables/${k.id}`, { telephone: '00221 ' + tel(s, 2) });
  await step('contribuable recherché', 'GET', `/contribuables?search=${encodeURIComponent('sarr' + s.toUpperCase())}&page=1&limit=5`);
  await step('contribuables inactifs', 'GET', `/contribuables?search=${'Sarr' + s}&statut=inactif&page=1&limit=5`);
  await step('page 2 vide', 'GET', `/contribuables?search=${'Sarr' + s}&page=2&limit=1`);
  await step('contribuable supprimé', 'DELETE', `/contribuables/${k.id}`);
  await step('contribuable supprimé introuvable', 'PUT', `/contribuables/${k.id}`, { adresse: 'x' });
  const p = await step('pêcheur créé', 'POST', '/quai-peche/pecheurs', { nom: 'Diatta' + s, prenom: ' Awa ', telephone: '', nin: '12' + s, year });
  await step('pêcheur modifié', 'PUT', `/quai-peche/pecheurs/${p.id}`, { adresse: ' Abéné ', statut: 'inactif' });
  await step('pêcheur modifié vide', 'PUT', `/quai-peche/pecheurs/${p.id}`, { telephone: '' });
  const b = await step('embarcation créée', 'POST', '/quai-peche/embarcations', { nom: 'Pirogue' + s, immatriculation: 'zg-' + s, type: 'Pirogue', taille: 12.5, pecheurId: p.id, year });
  await step('embarcation sans pêcheur', 'POST', '/quai-peche/embarcations', { nom: 'Libre' + s, immatriculation: 'lb-' + s, type: 'Pirogue', year });
  await step('embarcation modifiée', 'PUT', `/quai-peche/embarcations/${b.id}`, { moteur: 'Yamaha 40', taille: 0 });
  await step('embarcation détail', 'GET', `/quai-peche/embarcations/${b.id}`);
  const c = await step('commission créée', 'POST', '/quai-peche/commissions', { pecheurId: p.id, poids: 120.5, typePoisson: 'Thiof', temperatura: 4, year });
  await step('commission modifiée', 'PUT', `/quai-peche/commissions/${c.id}`, { poids: 99, observations: '  ', statut: 'validee' });
  await step('commission détail', 'GET', `/quai-peche/commissions/${c.id}`);
  const t = await step('camion créé', 'POST', '/quai-peche/camions', { immatriculation: 'cf-' + s, marque: 'Isuzu', capacite: 8000, year });
  await step('camion modifié', 'PUT', `/quai-peche/camions/${t.id}`, { chauffeur: 'Moussa', modele: '' });
  const e = await step('expédition créée', 'POST', '/quai-peche/expeditions', { camionId: t.id, poids: 3000, destination: 'Dakar', year });
  await step('expédition modifiée', 'PUT', `/quai-peche/expeditions/${e.id}`, { statut: 'en_cours', observations: 'RAS' });
  await step('taxe enregistrée', 'POST', `/quai-peche/expeditions/${e.id}/paiement`, { contribuableId: contrib.id, modePaiement: 'ESPECE' });
  await step('taxe en double', 'POST', `/quai-peche/expeditions/${e.id}/paiement`, { contribuableId: contrib.id });
  await step('expédition détail', 'GET', `/quai-peche/expeditions/${e.id}`);
  await step('pêcheur détail', 'GET', `/quai-peche/pecheurs/${p.id}`);
  await step('commission inconnue', 'PUT', '/quai-peche/commissions/00000000-0000-4000-8000-000000000000', { poids: 1 });
  await step('suppression embarcation', 'DELETE', `/quai-peche/embarcations/${b.id}`);
  // PDF
  await step('reçu PDF', 'POST', '/exports/receipt.pdf', { ticketNumber: 'TX-1', date: '01/12/2026', time: '10:00', contributor: 'Awa Diatta', type: 'Marché',
    amount: 2500, agent: 'Ousmane', nin: '', description: 'Place A1' });
  await step('reçu PDF invalide', 'POST', '/exports/receipt.pdf', { ticketNumber: '', amount: -1, nature: 'x'.repeat(200) });
  await step('rapport PDF invalide', 'POST', '/exports/report.pdf', { year: 1990, total: -1, modules: [{ amount: 'x' }], topContribuables: 3 });
  // Formations
  const f = await step('formation créée', 'POST', '/formations', { nom: 'Couture' + s, domaine: 'Artisanat', duree: '3 mois', responsable: 'Mme Sané',
    budget: 150000, dateDebut: `${year}-02-01`, dateFin: `${year}-04-30`, year });
  await step('formation modifiée', 'PUT', `/formations/${f.id}`, { statut: 'EN_COURS', budget: 175000, responsable: ' M. Diedhiou ' });
  const j = await step('jeune créé', 'POST', '/jeunes', { nom: 'Badji' + s, prenom: 'Fatou', cni: '99' + s, telephone: tel(s, 3), sexe: 'F', dateNaiss: '2004-05-06', year });
  await step('inscription', 'POST', `/jeunes/${j.id}/formations/${f.id}`);
  for (const present of [true, true, true, false]) await step('pointage', 'POST', `/jeunes/${j.id}/formations/${f.id}/presences`, { present });
  await step('attestation avant clôture', 'GET', `/jeunes/${j.id}/formations/${f.id}/attestation`);
  await step('clôture', 'POST', `/formations/${f.id}/cloture`);
  await step('clôture en double', 'POST', `/formations/${f.id}/cloture`);
  await step('attestation', 'GET', `/jeunes/${j.id}/formations/${f.id}/attestation`);
  await step('désinscription refusée', 'DELETE', `/jeunes/${j.id}/formations/${f.id}`);
  const jeunes = (await api('GET', `/jeunes?year=${year}`)).json.data.filter(x => x.id === j.id);
  log.push(['jeune listé', { status: 200, text: JSON.stringify(jeunes) }]);
  await step('formation supprimée', 'DELETE', `/formations/${f.id}`);
  await step('jeune supprimé', 'DELETE', `/jeunes/${j.id}`);
}
const norm = (t, s) => t.replace(new RegExp(tel(s, '(\\d)'), 'g'), 'TEL$1').replaceAll(s, 'S').replaceAll(s.toUpperCase(), 'S').replace(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g, 'ID')
  .replace(/\d{4}-\d{2}-\d{2}T[0-9:.]+Z/g, 'DATE').replace(/"(timestamp|requestId)":"[^"]*"/g, '"$1":"…"')
  .replace(/\b([A-Z]{1,4})-\d{4}-[A-Z0-9]+/g, '$1-N').replace(/(EXP|ATT)-[A-Z0-9-]+/g, '$1-N').replace(/-boat-\d+/g, '-boat-N');
const [lr, ln] = [[], []];
const sr = 'r' + Date.now().toString().slice(-6), sn = 'n' + Date.now().toString().slice(-6);
await scenario(client(REF, await login(REF, 'superadmin')), sr, lr);
await scenario(client(NEW, await login(NEW, 'superadmin')), sn, ln);
// Rapport annuel (journal de l'année) : demandé aux deux versions une fois toutes les écritures faites.
const rapport = { year, total: 1000000, tauxRecouvrement: 87.5, totalTransactions: 120, totalContribuables: 40,
  modules: [{ name: 'Marché', amount: 500000, evolution: 12.5 }, { name: 'Motos', amount: 250000 }], topContribuables: [{ name: 'Awa Diatta', amount: 90000 }] };
for (const [base, log] of [[REF, lr], [NEW, ln]]) {
  const api = client(base, await login(base, 'superadmin'));
  log.push(['rapport PDF', await api('POST', '/exports/report.pdf', rapport)]);
  log.push(['journal JSON', await api('GET', `/exports/report-data?year=${year}`)]);
  log.push(['tableau de bord', await api('GET', `/dashboard/statistiques?year=${year}`)]);
}
let diffs = 0;
for (let i = 0; i < lr.length; i++) {
  const [name, a] = lr[i], b = ln[i][1];
  const final = ['rapport PDF', 'journal JSON', 'tableau de bord'].includes(name);
  const [x, y] = final ? [a.text.replace(/"(timestamp|requestId)":"[^"]*"/g, ''), b.text.replace(/"(timestamp|requestId)":"[^"]*"/g, '')] : [norm(a.text, sr), norm(b.text, sn)];
  if (a.status !== b.status || x !== y) { diffs++; { let k = 0; while (k < x.length && x[k] === y[k]) k++; console.log('DIFF', name, a.status, b.status, 'à', k, '\n REF', JSON.stringify(x.slice(Math.max(0, k - 200), k + 300)), '\n NEW', JSON.stringify(y.slice(Math.max(0, k - 200), k + 300))); } }
}
console.log(ln.map(([n, r]) => n + ':' + r.status).join(' | '));
console.log(`${lr.length} écritures comparées, ${diffs} différence(s).`);
process.exit(diffs ? 1 : 0);
