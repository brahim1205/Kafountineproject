import { ChangeDetectionStrategy, Component, input, computed } from '@angular/core';

@Component({
  selector: 'app-statut-badge',
  host: { class: 'contents' },
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [],
  templateUrl: './statut-badge.html',
})
export class StatutBadge {

  readonly statut = input.required<string>();

  readonly statuts = input.required<Record<string, { label: string; badge: string }>>();

  protected readonly known = computed(() => this.statuts()[this.statut()]);
}
