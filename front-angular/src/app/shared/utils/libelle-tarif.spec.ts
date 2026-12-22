import { describe, expect, it } from 'vitest';
import { libelleTarif } from './libelle-tarif';

describe('libellés du catalogue des tarifs', () => {
  it('remet les accents mot par mot sans toucher au reste', () => {
    expect(libelleTarif('Taxe ordures menageres - Hotel')).toBe('Taxe ordures ménagères - Hôtel');
    expect(libelleTarif('Deces - Copie litterale de deces')).toBe('Décès - Copie littérale de décès');
    expect(libelleTarif("Ateliers artisanaux - Atelier d'electricite")).toBe("Ateliers artisanaux - Atelier d'électricité");
    expect(libelleTarif('Spectacles - Manifestation sportive a entree payante')).toBe('Spectacles - Manifestation sportive à entrée payante');
  });

  it('corrige les catégories, les unités et les ordinaux', () => {
    expect(libelleTarif('Etat civil')).toBe('État civil');
    expect(libelleTarif('Marche')).toBe('Marché');
    expect(libelleTarif('unite/jour')).toBe('unité/jour');
    expect(libelleTarif('Taxe ordures menageres - Kafountine 1ere categorie')).toBe('Taxe ordures ménagères - Kafountine 1re catégorie');
  });

  it('garde les majuscules et laisse les mots déjà justes', () => {
    expect(libelleTarif('ETAT-CIVIL')).toBe('ÉTAT-CIVIL');
    expect(libelleTarif('Transport poisson - Moto chargeant poisson')).toBe('Transport poisson - Moto chargeant poisson');
    expect(libelleTarif('Camions frigorifiques charge - 1-10 tonnes')).toBe('Camions frigorifiques chargé - 1-10 tonnes');
  });

  it('accepte une valeur vide', () => {
    expect(libelleTarif('')).toBe('');
    expect(libelleTarif(null)).toBe('');
    expect(libelleTarif(undefined)).toBe('');
  });
});
