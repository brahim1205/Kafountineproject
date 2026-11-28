#!/usr/bin/env node
/**
 * Test de charge basique, en lecture seule : N agents simultanés consultent le tableau de bord
 * et la liste des tickets pendant D secondes. À lancer contre un environnement local ou de test,
 * jamais contre la production (le script la refuse).
 *
 *   BASE_URL=http://localhost:8080 EMAIL=agent@kafountine.gouv.sn PASSWORD=... \
 *     node scripts/test-charge.js [agents=30] [durée en s=60]
 *
 * Une seule connexion est ouverte puis partagée : la limite d'essais de connexion n'est pas sollicitée.
 * La limite générale (API_RATE_LIMIT_MAX, 300 requêtes par minute) s'applique, elle, à cette session
 * unique : la relever sur l'environnement de test (ex. API_RATE_LIMIT_MAX=100000), sinon les 429
 * mesurent la limite et non la capacité du serveur.
 * Résultat : nombre de requêtes, erreurs, latences p50 / p95 / max par route.
 */
const BASE_URL = (process.env.BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
const ORIGIN = process.env.ORIGIN || BASE_URL;
const agents = Number(process.argv[2] || 30);
const duree = Number(process.argv[3] || 60);
const ROUTES = ['/api/v1/dashboard/statistiques', '/api/v1/transactions?page=1&limit=20', '/api/v1/auth/me'];

function refuserProduction() {
  const hote = new URL(BASE_URL).hostname;
  if (hote.endsWith('orbyteconsulting.tech') || hote === '72.62.234.215') {
    console.error('Test de charge refusé contre la production. Utiliser un environnement local ou de test.');
    process.exit(2);
  }
}

async function connecter() {
  const { EMAIL, PASSWORD } = process.env;
  if (!EMAIL || !PASSWORD) {
    console.error('EMAIL et PASSWORD sont requis (compte de test).');
    process.exit(2);
  }
  const reponse = await fetch(`${BASE_URL}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Origin: ORIGIN },
    body: JSON.stringify({ email: EMAIL, password: PASSWORD }),
  });
  if (!reponse.ok) {
    console.error(`Connexion refusée : HTTP ${reponse.status}`);
    process.exit(1);
  }
  return reponse.headers.getSetCookie().map((c) => c.split(';')[0]).join('; ');
}

function centile(valeurs, p) {
  if (valeurs.length === 0) return 0;
  const tri = [...valeurs].sort((a, b) => a - b);
  return tri[Math.min(tri.length - 1, Math.floor((p / 100) * tri.length))];
}

async function agent(cookie, fin, mesures) {
  let i = 0;
  while (Date.now() < fin) {
    const route = ROUTES[i++ % ROUTES.length];
    const debut = performance.now();
    let ok = false;
    try {
      const reponse = await fetch(`${BASE_URL}${route}`, { headers: { Cookie: cookie, Origin: ORIGIN } });
      await reponse.arrayBuffer();
      ok = reponse.ok;
    } catch (erreur) {
      mesures.exceptions.push(String(erreur));
    }
    const m = mesures.parRoute[route];
    m.durees.push(performance.now() - debut);
    if (!ok) m.erreurs++;
  }
}

async function main() {
  refuserProduction();
  if (!Number.isInteger(agents) || agents < 1 || !Number.isFinite(duree) || duree <= 0) {
    console.error('usage : node scripts/test-charge.js [agents] [durée en secondes]');
    process.exit(2);
  }
  const cookie = await connecter();
  const mesures = { exceptions: [], parRoute: Object.fromEntries(ROUTES.map((r) => [r, { durees: [], erreurs: 0 }])) };
  console.log(`${agents} agents pendant ${duree} s contre ${BASE_URL}…`);
  const fin = Date.now() + duree * 1000;
  await Promise.all(Array.from({ length: agents }, () => agent(cookie, fin, mesures)));
  let total = 0;
  let erreurs = 0;
  for (const [route, m] of Object.entries(mesures.parRoute)) {
    total += m.durees.length;
    erreurs += m.erreurs;
    console.log(
      `${route}\n  ${m.durees.length} requêtes, ${m.erreurs} erreurs, p50 ${centile(m.durees, 50).toFixed(0)} ms, ` +
        `p95 ${centile(m.durees, 95).toFixed(0)} ms, max ${centile(m.durees, 100).toFixed(0)} ms`,
    );
  }
  console.log(`Total : ${total} requêtes (${(total / duree).toFixed(1)}/s), ${erreurs} erreurs.`);
  if (mesures.exceptions.length > 0) console.log(`Exemple d'échec réseau : ${mesures.exceptions[0]}`);
  process.exit(erreurs > 0 ? 1 : 0);
}

main().catch((erreur) => {
  console.error(erreur);
  process.exit(1);
});
