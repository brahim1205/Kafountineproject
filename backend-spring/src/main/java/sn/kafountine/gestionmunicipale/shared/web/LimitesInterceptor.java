package sn.kafountine.gestionmunicipale.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import sn.kafountine.gestionmunicipale.shared.security.RateLimit;

/**
 * Limitation propre à une route ({@link RateLimit}), appliquée juste avant le contrôleur. L'accès lui-même
 * (jeton, @Public, @Roles, consultation seule) est décidé plus tôt par Spring Security (shared/security/SecuriteConfig).
 */
@Configuration
public class LimitesInterceptor implements HandlerInterceptor, WebMvcConfigurer {
  private final RateLimiter rateLimiter;

  public LimitesInterceptor(RateLimiter rateLimiter) {
    this.rateLimiter = rateLimiter;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this);
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)) return true;
    RateLimit limit = method.getMethodAnnotation(RateLimit.class);
    if (limit != null) rateLimiter.check(request, response, limit.prefix(), limit.windowMs(), limit.max(), limit.key(), null);
    return true;
  }
}
