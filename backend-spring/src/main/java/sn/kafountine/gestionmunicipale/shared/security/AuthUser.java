package sn.kafountine.gestionmunicipale.shared.security;

/** Utilisateur authentifié de la requête. */
public record AuthUser(String userId, String sessionId, String role, String tokenType) {}
