package sn.kafountine.gestionmunicipale.shared.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Authentification Spring Security tirée d'un jeton d'accès vérifié : l'utilisateur et son rôle (ROLE_AGENT…). */
public final class JetonAuthentifie extends AbstractAuthenticationToken {
  private final transient AuthUser utilisateur;

  public JetonAuthentifie(AuthUser utilisateur) {
    super(utilisateur.role() == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + utilisateur.role())));
    this.utilisateur = utilisateur;
    setAuthenticated(true);
  }

  @Override
  public AuthUser getPrincipal() {
    return utilisateur;
  }

  /** Pas de mot de passe ici : le jeton a déjà été vérifié. */
  @Override
  public Object getCredentials() {
    return null;
  }
}
