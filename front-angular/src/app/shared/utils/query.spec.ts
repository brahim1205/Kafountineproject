import { describe, expect, it } from 'vitest';
import { pageQuery } from './query';

describe('pageQuery', () => {
  it('omet les valeurs absentes ou vides', () => {
    expect(pageQuery({ page: 2, limit: 20, search: '', statut: undefined, year: 2026 })).toBe('page=2&limit=20&year=2026');
  });

  it('encode les caractères spéciaux de la recherche', () => {
    expect(pageQuery({ search: 'Awa & Fils' })).toBe('search=Awa+%26+Fils');
  });

  it('garde le zéro, qui est une vraie valeur', () => {
    expect(pageQuery({ page: 0 })).toBe('page=0');
  });
});
