package sn.kafountine.gestionmunicipale.modules.marche;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

/** Bean Validation des corps de /api/v1/marche (places, paiements, annulation). */
class MarcheValidationTest {
  private static final String ID = "0b6f8f0e-5d2a-4c3b-9a1e-2f4d6c8b0a12";
  private static final String OCCUPANT = "7c1d2e3f-4a5b-4c6d-8e9f-0a1b2c3d4e5f";
  private MarcheService service;
  private MockMvc mvc;

  @BeforeEach
  void preparer() {
    service = mock(MarcheService.class);
    mvc = ChaineMvc.pour(new MarcheController(service));
  }

  private ResultActions envoyer(MockHttpServletRequestBuilder requete, String json) throws Exception {
    return mvc.perform(requete.contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private MarcheService.PlaceInput placeModifiee(String json) throws Exception {
    preparer();
    envoyer(put("/api/v1/marche/places/" + ID), json).andExpect(status().isOk());
    ArgumentCaptor<MarcheService.PlaceInput> entree = ArgumentCaptor.forClass(MarcheService.PlaceInput.class);
    verify(service).updatePlace(any(), eq(ID), entree.capture());
    return entree.getValue();
  }

  @Test
  void unePlaceExigeUnNumeroSousLUnDeSesDeuxNoms() throws Exception {
    envoyer(post("/api/v1/marche/places"), "{\"type\": \"Étal\", \"zone\": \"A\", \"tarif\": 500}")
        .andExpect(uneErreur("numeroPlace", "Le numéro de place est requis"));
    verifyNoInteractions(service);
    envoyer(post("/api/v1/marche/places"), "{\"numero\": \" 12 \", \"type\": \"Étal\", \"zone\": \"A\", \"tarif\": 500}")
        .andExpect(status().isCreated());
    ArgumentCaptor<MarcheService.PlaceInput> entree = ArgumentCaptor.forClass(MarcheService.PlaceInput.class);
    verify(service).createPlace(any(), entree.capture());
    assertEquals("12", entree.getValue().numero());
  }

  @Test
  void unePlaceRefuseUnTarifNegatifEtUnOccupantMalForme() throws Exception {
    envoyer(post("/api/v1/marche/places"), "{\"numeroPlace\": \"12\", \"type\": \"Étal\", \"zone\": \"A\", \"tarif\": -1}")
        .andExpect(uneErreur("tarif", "Valeur positive ou nulle requise"));
    envoyer(post("/api/v1/marche/places"), "{\"numeroPlace\": \"12\", \"type\": \"Étal\", \"zone\": \"A\", \"tarif\": 1, \"occupantId\": \"\"}")
        .andExpect(uneErreur("occupantId", "Identifiant invalide"));
    verifyNoInteractions(service);
  }

  @Test
  void lOccupantSeChangeSeLibereOuResteSelonLaValeurEnvoyee() throws Exception {
    MarcheService.PlaceInput absent = placeModifiee("{\"tarif\": 600}");
    assertFalse(absent.occupantProvided());
    MarcheService.PlaceInput vide = placeModifiee("{\"occupantId\": \"\"}");
    assertFalse(vide.occupantProvided());
    MarcheService.PlaceInput libere = placeModifiee("{\"occupantId\": null}");
    assertTrue(libere.occupantProvided());
    assertNull(libere.occupantId());
    MarcheService.PlaceInput change = placeModifiee("{\"occupantId\": \"" + OCCUPANT + "\"}");
    assertTrue(change.occupantProvided());
    assertEquals(OCCUPANT, change.occupantId());
  }

  @Test
  void unPaiementExigeSaPlaceUnMontantPositifEtUneDateLisible() throws Exception {
    envoyer(post("/api/v1/marche/paiements"), "{\"montant\": 500, \"periode\": \"Mai\"}").andExpect(uneErreur("placeId", "Identifiant invalide"));
    envoyer(post("/api/v1/marche/paiements"), "{\"placeId\": \"" + ID + "\", \"montant\": 0, \"periode\": \"Mai\"}")
        .andExpect(uneErreur("montant", "Valeur positive requise"));
    envoyer(post("/api/v1/marche/paiements"), "{\"placeId\": \"" + ID + "\", \"montant\": 5, \"periode\": \"Mai\", \"datePaiement\": \"hier\"}")
        .andExpect(uneErreur("datePaiement", "Date invalide"));
    envoyer(post("/api/v1/marche/paiements"), "{\"placeId\": \"" + ID + "\", \"montant\": 5, \"periode\": \"Mai\", \"modePaiement\": \"CARTE\"}")
        .andExpect(status().isBadRequest());
    verifyNoInteractions(service);
  }

  @Test
  void lAnnulationExigeUnMotifDeTroisCaracteres() throws Exception {
    envoyer(post("/api/v1/marche/paiements/" + ID + "/annuler"), "{\"motif\": \" ok \"}").andExpect(uneErreur("motif", "Motif requis"));
    verifyNoInteractions(service);
    envoyer(post("/api/v1/marche/paiements/" + ID + "/annuler"), "{\"motif\": \" erreur de saisie \"}").andExpect(status().isOk());
    verify(service).cancelPayment(any(), eq(ID), eq("erreur de saisie"));
  }
}
