import { describe, expect, it } from 'vitest';
import { enListe } from './liste';

describe('enListe', () => {
  it('accepte un tableau ou un objet qui le porte dans data', () => {
    expect(enListe([1, 2])).toEqual([1, 2]);
    expect(enListe({ data: [3] })).toEqual([3]);
  });

  it('renvoie un tableau vide sinon', () => {
    expect(enListe(null)).toEqual([]);
    expect(enListe(undefined)).toEqual([]);
    expect(enListe({})).toEqual([]);
  });
});
