package sn.kafountine.gestionmunicipale.shared.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Route ouverte sans connexion (connexion, santé, vérification d'un reçu…). Toute autre route de
 * l'application exige une session : l'oubli d'annotation ferme la route au lieu de l'ouvrir.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Public {}
