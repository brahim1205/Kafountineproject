import { ChangeDetectionStrategy, Component, inject, signal, computed, effect, untracked } from '@angular/core';
import { CamionFrigorifique, Expedition } from '../../../services/quai-peche';
import { dateDuJour, exporterLignes, FormatExport } from '../../../utils/export';
import { ExportMenu } from '../../../shared/ui/export-menu/export-menu';
import { Pagination } from '../../../shared/ui/pagination/pagination';
import { fetchAllPages } from '../../../shared/utils/server-list';
import { CamionsTable } from './components/camions-table';
import { ExpeditionsTable } from './components/expeditions-table';
import { CamionModal } from './components/camion-modal';
import { ExpeditionModal } from './components/expedition-modal';
import { DetailModal } from './components/detail-modal';
import { PaiementExpeditionModal } from './components/paiement-expedition-modal';
import { RecuPDF } from '../../../components/feature/recu-pdf';
import { STATUTS_CAMION, STATUTS_EXPEDITION, formatDate } from './components/statuts';
import { YearService } from '../../../core/year/year.service';
import { AuthService } from '../../../core/auth/auth.service';
import { serverList } from '../../../shared/utils/server-list';
import { QuaiPecheApi } from '../../../services/quai-peche';

type Tab = 'camions' | 'expeditions';

type ModalState =
  | { type: 'camion' | 'expedition' }
  | { type: 'detail-camion'; item: CamionFrigorifique }
  | { type: 'detail-expedition'; item: Expedition }
  | { type: 'paiement'; item: Expedition }
  | { type: 'recu'; item: Expedition }
  | null;

@Component({
  selector: 'app-camions-page',
  host: { class: 'contents' },
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CamionsTable, ExpeditionsTable, Pagination, CamionModal, ExpeditionModal, DetailModal, PaiementExpeditionModal, RecuPDF, ExportMenu],
  templateUrl: './page.html',
})
export class CamionsPage {
  protected readonly Object = Object;
  protected readonly yearService = inject(YearService);
  protected readonly auth = inject(AuthService);
  protected readonly quaiPecheApi = inject(QuaiPecheApi);
  protected readonly selectedYear = this.yearService.selectedYear;

  protected readonly isCurrentYear = computed(() => this.selectedYear() === new Date().getFullYear());

  protected readonly role = computed(() => this.auth.role());

  protected readonly canManage = computed(() => this.isCurrentYear() && (this.role() === 'admin' || this.role() === 'super_admin' || this.role() === 'quai_peche' || this.role() === 'regisseur'));

  /** La taxe de passage s'enregistre par l'agent du quai, le régisseur ou le super administrateur (l'administrateur consulte). */
  protected readonly canPay = computed(() => this.isCurrentYear() && (this.role() === 'super_admin' || this.role() === 'quai_peche' || this.role() === 'regisseur'));

  protected recuHeure(value: string): string {
    return new Date(value).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
  }

  protected async apresPaiement(expedition: Expedition) {
    await this.loadData();
    this.modal.set({ type: 'recu', item: expedition });
  }

  protected readonly canDelete = computed(() => this.isCurrentYear() && (this.role() === 'admin' || this.role() === 'super_admin'));

  protected readonly actionError = signal('');

  protected readonly activeTab = signal<Tab>('camions');

  protected readonly modal = signal<ModalState>(null);

  /** Le détail affiche, selon `kind`, les champs du camion ou de l'expédition. */
  protected asDetail(item: CamionFrigorifique | Expedition) {
    return item as CamionFrigorifique & Expedition;
  }

  protected readonly camionsList = serverList<CamionFrigorifique>((query) => this.quaiPecheApi.camions.page({ year: this.selectedYear(), ...query }), computed(() => [this.selectedYear()]));

  protected readonly expeditionsList = serverList<Expedition>((query) => this.quaiPecheApi.expeditions.page({ year: this.selectedYear(), ...query }), computed(() => [this.selectedYear()]));

  protected readonly list = computed(() => this.activeTab() === 'camions' ? this.camionsList : this.expeditionsList);

  protected readonly loading = computed(() => this.list().loading());

  protected readonly errorMsg = computed(() => this.actionError() || this.list().error());

  protected readonly searchTerm = computed(() => this.list().search());

  protected readonly setSearchTerm = computed(() => this.list().setSearch);

