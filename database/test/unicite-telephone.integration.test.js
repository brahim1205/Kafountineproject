// Unicité du téléphone des contribuables, garantie par la base (index « Contribuable_telephone_cle_key ») :
// le même numéro écrit autrement est refusé (code PostgreSQL 23505, violation d'unicité), même sans passer par le contrôle du service. SQL brut : c'est
// PostgreSQL qui refuse, pas l'application.
const { randomUUID } = require('crypto');
const { PrismaClient } = require('@prisma/client');
const { describeIntegration, login } = require('./helpers/session');

const prisma = new PrismaClient();

describeIntegration('Unicité du téléphone en base', () => {
  const ids = [];
  const inserer = (telephone) => {
    const id = randomUUID();
    ids.push(id);
    return prisma.$executeRaw`
      INSERT INTO "Contribuable" ("id", "nom", "prenom", "dateNaiss", "lieuNaiss", "adresse", "telephone", "updatedAt")
      VALUES (${id}, 'Test', 'Unicité', '1990-01-01', 'Kafountine', 'Escale', ${telephone}, now())`;
  };
  const refuse = (telephone) => expect(inserer(telephone)).rejects.toThrow(/23505/);

  afterAll(async () => {
    await prisma.$executeRaw`DELETE FROM "Contribuable" WHERE "id" = ANY(${ids}::text[])`;
    await prisma.$disconnect();
  });

  test('le même numéro écrit autrement est refusé par la base', async () => {
    await inserer('70 999 88 11');
    await refuse('+221 709998811');
    await refuse('00221-70-999-88-11');
    await refuse('709998811');
  });

  test('un autre numéro est accepté', async () => {
    await expect(inserer('70 999 88 12')).resolves.toBe(1);
  });

  test('cinq créations simultanées du même numéro : une fiche, quatre 409, aucun 500', async () => {
    // Les contrôles du service passent tous en même temps ; l'index tranche, et le service traduit son refus en 409
    // (avec JPA, l'INSERT est envoyé tout de suite par saveAndFlush, pas au COMMIT).
    const agent = await login('agent@kafountine.gouv.sn');
    const numero = `70${String(Date.now()).slice(-7)}`;
    const reponses = await Promise.all([0, 1, 2, 3, 4].map((i) => agent.post('/contribuables').send({
      nom: 'Course', prenom: `N${i}`, dateNaiss: '1990-01-01', lieuNaiss: 'Kafountine', adresse: 'Escale', telephone: i % 2 ? `+221 ${numero}` : numero,
    })));
    reponses.filter((r) => r.status === 201).forEach((r) => ids.push(r.body.data.id));
    expect(reponses.map((r) => r.status).sort()).toEqual([201, 409, 409, 409, 409]);
    reponses.filter((r) => r.status === 409).forEach((r) => expect(r.body.message).toBe('Ce numéro de téléphone est déjà utilisé par un autre contribuable'));
  });
});
