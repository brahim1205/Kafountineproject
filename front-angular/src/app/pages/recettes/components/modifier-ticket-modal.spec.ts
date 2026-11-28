import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/auth/auth.service';
import { ContribuablesApi } from '../../../services/contribuables';
import { TaxesApi } from '../../../services/taxes';
import { ToastService } from '../../../shared/ui/toast/toast.service';
import { RecetteRow } from '../types';
import { ModifierTicketModal } from './modifier-ticket-modal';

const ticket: RecetteRow = {
  id: 'tx-1',
  ticketNumber: 'TK-0001',
  type: 'Place de marché',
  contributor: 'Awa Diatta',
  agent: 'Agent Municipal',
  amount: 1500,
  date: '28/11/2026',
  time: '09:30',
  contribuableId: 'c-1',
  contribuableNin: '',
  statut: 'PAYE',
};

function monter(role: string) {
  const taxes = { updateTransaction: vi.fn(() => Promise.resolve()), deleteTransaction: vi.fn(() => Promise.resolve()) };
  const toast = { show: vi.fn() };
  TestBed.configureTestingModule({
    providers: [
      { provide: AuthService, useValue: { role: signal(role) } },
      { provide: TaxesApi, useValue: taxes },
      { provide: ToastService, useValue: toast },
      { provide: ContribuablesApi, useValue: { listContribuables: vi.fn(() => Promise.resolve([])) } },
    ],
  });
  const fixture = TestBed.createComponent(ModifierTicketModal);
  fixture.componentRef.setInput('row', ticket);
  fixture.detectChanges();
  const element: HTMLElement = fixture.nativeElement;
  const montant = element.querySelector<HTMLInputElement>('input[name="amount"]');
  const boutonAnnuler = [...element.querySelectorAll('button')].find((b) => b.textContent?.includes('Annuler la recette'));
  return { fixture, taxes, toast, montant, boutonAnnuler };
}

describe('ModifierTicketModal', () => {
  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it.each(['agent', 'regisseur', 'admin'])('verrouille le montant du reçu pour le rôle %s', (role) => {
    const { montant } = monter(role);
    expect(montant?.value).toBe('1500');
    expect(montant?.readOnly).toBe(true);
  });

  it('laisse le super administrateur corriger le montant', () => {
    expect(monter('super_admin').montant?.readOnly).toBe(false);
  });

  it("n'annule rien si la confirmation est refusée", () => {
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    const { taxes, boutonAnnuler } = monter('regisseur');
    boutonAnnuler?.click();
    expect(taxes.deleteTransaction).not.toHaveBeenCalled();
  });

  it('annule la recette après confirmation et prévient la page', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const { fixture, taxes, toast, boutonAnnuler } = monter('regisseur');
    const enregistre = vi.fn();
    fixture.componentInstance.saved.subscribe(enregistre);
    boutonAnnuler?.click();
    await fixture.whenStable();
    expect(taxes.deleteTransaction).toHaveBeenCalledWith('tx-1');
    expect(toast.show).toHaveBeenCalledWith('Transaction annulée.', 'success');
    expect(enregistre).toHaveBeenCalled();
  });

  it("affiche l'erreur du serveur quand l'annulation est refusée", async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const { fixture, taxes, toast, boutonAnnuler } = monter('regisseur');
    taxes.deleteTransaction.mockRejectedValueOnce(new Error('Caisse clôturée'));
    boutonAnnuler?.click();
    await fixture.whenStable();
    expect(toast.show).toHaveBeenCalledWith(expect.any(String), 'error');
  });
});
