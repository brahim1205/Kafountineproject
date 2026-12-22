import { Pipe, PipeTransform } from '@angular/core';
import { libelleTarif } from '../utils/libelle-tarif';

/** Affiche un nom du catalogue des tarifs avec ses accents : {{ service.nom | libelleTarif }}. */
@Pipe({ name: 'libelleTarif' })
export class LibelleTarifPipe implements PipeTransform {
  transform(texte: string | null | undefined): string {
    return libelleTarif(texte);
  }
}
