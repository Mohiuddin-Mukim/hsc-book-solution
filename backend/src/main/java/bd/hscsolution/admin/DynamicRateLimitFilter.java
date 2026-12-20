package bd.hscsolution.admin;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DynamicRateLimitFilter extends jakarta.servlet.http.HttpFilter {
    private static final int MAX_TRACKED_CLIENTS = 50_000;
    private final JdbcTemplate db;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong requestsSeen = new AtomicLong();
    private volatile Config cached;
    private volatile long loadedAt;

    public DynamicRateLimitFilter(JdbcTemplate d) {
        db = d;
    }

    private Config config() {
        long now = System.currentTimeMillis();
        Config c = cached;
        if (c != null && now - loadedAt < 5000) return c;
        synchronized (this) {
            if (cached == null || now - loadedAt >= 5000) {
                cached = db.query("select requests,window_seconds,enabled from api_rate_limit_config where scope='API_GLOBAL'", rs -> {
                    if (!rs.next()) return null;
                    return new Config(rs.getInt(1), rs.getInt(2), rs.getBoolean(3));
                });
                loadedAt = now;
            }
            return cached;
        }
    }

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws IOException, ServletException {
        String path = req.getRequestURI();
        if (!path.startsWith("/api/v1/") || path.startsWith("/api/v1/admin/") || path.startsWith("/api/v1/health") || path.startsWith("/api/v1/actuator")) {
            chain.doFilter(req, res);
            return;
        }
        Config cfg = config();
        if (cfg == null || !cfg.enabled) {
            chain.doFilter(req, res);
            return;
        }
        String ip = req.getRemoteAddr();
        long now = System.currentTimeMillis();
        if (requestsSeen.incrementAndGet() % 1024 == 0) {
            long expiry = now - cfg.windowSeconds * 1000L;
            windows.entrySet().removeIf(e -> e.getValue().started < expiry);
        }
        if (!windows.containsKey(ip) && windows.size() >= MAX_TRACKED_CLIENTS) {
            res.setStatus(429);
            res.setHeader("Retry-After", String.valueOf(cfg.windowSeconds));
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":\"RATE_LIMITED\",\"message\":\"Rate limit capacity reached.Try again later.\"}");
            return;
        }
        Window w = windows.compute(ip, (k, old) -> old == null || now - old.started >= cfg.windowSeconds * 1000L ? new Window(now, new AtomicInteger(1)) : new Window(old.started, new AtomicInteger(old.count.incrementAndGet())));
        if (w.count.get() > cfg.requests) {
            long retry = Math.max(1, (cfg.windowSeconds * 1000L - (now - w.started)) / 1000L);
            res.setStatus(429);
            res.setHeader("Retry-After", String.valueOf(retry));
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests. Try again later.\"}");
            return;
        }
        chain.doFilter(req, res);
    }

    record Config(int requests, int windowSeconds, boolean enabled) {
    }

    record Window(long started, AtomicInteger count) {
    }
}
