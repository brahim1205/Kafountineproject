import { afterEach, describe, expect, it, vi } from 'vitest';
import { aujourdhuiIso, dateFr, nombreFr } from './format';

describe('formats communs', () => {
  afterEach(() => vi.useRealTimers());

  it('sépare les milliers à la française', () => {
    expect(nombreFr(1500).replace(/\s/g, ' ')).toBe('1 500');
    expect(nombreFr(0)).toBe('0');
  });

  it('affiche une date courte jour/mois/année', () => {
    expect(dateFr('2026-12-07T10:00:00Z')).toBe('07/12/2026');
    expect(dateFr(new Date(2026, 0, 3))).toBe('03/01/2026');
  });

  it('donne le jour courant au format AAAA-MM-JJ', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-07T23:30:00Z'));
    expect(aujourdhuiIso()).toBe('2026-12-07');
  });
});
