package sn.kafountine.gestionmunicipale.modules.parametres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static sn.kafountine.gestionmunicipale.shared.web.ChaineMvc.uneErreur;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import sn.kafountine.gestionmunicipale.shared.web.ChaineMvc;

/** Bean Validation des corps de /api/v1/settings (tarifs, pénalités, sauvegardes). */
class ParametresValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private ParametresService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(ParametresService.class);
    mvc = ChaineMvc.pour(new ParametresController(service));
  }

  private ResultActions envoyer(MockHttpServletRequestBuilder requete, String json) throws Exception {
    return mvc.perform(requete.contentType(MediaType.APPLICATION_JSON).content(json));
  }

  @Test
  void unTarifCreeExigeSesChampsMaisPasUnTarifModifie() throws Exception {
    envoyer(post("/api/v1/settings/tarifs"), "{\"categorie\": \"Marché\", \"nom\": \"Étal\", \"unite\": \"mois\"}")
        .andExpect(uneErreur("montant", "Valeur positive ou nulle requise"));
    envoyer(post("/api/v1/settings/tarifs"), "{\"categorie\": \" \", \"nom\": \"Étal\", \"montant\": 500, \"unite\": \"mois\"}")
        .andExpect(uneErreur("categorie", "Catégorie requise"));
    envoyer(put("/api/v1/settings/tarifs/" + ID), "{\"montant\": -1}").andExpect(uneErreur("montant", "Valeur positive ou nulle requise"));
    verifyNoInteractions(service);

    envoyer(put("/api/v1/settings/tarifs/" + ID), "{\"montant\": 750}").andExpect(status().isOk());
    ArgumentCaptor<ParametresService.TariffInput> entree = ArgumentCaptor.forClass(ParametresService.TariffInput.class);
    verify(service).updateTariff(any(), eq(ID), entree.capture());
    assertEquals(750.0, entree.getValue().montant());
    assertNull(entree.getValue().nom());
    assertFalse(entree.getValue().descriptionProvided());
  }

  @Test
  void unePenaliteCreeeExigeSonTypeEtSonDelai() throws Exception {
    envoyer(post("/api/v1/settings/penalites"), "{\"type\": \"Retard\", \"montant\": 1000}").andExpect(uneErreur("delai", "Délai requis"));
    envoyer(post("/api/v1/settings/penalites"), "{\"type\": \"Retard\", \"montant\": 1000, \"delai\": \"30 jours\", \"actif\": \"oui\"}")
        .andExpect(uneErreur("actif", "Entrée invalide : booléen attendu, chaîne de caractères reçu"));
    verifyNoInteractions(service);
  }

  @Test
  void laRestaurationNAccepteQuUnNomDeSauvegarde() throws Exception {
    envoyer(post("/api/v1/settings/backups/restore"), "{\"filename\": \"../../etc/passwd\"}")
        .andExpect(uneErreur("filename", "Nom de fichier de sauvegarde invalide"));
    envoyer(post("/api/v1/settings/backups"), "{\"chemin\": \"/tmp\"}").andExpect(uneErreur("", "Clé non reconnue : \"chemin\""));
    verifyNoInteractions(service);
    envoyer(post("/api/v1/settings/backups/restore"), "{\"filename\": \"backup-2026-12-01_10-00-00-000.json\"}").andExpect(status().isOk());
    verify(service).restoreBackup(any(), eq("backup-2026-12-01_10-00-00-000.json"));
  }
}
