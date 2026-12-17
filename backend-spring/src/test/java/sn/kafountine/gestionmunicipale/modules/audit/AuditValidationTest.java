package sn.kafountine.gestionmunicipale.modules.audit;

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
import java.time.Year;

/** Bean Validation du corps de POST /api/v1/audit/export. */
class AuditValidationTest {
  private AuditService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(AuditService.class);
    when(service.exportCsv(org.mockito.ArgumentMatchers.anyInt())).thenReturn("");
    mvc = ChaineMvc.pour(new AuditController(service));
  }

  private ResultActions exporter(String json) throws Exception {
    return mvc.perform(post("/api/v1/audit/export").contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void sansAnneeLAnneeEnCoursEstExportee() throws Exception {
    exporter("{}").andExpect(status().isOk());
    verify(service).exportCsv(Year.now().getValue());
  }

  @Test
  void lAnneeDoitEtreUnEntierPlausible() throws Exception {
    exporter("{\"year\": 1999}").andExpect(uneErreur("year", "Trop petit : nombre doit être >=2000"));
    exporter("{\"year\": 2101}").andExpect(uneErreur("year", "Trop grand : nombre doit être <=2100"));
    exporter("{\"year\": 2026.5}").andExpect(uneErreur("year", "Entrée invalide : entier attendu, nombre reçu"));
    verifyNoInteractions(service);
  }
}
