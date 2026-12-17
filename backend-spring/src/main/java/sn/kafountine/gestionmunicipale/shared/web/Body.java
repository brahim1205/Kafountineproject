package sn.kafountine.gestionmunicipale.shared.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Corps de la requête déjà décodé par {@link BodyParsing}, {} par défaut : en JsonNode, ou converti en DTO. Avec
 * {@code @Valid}, le DTO passe par Bean Validation ; une erreur donne 400 « Données invalides ».
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface Body {}
