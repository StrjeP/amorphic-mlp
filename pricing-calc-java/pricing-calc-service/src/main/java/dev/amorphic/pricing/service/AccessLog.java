package dev.amorphic.pricing.service;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * One log line per web call, in the same shape as the Python service's access log (uvicorn), so the two services'
 * logs read alike side by side: {@code 172.18.0.5:41234 - "GET /convert?amount=10&from=GBP&to=USD HTTP/1.1" 200 3ms}.
 */
@Component
class AccessLog extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger("access");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            long ms = (System.nanoTime() - start) / 1_000_000;
            log.info("{}", line(request, response.getStatus(), ms));
        }
    }

    static String line(HttpServletRequest request, int status, long ms) {
        String query = request.getQueryString();
        String target = request.getRequestURI() + (query == null ? "" : "?" + query);
        return request.getRemoteAddr() + ":" + request.getRemotePort() + " - \"" + request.getMethod() + " " + target
                + " " + request.getProtocol() + "\" " + status + " " + ms + "ms";
    }
}
