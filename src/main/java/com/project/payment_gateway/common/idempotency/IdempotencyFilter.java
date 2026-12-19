package com.project.payment_gateway.common.idempotency;

import com.project.payment_gateway.common.exception.IdempotencyConflictException;
import com.project.payment_gateway.common.exception.IdempotencyStoreUnavailableException;
import com.project.payment_gateway.merchant.security.MerchantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final Set<String> GUARDED_METHODS = Set.of("POST", "PUT", "PATCH");
    private static final Duration IN_PROGRESS_TTL = Duration.ofSeconds(30);
    private static final Duration COMPLETED_TTL = Duration.ofHours(24);
    private static final String REPLAY_HEADER = "X-Idempotent-Replay";
    private static final String IDEMPOTENCY_KEY = "X-Idempotency-Key";


    private final MerchantContext merchantContext;
    private final IdempotencyStore idempotencyStore;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        if (!GUARDED_METHODS.contains(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawKey = request.getHeader(IDEMPOTENCY_KEY);
        if (rawKey == null || rawKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        merchantContext.setIdempotencyKey(rawKey);

        UUID merchantId = merchantContext.getMerchantId();
        String route = request.getMethod() + ":" + request.getRequestURI();
        String key = (merchantId != null ? merchantId + ":" : "") + route + ":" + rawKey;

        boolean claimed;
        try {
            claimed = idempotencyStore.setIfAbsent(key, IN_PROGRESS_TTL);
        } catch (IdempotencyStoreUnavailableException ex) {
            log.warn("Idempotency store unavailable, rejecting request for key: {}", key, ex);
            handlerExceptionResolver.resolveException(request, response, null, ex);
            return;
        }

        if (!claimed) {
            //another thread has claimed this key
            Optional<String> existing = idempotencyStore.get(key);

            if (existing.isPresent() && !IdempotencyStore.IN_PROGRESS.equals((existing.get()))) {
                // it's not in-progress, but coming from the actual value stored in redis;
                replay(request, response, existing.get());
            } else {
                // it's in progress by another thread;
                var ex = new IdempotencyConflictException("A request with this idempotency key is in progress");
                handlerExceptionResolver.resolveException(request, response, null, ex);
            }
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        boolean completed = false;
        try {
            filterChain.doFilter(request, wrapper);
            completed = true;
        } finally {
            int status = wrapper.getStatus();
            byte[] bodyBytes = wrapper.getContentAsByteArray();

            // the wrapper buffered the body, so nothing reaches the client until this runs
            wrapper.copyBodyToResponse();

            if (completed && isCacheable(status)) {
                cache(key, status, wrapper.getContentType(), bodyBytes);
            } else {
                // nothing worth replaying: release the claim so the caller can retry
                // this same key instead of being locked out for the whole TTL
                idempotencyStore.delete(key);
            }
        }

    }

    private boolean isCacheable(int status) {
        return status >= 200 && status < 300;
    }

    private void cache(String key, int status, String contentType, byte[] bodyBytes) {
        try {
            String payload = objectMapper.writeValueAsString(new CachedResponse(
                    status,
                    contentType,
                    new String(bodyBytes, StandardCharsets.UTF_8)
            ));
            idempotencyStore.store(key, payload, COMPLETED_TTL);
        } catch (Exception ex) {
            // the response already went to the client, so only the replay is lost
            log.warn("Failed to cache idempotent response for key: {}", key, ex);
            idempotencyStore.delete(key);
        }
    }

    private void replay(HttpServletRequest request, HttpServletResponse response, String payload) throws IOException {
        CachedResponse cached;
        try {
            cached = objectMapper.readValue(payload, CachedResponse.class);
        } catch (Exception ex) {
            // unreadable cache entry: do not re-run a payment, report the collision
            log.warn("Unreadable idempotent response, cannot replay", ex);
            var conflict = new IdempotencyConflictException("A request with this idempotency key is in progress");
            handlerExceptionResolver.resolveException(request, response, null, conflict);
            return;
        }

        byte[] bodyBytes = cached.body() != null
                ? cached.body().getBytes(StandardCharsets.UTF_8)
                : new byte[0];

        response.setStatus(cached.status());
        if (cached.contentType() != null) {
            response.setContentType(cached.contentType());
        }
        response.setHeader(REPLAY_HEADER, "true");
        response.setContentLength(bodyBytes.length);
        response.getOutputStream().write(bodyBytes);
        response.flushBuffer();
    }

    record CachedResponse(int status, String contentType, String body) {
    }
}
