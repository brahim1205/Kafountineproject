// Contrôles de saisie : téléphone, pièce d'identité, dates, champs obligatoires et contribuable d'un ticket.
const { describeIntegration, login } = require('./helpers/session');

describeIntegration('contrôles de saisie', () => {
  const suffixe = Date.now().toString().slice(-7);
  const numero = `78${suffixe}`;
  const espace = `78 ${suffixe.slice(0, 3)} ${suffixe.slice(3, 5)} ${suffixe.slice(5)}`;
  const year = new Date().getFullYear();
  const fiche = (champs) => ({
    nom: 'Sagna', prenom: 'Fatou', dateNaiss: '1990-01-01', lieuNaiss: 'Kafountine', adresse: 'Escale', telephone: numero, ...champs,
  });
  let agent; let superadmin; let id;

  beforeAll(async () => {
    agent = await login('agent@kafountine.gouv.sn');
    superadmin = await login('superadmin@kafountine.gouv.sn');
    const res = await agent.post('/contribuables').send(fiche({ telephone: espace }));
    expect(res.status).toBe(201);
    id = res.body.data.id;
  });

  it('reconnaît un numéro déjà pris, quelle que soit son écriture', async () => {
    for (const telephone of [numero, espace, `+221${numero}`, `00221 ${espace}`]) {
      const recherche = await agent.get(`/contribuables/check-telephone?telephone=${encodeURIComponent(telephone)}`);
      expect(recherche.body.data).toMatchObject({ exists: true, contribuable: { id } });
      expect((await agent.post('/contribuables').send(fiche({ telephone }))).status).toBe(409);
    }
    expect((await agent.put(`/contribuables/${id}`).send({ telephone: `+221${numero}` })).status).toBe(200);
  });

  it('refuse téléphone, pièce d’identité et date de naissance invalides', async () => {
    for (const champs of [{ telephone: 'abc' }, { telephone: '12345' }, { nin: 'AUCUNE' }, { dateNaiss: '2999-01-01' }, { dateNaiss: '2001-02-31' }]) {
      expect((await agent.post('/contribuables').send(fiche({ telephone: `76${suffixe}`, ...champs }))).status).toBe(400);
    }
  });

  it('détaille chaque champ refusé, au format attendu par le front', async () => {
    const vide = await agent.post('/contribuables').send({});
    expect(vide.status).toBe(400);
    expect(vide.body).toMatchObject({ success: false, message: 'Données invalides' });
    expect(vide.body.details.map((d) => d.field)).toEqual(['nom', 'prenom', 'dateNaiss', 'lieuNaiss', 'adresse', 'telephone']);
    expect(vide.body.details[0].message).toBe('Nom requis');
    const inconnue = await agent.post('/contribuables').send(fiche({ telephone: `76${suffixe}`, role: 'SUPER_ADMIN' }));
    expect(inconnue.status).toBe(400);
    expect(inconnue.body.details).toEqual([{ field: '', message: 'Clé non reconnue : "role"' }]);
    const type = await agent.put(`/contribuables/${id}`).send({ nom: 12 });
    expect(type.body.details).toEqual([{ field: 'nom', message: 'Entrée invalide : chaîne de caractères attendu, nombre reçu' }]);
  });

  it('ne laisse pas vider un champ obligatoire', async () => {
    for (const champ of ['nom', 'prenom', 'lieuNaiss', 'adresse', 'telephone']) {
      expect((await agent.put(`/contribuables/${id}`).send({ [champ]: '' })).status).toBe(400);
    }
    expect((await agent.put(`/contribuables/${id}`).send({ adresse: 'Quartier Nord' })).body.data).toMatchObject({ nom: 'Sagna', adresse: 'Quartier Nord' });
  });

  it('refuse une formation qui finit avant son début', async () => {
    const formation = { nom: 'Test', domaine: 'Pêche', duree: '1 mois', responsable: 'Mme Diop', budget: 0, year };
    const inverse = await agent.post('/formations').send({ ...formation, dateDebut: `${year}-03-30`, dateFin: `${year}-01-10` });
    expect(inverse.status).toBe(400);
  });

  it('répond clairement quand le contribuable d’un ticket n’existe pas', async () => {
    const res = await superadmin.post('/transactions').send({
      contribuableId: '11111111-1111-4111-8111-111111111111', categorie: 'marche', type: 'marche', service: 'Etals - Petit etalage', quantite: 1, montant: 100,
    });
    expect(res.status).toBe(404);
    expect(res.body.message).toBe('Contribuable introuvable.');
  });

  it('signale un jeune déjà inscrit avec le même numéro écrit autrement', async () => {
    const jeune = { nom: 'Badji', prenom: 'Omar', adresse: 'Kafountine', niveauEtude: 'BFEM', sexe: 'M', dateNaiss: '2004-03-01', year };
    expect((await agent.post('/jeunes').send({ ...jeune, cni: `J${suffixe}1`, telephone: espace })).status).toBe(201);
    expect((await agent.post('/jeunes').send({ ...jeune, cni: `J${suffixe}2`, telephone: `+221${numero}` })).status).toBe(409);
  });
});
