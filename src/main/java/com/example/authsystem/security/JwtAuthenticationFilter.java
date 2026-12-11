package com.example.authsystem.security;

import com.example.authsystem.store.InMemoryUserStore;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads "Authorization: Bearer &lt;jwt&gt;", validates it, rejects revoked (logged-out) tokens and
 * populates the SecurityContext. If anything is wrong the context stays empty and the request is
 * later answered with 401 by the authentication entry point.
 *
 * <p>Intentionally NOT a Spring bean: a Filter bean would also be auto-registered in the servlet
 * container and could run outside the security chain. SecurityConfig instantiates it directly.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Request attribute holding the validated {@link Claims}; used by logout. */
    public static final String CLAIMS_ATTRIBUTE = "auth.jwt.claims";

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final TokenBlacklist blacklist;
    private final InMemoryUserStore users;

    public JwtAuthenticationFilter(JwtService jwtService, TokenBlacklist blacklist, InMemoryUserStore users) {
        this.jwtService = jwtService;
        this.blacklist = blacklist;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            try {
                Claims claims = jwtService.parse(token);
                if (!blacklist.isRevoked(claims.getId())) {
                    users.findByUsername(claims.getSubject()).ifPresent(user -> {
                        var authentication = new UsernamePasswordAuthenticationToken(
                                user.getUsername(), null,
                                List.of(new SimpleGrantedAuthority(user.getUserType().authority())));
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        request.setAttribute(CLAIMS_ATTRIBUTE, claims);
                    });
                }
            } catch (JwtException | IllegalArgumentException e) {
                log.debug("Rejected JWT: {}", e.getMessage());
            }
        }
        chain.doFilter(request, response);
    }
}
