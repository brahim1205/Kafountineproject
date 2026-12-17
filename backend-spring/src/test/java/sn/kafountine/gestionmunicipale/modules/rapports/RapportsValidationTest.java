package sn.kafountine.gestionmunicipale.modules.rapports;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps des PDF : reçu, et rapport annuel avec ses listes de lignes. */
class RapportsValidationTest {
  private RapportService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(RapportService.class);
    RapportService.Pdf pdf = new RapportService.Pdf("rapport.pdf", new byte[0]);
    when(service.report(any(), any())).thenReturn(pdf);
    when(service.receipt(any(), any())).thenReturn(pdf);
    mvc = ChaineMvc.pour(new RapportsController(service));
  }

  private ResultActions rapport(String modules) throws Exception {
    String json = "{\"year\": 2026, \"total\": 1000, \"tauxRecouvrement\": 80, \"totalTransactions\": 3, \"totalContribuables\": 2, "
        + "\"modules\": " + modules + ", \"topContribuables\": []}";
    return mvc.perform(post("/api/v1/exports/report.pdf").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void unRapportValideEstProduit() throws Exception {
    rapport("[{\"name\": \"Marché\", \"amount\": 1000, \"evolution\": 5.5}]").andExpect(status().isOk());
    verify(service).report(any(), any());
  }

  @Test
  void chaqueLigneEstValideeAvecSonChemin() throws Exception {
    rapport("[{\"name\": \"Marché\", \"amount\": 1}, {\"name\": \" \", \"amount\": 1}]").andExpect(uneErreur("modules.1.name", "Module invalide"));
    rapport("[{\"name\": \"Marché\", \"amount\": -1}]").andExpect(uneErreur("modules.0.amount", "Valeur positive ou nulle requise"));
  }

  @Test
  void uneCleInconnueDansUneLigneEstRefusee() throws Exception {
    rapport("[{\"name\": \"Marché\", \"amount\": 1, \"couleur\": \"vert\"}]").andExpect(uneErreur("modules.0", "Clé non reconnue : \"couleur\""));
  }

  @Test
  void laListeEstObligatoireEtLimitee() throws Exception {
    rapport("null").andExpect(uneErreur("modules", "Entrée invalide : tableau attendu"));
    rapport("[" + String.join(",", java.util.Collections.nCopies(51, "{\"name\": \"M\", \"amount\": 1}")) + "]")
        .andExpect(uneErreur("modules", "Trop grand : tableau doit avoir <=50 éléments"));
    verifyNoInteractions(service);
  }

  @Test
  void leRecuExigeUnMontantPositif() throws Exception {
    String recu = "{\"ticketNumber\": \"TX-2026-0042\", \"date\": \"17/12/2026\", \"time\": \"10:00\", \"contributor\": \"Awa Diatta\", "
        + "\"type\": \"Marché\", \"amount\": 0}";
    mvc.perform(post("/api/v1/exports/receipt.pdf").contentType(MediaType.APPLICATION_JSON).content(recu))
        .andExpect(uneErreur("amount", "Valeur positive requise"));
    mvc.perform(post("/api/v1/exports/receipt.pdf").contentType(MediaType.APPLICATION_JSON).content(recu.replace("\"amount\": 0", "\"amount\": 500")))
        .andExpect(status().isOk());
  }
}