  protected readonly statutFilter = computed(() => this.list().statut());

  protected readonly setStatutFilter = computed(() => this.list().setStatut);

  protected async loadData() {
    this.camionsList.reload();
    this.expeditionsList.reload();
    }

  protected readonly camionsActifs = signal<CamionFrigorifique[]>([]);

  protected changeTab(tab: Tab) {
    this.activeTab.set(tab);
    }

  protected readonly stats = computed(() => [
    { label: 'Total camions', value: this.camionsList.yearTotal(), icon: 'ri-truck-line', tone: 'bg-blue-100 text-blue-600' },
    { label: 'Camions actifs', value: this.camionsList.counts().ACTIF || 0, icon: 'ri-checkbox-circle-line', tone: 'bg-green-100 text-green-600' },
    { label: 'Expéditions', value: this.expeditionsList.yearTotal(), icon: 'ri-send-plane-line', tone: 'bg-emerald-100 text-emerald-600' },
    {
    label: 'Taxes de passage payées',
    value: `${(this.expeditionsList.meta().somme || 0).toLocaleString('fr-FR')} FCFA`,
    icon: 'ri-money-dollar-circle-line',
    tone: 'bg-emerald-100 text-emerald-600',
    },
    ]);

  protected readonly statuts = computed(() => this.activeTab() === 'camions' ? STATUTS_CAMION : STATUTS_EXPEDITION);

  protected async afterChange() {
    this.modal.set(null);
    await this.loadData();
    }

  protected async supprimerCamion(camion: CamionFrigorifique) {
    if (!confirm(`Supprimer le camion ${camion.immatriculation} ?`))
    return;
    try {
    this.actionError.set('');
    await this.quaiPecheApi.camions.supprimer(camion.id);
    await this.loadData();
    }
    catch (error) {
    this.actionError.set(error instanceof Error ? error.message : 'Impossible de supprimer le camion.');
    }
    }

  protected async exporter(format: FormatExport) {
    const query = { year: this.selectedYear(), search: this.list().appliedSearch(), statut: this.list().statutValue() };
    if (this.activeTab() === 'camions') {
    const rows = await fetchAllPages((page, limit) => this.quaiPecheApi.camions.page({ ...query, page, limit }));
    exporterLignes(format, 'Camions frigorifiques', `camions_${dateDuJour()}`, [
    ['Immatriculation', 'Marque', 'Modèle', 'Capacité (kg)', 'Chauffeur', 'Téléphone', 'Statut'],
    ...rows.map((c) => [c.immatriculation, c.marque, c.modele, c.capacite, c.chauffeur, c.telephone, STATUTS_CAMION[c.statut]?.label || c.statut]),
    ]);
    }
    else {
    const rows = await fetchAllPages((page, limit) => this.quaiPecheApi.expeditions.page({ ...query, page, limit }));
    exporterLignes(format, 'Expéditions des camions frigorifiques', `expeditions_${dateDuJour()}`, [
    ['Numéro', 'Camion', 'Poids (kg)', 'Destination', 'Ticket taxe de passage', 'Taxe (FCFA)', 'Date', 'Statut'],
    ...rows.map((e) => [
    e.numero,
    e.camion?.immatriculation,
    e.poids,
    e.destination,
    e.paiement?.statut === 'PAYE' ? e.paiement.numero : '',
    e.paiement?.statut === 'PAYE' ? e.paiement.montant : '',
    formatDate(e.date),
    STATUTS_EXPEDITION[e.statut]?.label || e.statut,
    ]),
    ]);
    }
    }

  protected asSummary() {
    return ([
    ['camions', 'Camions', 'ri-truck-line'],
    ['expeditions', 'Expéditions', 'ri-send-plane-line'],
    ] as const);
  }

  constructor() {
    effect((onCleanup) => {
      void onCleanup;
      void this.modal()?.type;
      this.selectedYear();
      const cleanup = untracked(() => (() => {
    if (this.modal()?.type !== 'expedition')
    return;
    this.quaiPecheApi.camions.liste({ year: this.selectedYear() }).then((rows) => this.camionsActifs.set(rows.filter((c) => c.statut === 'ACTIF')))
    .catch(() => this.actionError.set('Impossible de charger les camions.'));
    })());
      if (typeof cleanup === 'function') onCleanup(cleanup);
    });
  }
}
