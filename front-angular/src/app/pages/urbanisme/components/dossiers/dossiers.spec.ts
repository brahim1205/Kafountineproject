import { describe, expect, it } from 'vitest';
import { montantPermis } from './dossiers';

describe('montantPermis', () => {
  const tarif = (montant: number, unite: string, calcul?: string) => ({ id: 't', nom: 'T', tarif: montant, unite, calcul });

  it('garde un permis de construire au forfait, quelle que soit la surface', () => {
    expect(montantPermis(tarif(25000, 'permis'), 180)).toBe(25000);
  });

  it('multiplie par la surface les tarifs au m², quelle que soit leur écriture', () => {
    expect(montantPermis(tarif(1000, 'm2', 'surface'), 250)).toBe(250000);
    for (const unite of ['m²', 'm2', 'm2/an', 'par m²', 'par m²/an']) expect(montantPermis(tarif(20, unite), 300)).toBe(6000);
  });
});
