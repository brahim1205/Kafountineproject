import { signal } from '@angular/core';
import type { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/auth/auth.service';
import { YearService } from '../../../core/year/year.service';
import { StatistiquesApi } from '../../../services/statistiques';
import { jourCourt } from '../../../shared/utils/format';
import { AdminDashboard } from './admin-dashboard';
import { SuperAdminDashboard } from './super-admin-dashboard';

const ticket = (numero: string, statut: string) => ({ id: numero, numero, montant: 500, statut, categorie: 'marche', service: 'Etals - Petit etalage', createdAt: '2026-12-01T09:00:00.000Z' });
const attente = (enAttente: number) => ({ enAttente });
const stats = {
  evolutionSemaine: [18, 19].map((j) => ({ jour: `${new Date().getFullYear()}-12-${j}`, montant: j * 1000, transactions: 1 })),
  transactionsRecentes: [ticket('TX-1', 'PAYE'), ticket('TX-2', 'ANNULE'), ticket('TX-3', 'EN_ATTENTE')],
  // validations.total compte tous les dossiers d'urbanisme de l'année : il ne doit pas s'afficher.
  stats: { etatCivil: attente(8), urbanisme: attente(4), budget: attente(3), quaiPeche: attente(6), motos: { enRetard: 0 }, marche: {}, validations: { total: 999 } },
};

async function monter(composant: Type<unknown>) {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      { provide: AuthService, useValue: { userName: signal('Awa Sarr'), role: signal('super_admin') } },
      { provide: YearService, useValue: { selectedYear: signal(new Date().getFullYear()) } },
      { provide: StatistiquesApi, useValue: { getGlobalStats: vi.fn(() => Promise.resolve(stats)) } },
    ],
  });
  const fixture = TestBed.createComponent(composant);
  const element: HTMLElement = fixture.nativeElement;
  fixture.detectChanges();
  await vi.waitFor(() => {
    fixture.detectChanges();
    expect(element.textContent).toContain('TX-1');
  });
  return element;
}

describe('tableaux de bord de l’administration', () => {
  afterEach(() => TestBed.resetTestingModule());

  it.each([
    ['administrateur', AdminDashboard as Type<unknown>, 21],
    ['super administrateur', SuperAdminDashboard as Type<unknown>, 13],
  ])('%s : statut réel des tickets et total de ce qui attend vraiment', async (_nom, composant, total) => {
    const element = await monter(composant);
    const ligne = (numero: string) => [...element.querySelectorAll('tr')].find((tr) => tr.textContent?.includes(numero))?.textContent;
    expect(ligne('TX-1')).toContain('Payé');
    expect(ligne('TX-2')).toContain('Annulé');
    expect(ligne('TX-3')).toContain('En attente');
    expect(element.textContent?.replace(/\s+/g, ' ')).toContain(`${total} dossiers et demandes en attente`);
    expect(element.textContent).not.toContain('999');
  });

  it('administrateur : la semaine met en avant le dernier jour, avec des montants lisibles', async () => {
    const element = await monter(AdminDashboard);
    expect(element.querySelector('.text-emerald-700.font-bold')?.textContent).toContain(jourCourt(`${new Date().getFullYear()}-12-19`));
    expect(element.textContent).toContain('19 K');
  });
});
