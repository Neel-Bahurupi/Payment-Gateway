package com.project.payment_gateway.merchant.security;

import com.project.payment_gateway.common.exception.InvalidTokenException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final MerchantContext merchantContext;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain) throws ServletException, IOException {
        log.debug("Incoming request: {} {}", request.getMethod(), request.getRequestURI());

        try {

            final String authorizationHeader = request.getHeader("Authorization");

            if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
                filterChain.doFilter(request, response);
                return;
            }

            String jwtToken = authorizationHeader.substring(BEARER_PREFIX.length()).trim();

            Claims claims = jwtUtil.verifyAccessToken(jwtToken);

            if (claims != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                var auth = new UsernamePasswordAuthenticationToken(claims.getSubject(),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + jwtUtil.extractRoles(claims)))
                );

                SecurityContextHolder.getContext().setAuthentication(auth);

                String merchantId = jwtUtil.extractMerchantId(claims);
                if (merchantId == null) {
                    throw new InvalidTokenException("Token is missing the merchant_id claim");
                }
                merchantContext.setMerchantId(UUID.fromString(merchantId));

            }

        } catch (JwtException | IllegalArgumentException | InvalidTokenException ex) {
            log.warn("JWT authentication failed for {} {}: {}",
                    request.getMethod(), request.getRequestURI(), ex.getMessage());
            SecurityContextHolder.clearContext();
            handlerExceptionResolver.resolveException(request, response, null,
                    new InvalidTokenException("Invalid or expired token"));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
