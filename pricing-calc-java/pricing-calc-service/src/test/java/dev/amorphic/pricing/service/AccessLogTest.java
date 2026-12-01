package dev.amorphic.pricing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class AccessLogTest {

    @Test
    void readsLikeThePythonAccessLog() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/convert");
        request.setQueryString("amount=10&from=GBP&to=USD");
        request.setRemoteAddr("172.18.0.5");
        request.setRemotePort(41234);
        assertEquals("172.18.0.5:41234 - \"GET /convert?amount=10&from=GBP&to=USD HTTP/1.1\" 200 3ms",
                AccessLog.line(request, 200, 3));
    }

    @Test
    void leavesOutAnEmptyQuery() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/invoke");
        request.setRemoteAddr("172.18.0.5");
        request.setRemotePort(41234);
        assertEquals("172.18.0.5:41234 - \"POST /invoke HTTP/1.1\" 200 0ms", AccessLog.line(request, 200, 0));
    }

    @Test
    void endsWithWhatTheCallWasAbout() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/invoke");
        request.setRemoteAddr("172.18.0.5");
        request.setRemotePort(41234);
        AccessLog.note(request, "envelope e-1: convert 10 GBP->USD = 12.50 USD");
        assertEquals("172.18.0.5:41234 - \"POST /invoke HTTP/1.1\" 200 4ms envelope e-1: convert 10 GBP->USD = 12.50 USD",
                AccessLog.line(request, 200, 4));
    }
}
