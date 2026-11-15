package projectsap.sap.core.server;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BillServerTest {

    static class FakeHttpExchange extends HttpExchange {
        private final String method;
        private final Headers responseHeaders = new Headers();
        int responseCode = -1;
        long responseLength = -1;

        FakeHttpExchange(String method) {
            this.method = method;
        }

        @Override public Headers getRequestHeaders() { return new Headers(); }
        @Override public Headers getResponseHeaders() { return responseHeaders; }
        @Override public URI getRequestURI() { return URI.create("/test"); }
        @Override public String getRequestMethod() { return method; }
        @Override public HttpContext getHttpContext() { return null; }
        @Override public void close() {}
        @Override public InputStream getRequestBody() { return InputStream.nullInputStream(); }
        @Override public OutputStream getResponseBody() { return OutputStream.nullOutputStream(); }
        @Override public void sendResponseHeaders(int rCode, long responseLength) {
            this.responseCode = rCode;
            this.responseLength = responseLength;
        }
        @Override public InetSocketAddress getRemoteAddress() { return null; }
        @Override public int getResponseCode() { return responseCode; }
        @Override public InetSocketAddress getLocalAddress() { return null; }
        @Override public String getProtocol() { return "HTTP/1.1"; }
        @Override public Object getAttribute(String name) { return null; }
        @Override public void setAttribute(String name, Object value) {}
        @Override public void setStreams(InputStream i, OutputStream o) {}
        @Override public HttpPrincipal getPrincipal() { return null; }
    }

    @Test
    @DisplayName("Should parse query string with multiple and encoded parameters")
    void testParseQuery() {
        Map<String, String> params = BillServer.parseQuery("service=bills&status=OPEN&search=hello%20world");
        assertEquals(3, params.size());
        assertEquals("bills", params.get("service"));
        assertEquals("OPEN", params.get("status"));
        assertEquals("hello world", params.get("search"));

        assertTrue(BillServer.parseQuery(null).isEmpty());
        assertTrue(BillServer.parseQuery("").isEmpty());
    }

    @Test
    @DisplayName("Should identify proper MIME types by extension")
    void testGetContentType() {
        assertEquals("text/html; charset=UTF-8", BillServer.getContentType("index.html"));
        assertEquals("text/css; charset=UTF-8", BillServer.getContentType("styles.css"));
        assertEquals("application/javascript; charset=UTF-8", BillServer.getContentType("app.js"));
        assertEquals("application/json; charset=UTF-8", BillServer.getContentType("data.json"));
        assertEquals("image/png", BillServer.getContentType("logo.png"));
        assertEquals("application/octet-stream", BillServer.getContentType("archive.unknown"));
    }

    @Test
    @DisplayName("Should add CORS headers to HttpExchange")
    void testAddCorsHeaders() {
        FakeHttpExchange exchange = new FakeHttpExchange("GET");
        BillServer.addCorsHeaders(exchange);

        assertEquals("*", exchange.getResponseHeaders().getFirst("Access-Control-Allow-Origin"));
        assertTrue(exchange.getResponseHeaders().getFirst("Access-Control-Allow-Methods").contains("GET"));
        assertEquals("Content-Type", exchange.getResponseHeaders().getFirst("Access-Control-Allow-Headers"));
    }

    @Test
    @DisplayName("Should handle OPTIONS preflight request with HTTP 204")
    void testHandlePreflightOptions() throws IOException {
        FakeHttpExchange exchange = new FakeHttpExchange("OPTIONS");

        boolean handled = BillServer.handlePreflight(exchange);

        assertTrue(handled);
        assertEquals(204, exchange.responseCode);
        assertEquals(-1, exchange.responseLength);
    }

    @Test
    @DisplayName("Should pass non-OPTIONS request through handlePreflight")
    void testHandlePreflightGet() throws IOException {
        FakeHttpExchange exchange = new FakeHttpExchange("GET");

        boolean handled = BillServer.handlePreflight(exchange);

        assertFalse(handled);
        assertEquals(-1, exchange.responseCode);
    }
}
