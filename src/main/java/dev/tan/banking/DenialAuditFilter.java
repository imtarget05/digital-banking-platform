package dev.tan.banking;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Component
public class DenialAuditFilter extends OncePerRequestFilter {
    private static final String ANONYMOUS = "anonymous";
    private final JdbcTemplate jdbc;

    public DenialAuditFilter(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        StatusCapturingResponseWrapper wrapped = new StatusCapturingResponseWrapper(response);
        chain.doFilter(request, wrapped);
        int status = wrapped.getStatus();
        if (status >= 400 && status < 500) {
            try {
                recordDenial(request, status);
            } catch (Exception ignored) {
                // Denial audit must never alter the response the client already received.
            }
        }
    }

    private void recordDenial(HttpServletRequest request, int status) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = (auth != null && auth.isAuthenticated() && auth.getName() != null && !auth.getName().isBlank())
            ? auth.getName() : ANONYMOUS;
        String action = denialAction(status);
        String path = request.getRequestURI();
        String resourceType = pathType(path);
        String resourceId = pathId(path);
        String details = request.getMethod() + " " + path + " -> " + status;
        jdbc.update("""
            INSERT INTO audit_logs (id, actor_subject, action, resource_type, resource_id, occurred_at, details)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """, UUID.randomUUID().toString(), actor, action, resourceType, resourceId,
            Timestamp.from(Instant.now()), truncate(details));
    }

    private static String denialAction(int status) {
        return switch (status) {
            case 401 -> "AUTHENTICATION_FAILED";
            case 403 -> "AUTHORIZATION_DENIED";
            case 404 -> "RESOURCE_NOT_FOUND";
            default -> "REQUEST_REJECTED";
        };
    }

    private static String pathType(String path) {
        if (path.startsWith("/api/accounts")) return "ACCOUNT";
        if (path.startsWith("/api/transfers")) return "TRANSFER";
        if (path.startsWith("/api/admin")) return "ADMIN";
        return "API";
    }

    private static String pathId(String path) {
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            if (parts[i].equals("accounts") || parts[i].equals("transfers")) {
                return parts[i + 1];
            }
        }
        return "all";
    }

    private static String truncate(String message) {
        return message.length() <= 500 ? message : message.substring(0, 500);
    }

    private static final class StatusCapturingResponseWrapper extends HttpServletResponseWrapper {
        private int status = HttpServletResponse.SC_OK;
        StatusCapturingResponseWrapper(HttpServletResponse response) { super(response); }
        @Override public void sendError(int sc) throws IOException { status = sc; super.sendError(sc); }
        @Override public void sendError(int sc, String msg) throws IOException { status = sc; super.sendError(sc, msg); }
        @Override public void setStatus(int sc) { status = sc; super.setStatus(sc); }
        @Override public int getStatus() { return status; }
    }
}
