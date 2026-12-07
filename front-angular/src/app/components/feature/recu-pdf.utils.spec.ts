import { describe, expect, it } from 'vitest';
import { buildReceiptQrData, formatDateInFrench, normalizeRecuData, numberToWords, receiptVerificationUrl } from './recu-pdf.utils';

describe('numberToWords (montant en lettres du reçu)', () => {
  it.each([
    [0, 'zéro'],
    [7, 'sept'],
    [15, 'quinze'],
    [42, 'quarante-deux'],
    [71, 'soixante-onze'],
    [99, 'quatre-vingt-dix-neuf'],
    [100, 'cent'],
    [250, 'deux cent cinquante'],
    [1500, 'mille cinq cent'],
    [25000, 'vingt-cinq mille'],
    [2000000, 'deux millions'],
  ])('%i → %s', (montant, lettres) => {
    expect(numberToWords(montant)).toBe(lettres);
  });
});

describe('formatDateInFrench', () => {
  it('lit le format JJ/MM/AAAA et le format ISO', () => {
    expect(formatDateInFrench('07/12/2026')).toBe('7 décembre 2026');
    expect(formatDateInFrench('2026-08-15T12:00:00')).toBe('15 août 2026');
  });

  it('rend telle quelle une date illisible, et vide une date absente', () => {
    expect(formatDateInFrench('bientôt')).toBe('bientôt');
    expect(formatDateInFrench('')).toBe('');
  });
});

describe('normalizeRecuData', () => {
  it('reprend les champs d\'une transaction', () => {
    const recu = normalizeRecuData({
      transaction: { numero: 'T-1', date: '07/12/2026', heure: '10:00', contribuable: 'Awa Diatta', type: 'Taxe', montant: 1500, agent: 'Agent', quantite: 3 },
    });
    expect(recu.ticketNumber).toBe('T-1');
    expect(recu.amount).toBe(1500);
    expect(recu.quantite).toBe('3');
    expect(recu.telephone).toBe('');
  });

  it('accepte les anciens noms de champs (numeroRecu, montant, contribuable)', () => {
    const recu = normalizeRecuData({ numeroRecu: 'R-9', montant: 500, contribuable: 'Moussa Sané' });
    expect(recu.ticketNumber).toBe('R-9');
    expect(recu.amount).toBe(500);
    expect(recu.contributor).toBe('Moussa Sané');
  });
});

describe('vérification publique du reçu', () => {
  it('le QR code mène à la page de vérification du numéro', () => {
    expect(receiptVerificationUrl('T 1/2', 'https://mairie.example')).toBe('https://mairie.example/verification?recu=T%201%2F2');
    expect(buildReceiptQrData(normalizeRecuData({ ticketNumber: 'T-1' }))).toContain('/verification?recu=T-1');
  });
});
