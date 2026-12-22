package sn.kafountine.gestionmunicipale.modules.urbanisme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import sn.kafountine.gestionmunicipale.modules.caisse.CaisseOuverte;
import sn.kafountine.gestionmunicipale.modules.notifications.AlerteRoles;
import sn.kafountine.gestionmunicipale.modules.transactions.JdbcTaxCatalog;
import sn.kafountine.gestionmunicipale.modules.transactions.TaxCatalog;
import sn.kafountine.gestionmunicipale.shared.audit.AuditTrail;
import sn.kafountine.gestionmunicipale.shared.domain.ContribuableLookup;
import sn.kafountine.gestionmunicipale.shared.numbering.NumeroSequence;

/** Le dossier d'urbanisme suit le catalogue des tarifs, celui que l'écran affiche. */
class TarifDossierTest {
  private final TaxCatalog catalog = mock(TaxCatalog.class);
  private UrbanismeService service;

  @BeforeEach
  void preparer() throws Exception {
    // Vraie nomenclature municipale embarquée.
    List<TaxCatalog.Service> tarifs = new JdbcTaxCatalog(null, new ObjectMapper()).fallbackServices().get("urbanisme-habitat");
    when(catalog.listServices("urbanisme-habitat")).thenReturn(tarifs);
    service = new UrbanismeService(mock(UrbanismeRepository.class), mock(ContribuableLookup.class), mock(AuditTrail.class),
        mock(NumeroSequence.class), mock(CaisseOuverte.class), catalog, mock(AlerteRoles.class));
  }

  @ParameterizedTest
  @CsvSource({
      "urbanisme-habitat-permis-permis-construire-habitation, 180, 25000",
      "urbanisme-habitat-permis-permis-construire-commercial-industriel, 180, 100000",
      "Permis - Permis renouveler habitation, , 15000",
      "urbanisme-habitat-lotissement-certificat-d-urbanisme, 250, 250000",
      "urbanisme-habitat-taxes-foncieres-terrains-non-mis-en-valeur, 300, 6000",
      "urbanisme-habitat-lotissement-certificat-d-urbanisme, , 1000",
      "permis-construire, 180, 25000",
      "autorisation-construire, , 2500",
  })
  void appliqueLeTarifDuCatalogue(String type, Double surface, double attendu) {
    assertEquals(attendu, UrbanismeService.montantOfficiel(service.resolveType(type), surface));
  }

  @Test
  void suitUnTarifModifieDansLesParametres() {
    when(catalog.listServices("urbanisme-habitat"))
        .thenReturn(List.of(new TaxCatalog.Service("urbanisme-habitat-cloture", "Clôture", 300, "par m²", null)));
    assertEquals(3000, UrbanismeService.montantOfficiel(service.resolveType("urbanisme-habitat-cloture"), 10.0));
  }
}
