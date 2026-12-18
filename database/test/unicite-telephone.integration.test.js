// Unicité du téléphone des contribuables, garantie par la base (index « Contribuable_telephone_cle_key ») :
// le même numéro écrit autrement est refusé (code PostgreSQL 23505, violation d'unicité), même sans passer par le contrôle du service. SQL brut : c'est
// PostgreSQL qui refuse, pas l'application.
const { randomUUID } = require('crypto');
const { PrismaClient } = require('@prisma/client');
const { describeIntegration } = require('./helpers/session');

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
});
