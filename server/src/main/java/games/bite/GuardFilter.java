package games.bite;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 밖에서 온 요청은 /api만 받고, 큰 본문과 너무 잦은 요청을 막는다. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GuardFilter extends OncePerRequestFilter {

    private static final int MAX_BODY = 1024;
    private static final int MAX_ADDRESSES = 10_000;

    private final int perMinute;
    private final Map<String, AtomicInteger> counts = new ConcurrentHashMap<>();
    private volatile long minute;

    public GuardFilter(@Value("${bite.rate-per-minute}") int perMinute) {
        this.perMinute = perMinute;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String forwarded = req.getHeader("X-Forwarded-For");
        if (!req.getRequestURI().startsWith("/api/") && forwarded != null) {
            res.setStatus(404);
            return;
        }
        if ("POST".equals(req.getMethod())
                && (req.getContentLengthLong() < 0 || req.getContentLengthLong() > MAX_BODY)) {
            res.setStatus(413);
            return;
        }
        if (tooMany(forwarded == null ? "local" : forwarded.substring(forwarded.lastIndexOf(',') + 1).trim())) {
            res.setStatus(429);
            return;
        }
        chain.doFilter(req, res);
    }

    private boolean tooMany(String address) {
        long now = System.currentTimeMillis() / 60_000;
        if (now != minute) {
            minute = now;
            counts.clear();
        }
        if (counts.size() >= MAX_ADDRESSES && !counts.containsKey(address)) {
            return true;
        }
        return counts.computeIfAbsent(address, k -> new AtomicInteger()).incrementAndGet() > perMinute;
    }
}
