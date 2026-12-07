import { describe, expect, it } from 'vitest';
import { getErrorMessage, validateFormElement } from './form-validation';

function formulaire(html: string): HTMLFormElement {
  const form = document.createElement('form');
  form.innerHTML = html;
  document.body.appendChild(form);
  return form;
}

describe('validateFormElement', () => {
  it('refuse un champ obligatoire vide avec un message lisible', () => {
    const form = formulaire('<div><label for="nom">Nom *</label><input id="nom" name="nom" data-required="true"></div>');
    expect(validateFormElement(form)).toBe(false);
    expect(form.querySelector('input')?.validationMessage).toBe('Veuillez renseigner nom.');
  });

  it('accepte un formulaire rempli', () => {
    const form = formulaire('<input name="nom" aria-label="Nom" data-required="true" value="Diatta">');
    expect(validateFormElement(form)).toBe(true);
  });

  it('ignore les champs désactivés', () => {
    const form = formulaire('<input name="nom" aria-label="Nom" data-required="true" disabled>');
    expect(validateFormElement(form)).toBe(true);
  });

  it('contrôle le format d\'une adresse e-mail', () => {
    const form = formulaire('<input type="email" name="email" aria-label="Email" value="pas-un-email">');
    expect(validateFormElement(form)).toBe(false);
  });
});

describe('getErrorMessage', () => {
  it('reprend le message d\'une erreur, sinon le message de repli', () => {
    expect(getErrorMessage(new Error('Caisse clôturée'), 'Erreur')).toBe('Caisse clôturée');
    expect(getErrorMessage('Refusé', 'Erreur')).toBe('Refusé');
    expect(getErrorMessage({ code: 500 }, 'Erreur')).toBe('Erreur');
    expect(getErrorMessage(new Error('  '), 'Erreur')).toBe('Erreur');
  });
});
