import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/auth/auth.service';
import { YearService } from '../../../core/year/year.service';
import { TaxesApi } from '../../../services/taxes';
import { UrbanismeApi } from '../../../services/urbanisme';
import { ToastService } from '../../../shared/ui/toast/toast.service';
import { ValidationDossiers } from './validation-dossiers';

const annee = new Date().getFullYear();
const dossier = { id: 'd-1', numero: 'URB-0001', statut: 'EN_ATTENTE', type: 'PERMIS', montant: 5000, createdAt: `${annee}-01-15T09:00:00.000Z` };

async function monter(role: string, year = annee) {
  TestBed.configureTestingModule({
    providers: [
      // canWrite vrai pour tous : le droit d'écrire ne suffit pas pour trancher un dossier.
      { provide: AuthService, useValue: { role: signal(role), canWrite: signal(true) } },
      { provide: YearService, useValue: { selectedYear: signal(year) } },
      { provide: ToastService, useValue: { show: vi.fn() } },
      { provide: TaxesApi, useValue: new Proxy({}, { get: () => vi.fn(() => Promise.resolve([])) }) },
      {
        provide: UrbanismeApi,
        useValue: {
          getDossiersUrbanisme: vi.fn(() => Promise.resolve({ data: [dossier], meta: { total: 1 } })),
          getUrbanismeStats: vi.fn(() => Promise.resolve(null)),
        },
      },
    ],
  });
  const fixture = TestBed.createComponent(ValidationDossiers);
  const element: HTMLElement = fixture.nativeElement;
  fixture.detectChanges();
  await vi.waitFor(() => {
    fixture.detectChanges();
    expect(element.textContent).toContain('URB-0001');
  });
  const boutons = () => [...element.querySelectorAll('button')].map((b) => b.textContent?.trim());
  return { element, boutons };
}

describe('ValidationDossiers', () => {
  afterEach(() => {
    TestBed.resetTestingModule();
    vi.restoreAllMocks();
  });

  it.each(['regisseur', 'admin', 'super_admin'])('propose de valider et de rejeter au rôle %s', async (role) => {
    const { boutons } = await monter(role);
    expect(boutons()).toEqual(expect.arrayContaining(['Valider', 'Rejeter']));
  });

  it.each(['agent', 'service_finances'])('laisse le rôle %s en consultation', async (role) => {
    const { element, boutons } = await monter(role);
    expect(boutons()).not.toContain('Valider');
    expect(boutons()).not.toContain('Rejeter');
    expect(element.textContent).toContain("elle est faite par le régisseur ou l'administrateur");
  });

  it('ne propose rien sur une année passée, même au régisseur', async () => {
    const { boutons } = await monter('regisseur', annee - 1);
    expect(boutons()).not.toContain('Valider');
    expect(boutons()).not.toContain('Rejeter');
  });
});
