package com.jarvis.auth;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final UserSessionRepository sessionRepository;
    private final OwnerActivityTracker ownerActivityTracker;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            UserSessionRepository sessionRepository,
            OwnerActivityTracker ownerActivityTracker) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.ownerActivityTracker = ownerActivityTracker;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7).trim();
        try {
            Claims claims = jwtService.parseToken(token);
            String userId = claims.getSubject();
            String tokenId = claims.getId();

            if (userId != null && tokenId != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                Optional<UserSession> sessionOpt = sessionRepository.findByTokenId(tokenId);
                if (sessionOpt.isPresent()
                        && !sessionOpt.get().isRevoked()
                        && sessionOpt.get().getExpiresAt().isAfter(Instant.now())) {
                    Optional<User> userOpt = userRepository.findById(userId);
                    if (userOpt.isPresent() && userOpt.get().getStatus() == UserStatus.ACTIVE) {
                        User user = userOpt.get();
                        if (user.getRole() == UserRole.OWNER) {
                            ownerActivityTracker.markOwnerActive();
                        }
                        JarvisUserPrincipal principal = new JarvisUserPrincipal(
                                user.getId(),
                                user.getEmail(),
                                user.getFullName(),
                                user.getRole(),
                                user.getStatus(),
                                tokenId
                        );
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                }
            }
        } catch (Exception ignored) {
            // Invalid or expired token -> remain unauthenticated
        }

        filterChain.doFilter(request, response);
    }
}
