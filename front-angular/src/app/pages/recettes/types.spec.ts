import { describe, expect, it } from 'vitest';
import { toRecetteRow } from './types';
import type { TransactionItem } from '../../services/taxes';

describe('toRecetteRow', () => {
  it('reprend numéro, montant, contribuable et statut du ticket', () => {
    const ligne = toRecetteRow({
      id: 'tx-1',
      numero: 'TK-0001',
      service: 'Place de marché',
      categorie: 'Marché',
      montant: 1500,
      statut: 'ANNULE',
      date: '2026-11-28T09:30:00.000Z',
      contribuable: { id: 'c-1', prenom: 'Awa', nom: 'Diatta', nin: '1234' },
      agent: { prenom: 'Moussa', nom: 'Badji' },
    } as TransactionItem);
    expect(ligne).toMatchObject({
      ticketNumber: 'TK-0001',
      type: 'Place de marché',
      contributor: 'Awa Diatta',
      agent: 'Moussa Badji',
      amount: 1500,
      contribuableId: 'c-1',
      contribuableNin: '1234',
      statut: 'ANNULE',
    });
  });

  it("prend la catégorie sans service et des valeurs par défaut lisibles", () => {
    const ligne = toRecetteRow({ id: 'tx-2', numero: 'TK-2', categorie: 'Marché' } as TransactionItem);
    expect(ligne).toMatchObject({ type: 'Marché', contributor: '-', agent: 'Agent Municipal', amount: 0, statut: 'PAYE' });
  });
});
