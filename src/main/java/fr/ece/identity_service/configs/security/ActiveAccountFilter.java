package fr.ece.identity_service.configs.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtre applicatif bloquant les comptes locaux non {@code ACTIVE} sur les endpoints protégés
 * (hormis l'accès à sa propre ressource).
 */
@RequiredArgsConstructor
public class ActiveAccountFilter extends OncePerRequestFilter {

  private static final String ME_PATH = "/api/v1/identities/me";

  private final ActiveAccountChecker activeAccountChecker;
  private final RestAccessDeniedHandler accessDeniedHandler;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwtAuth
        && !ME_PATH.equals(request.getRequestURI())) {
      String subject = jwtAuth.getToken().getSubject();
      if (subject != null && !subject.isBlank() && activeAccountChecker.isAccountBlocked(subject)) {
        accessDeniedHandler.handle(
            request, response, new AccessDeniedException("Account is not active"));
        return;
      }
    }
    filterChain.doFilter(request, response);
  }
}
