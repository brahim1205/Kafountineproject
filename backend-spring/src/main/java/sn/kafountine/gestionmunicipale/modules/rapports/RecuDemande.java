package sn.kafountine.gestionmunicipale.modules.rapports;

import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.TROP_LONG;
import static sn.kafountine.gestionmunicipale.shared.validation.Saisie.rogne;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/v1/reports/receipt.pdf : contenu du reçu à imprimer, tel qu'affiché à l'écran. */
public record RecuDemande(
    @NotBlank(message = "Numéro requis") @Size(max = 120, message = "Numéro requis (max 120)") String ticketNumber,
    @NotBlank(message = "Date requise") @Size(max = 80, message = "Date requise (max 80)") String date,
    @NotBlank(message = "Heure requise") @Size(max = 20, message = "Heure requise (max 20)") String time,
    @NotBlank(message = "Contribuable requis") @Size(max = 160, message = "Contribuable requis (max 160)") String contributor,
    @NotBlank(message = "Type requis") @Size(max = 160, message = "Type requis (max 160)") String type,
    @NotNull(message = "Valeur positive requise") @Positive(message = "Valeur positive requise") Double amount,
    @Size(max = 120, message = TROP_LONG) String agent,
    @Size(max = 20, message = TROP_LONG) String telephone,
    @Size(max = 40, message = TROP_LONG) String nin,
    @Size(max = 255, message = TROP_LONG) String adresse,
    @Size(max = 120, message = TROP_LONG) String reference,
    @Size(max = 160, message = TROP_LONG) String categorie,
    @Size(max = 160, message = TROP_LONG) String service,
    @Size(max = 40, message = TROP_LONG) String quantite,
    @Size(max = 80, message = TROP_LONG) String unite,
    @Size(max = 80, message = TROP_LONG) String tarifUnitaire,
    @Size(max = 80, message = TROP_LONG) String modePaiement,
    @Size(max = 80, message = TROP_LONG) String statut,
    @Size(max = 255, message = TROP_LONG) String localisation,
    @Size(max = 160, message = TROP_LONG) String nature,
    @Size(max = 500, message = TROP_LONG) String description) {

  public RecuDemande {
    ticketNumber = rogne(ticketNumber);
    date = rogne(date);
    time = rogne(time);
    contributor = rogne(contributor);
    type = rogne(type);
    agent = rogne(agent);
    telephone = rogne(telephone);
    nin = rogne(nin);
    adresse = rogne(adresse);
    reference = rogne(reference);
    categorie = rogne(categorie);
    service = rogne(service);
    quantite = rogne(quantite);
    unite = rogne(unite);
    tarifUnitaire = rogne(tarifUnitaire);
    modePaiement = rogne(modePaiement);
    statut = rogne(statut);
    localisation = rogne(localisation);
    nature = rogne(nature);
    description = rogne(description);
  }

  RapportService.Recu versEntree() {
    return new RapportService.Recu(ticketNumber, date, time, contributor, type, amount, agent, telephone, nin, adresse, reference, categorie, service,
        quantite, unite, tarifUnitaire, modePaiement, statut, localisation, nature, description);
  }
}
