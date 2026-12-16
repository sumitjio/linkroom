package dev.linkloom;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class RequestLimits extends OncePerRequestFilter {
    private final Map<String, Bucket> buckets = Map.of(
        "/api/login", new Bucket(12, 1),
        "/api/register", new Bucket(6, 10),
        "/api/links", new Bucket(20, 3));

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String path = request.getServletPath();
        if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        Bucket bucket = buckets.get(path);
        boolean authenticatedCreate = !"/api/links".equals(path)
            || SecurityContextHolder.getContext().getAuthentication() != null;
        if (bucket != null && "POST".equals(request.getMethod()) && authenticatedCreate && !bucket.take()) {
            response.setStatus(429);
            response.setHeader(HttpHeaders.RETRY_AFTER, Integer.toString(bucket.refillSeconds));
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"status\":429,\"detail\":\"Too many requests. Wait a moment and try again.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private static final class Bucket {
        private final int capacity;
        private final int refillSeconds;
        private double available;
        private long lastCheck = System.nanoTime();

        Bucket(int capacity, int refillSeconds) {
            this.capacity = capacity;
            this.refillSeconds = refillSeconds;
            available = capacity;
        }

        synchronized boolean take() {
            long now = System.nanoTime();
            available = Math.min(capacity, available + (now - lastCheck)
                / (double) TimeUnit.SECONDS.toNanos(refillSeconds));
            lastCheck = now;
            if (available < 1) return false;
            available--;
            return true;
        }
    }
}
