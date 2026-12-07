import { describe, expect, it } from 'vitest';
import { libellePaiement, montantDu, toUiMotoPayment, type MotoConfig, type UiMoto } from './types';

const CONFIG: MotoConfig = { droitAdhesion: 10000, tarifMensuel: 2000, penaliteRetard: 500, amendePolice: 5000 };

describe('montantDu', () => {
  it('une moto à jour doit le tarif mensuel', () => {
    expect(montantDu({ enRetard: false } as UiMoto, CONFIG)).toBe(2000);
  });

  it('une moto en retard doit aussi sa pénalité, celle du serveur en priorité', () => {
    expect(montantDu({ enRetard: true } as UiMoto, CONFIG)).toBe(2500);
    expect(montantDu({ enRetard: true, montantPenalite: 1000 } as UiMoto, CONFIG)).toBe(3000);
  });
});

describe('libellePaiement', () => {
  it('décrit une cotisation avec le matricule et le mois', () => {
    expect(libellePaiement({ type: 'COTISATION', matricule: 'KF-12', mois: 'Décembre 2026' })).toBe(
      'Moto Jakarta : Cotisation mensuelle - KF-12 - Décembre 2026',
    );
  });

  it('une amende de police ne porte pas de mois', () => {
    expect(libellePaiement({ type: 'AMENDE_POLICE', matricule: 'KF-12', mois: 'Décembre 2026' })).toBe('Moto Jakarta : Amende police - KF-12');
  });
});

describe('toUiMotoPayment', () => {
  it('traduit le statut et complète les champs absents', () => {
    const ui = toUiMotoPayment({ statut: 'PAYE', datePaiement: null } as Parameters<typeof toUiMotoPayment>[0]);
    expect(ui.statut).toBe('Payé');
    expect(ui.proprietaire).toBe('N/A');
    expect(ui.matricule).toBe('-');
    expect(ui.agent).toBe('Agent Municipal');
  });
});
