package projectsap.sap.core.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import projectsap.sap.core.client.SapApiClient;
import projectsap.sap.core.db.DatabaseManager;
import projectsap.sap.common.GenericSapParser;
import projectsap.sap.common.SapAutoServiceManager;
import projectsap.sap.common.SapServiceRegistry;
import projectsap.sap.core.scheduler.SapAutoSyncLoop;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Main Web Server and API gateway for SAP Bill Dashboard.
 * Embeds Sun HttpServer with dynamic port fallback (8080 -> 8085 -> 8081...)
 */
public class BillServer {

    private static final Logger LOGGER = LoggerFactory.getLogger(BillServer.class);

    private static final int[] PREFERRED_PORTS = {8080, 8085, 8081, 8082, 8888};
    private static final String FRONTEND_DIR = resolveFrontendDir();

    public static void main(String[] args) throws Exception {
        System.out.println("=============================================");
        System.out.println("  SAP Subscription Billing Dashboard Server  ");
        System.out.println("=============================================");

        // ── 1. Initialize Database ────────────────────────────────
        System.out.println("[Server] Initializing database connection...");
        if (DatabaseManager.testConnection()) {
            DatabaseManager.initDatabase();
            System.out.println("[Server] Database initialized using: " + DatabaseManager.getDbEngineName());
        } else {
            System.err.println("[Server] ERROR: Database connection failed!");
        }

        // ── 2. Create HTTP Server on first available port ─────────
        HttpServer server = null;
        int activePort = 8080;

        List<Integer> candidatePorts = new ArrayList<>();
        String envPort = System.getenv("PORT");
        if (envPort == null || envPort.trim().isEmpty()) {
            envPort = System.getProperty("server.port");
        }
        if (envPort != null && !envPort.trim().isEmpty()) {
            try {
                candidatePorts.add(Integer.parseInt(envPort.trim()));
            } catch (NumberFormatException ignored) {}
        }
        for (int p : PREFERRED_PORTS) {
            if (!candidatePorts.contains(p)) {
                candidatePorts.add(p);
            }
        }

        for (int port : candidatePorts) {
            try {
                server = HttpServer.create(new InetSocketAddress(port), 0);
                activePort = port;
                break;
            } catch (IOException e) {
                System.out.println("[Server] Port " + port + " is in use, trying next port...");
            }
        }

        if (server == null) {
            server = HttpServer.create(new InetSocketAddress(0), 0);
            activePort = server.getAddress().getPort();
        }

        // ── REST API: Get Bills ────────────────────────────────────
        server.createContext("/api/bills", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String path = exchange.getRequestURI().getPath();

                // Single bill by ID
                if (path.length() > "/api/bills/".length()) {
                    String id = path.substring("/api/bills/".length());
                    String json = DatabaseManager.getBillById(id);
                    if (json != null) {
                        sendJson(exchange, 200, json);
                    } else {
                        sendJson(exchange, 404, "{\"error\":\"Bill not found with ID: " + escapeJson(id) + "\"}");
                    }
                    return;
                }

                // Filtered bill list
                Map<String, String> queryParams = parseQuery(exchange.getRequestURI().getQuery());
                String status = queryParams.get("status");
                String type = queryParams.get("type");
                String currency = queryParams.get("currency");

                String json = DatabaseManager.getAllBills(status, type, currency);
                sendJson(exchange, 200, json);

            } catch (Exception e) {
                LOGGER.error("Error handling /api/bills request: {}", e.getMessage(), e);
                sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── REST API: Statistics ───────────────────────────────────
        server.createContext("/api/stats", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String json = DatabaseManager.getStats();
                sendJson(exchange, 200, json);
            } catch (Exception e) {
                LOGGER.error("Error handling /api/stats request: {}", e.getMessage(), e);
                sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── REST API: Sync from SAP (Apache HttpClient 5) ─────────
        server.createContext("/api/sync", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String path = exchange.getRequestURI().getPath();
                Map<String, String> qParams = parseQuery(exchange.getRequestURI().getQuery());
                String serviceParam = qParams.get("service");

                String serviceName = "bills";
                if (path.length() > "/api/sync/".length()) {
                    serviceName = path.substring("/api/sync/".length()).trim();
                } else if (serviceParam != null && !serviceParam.trim().isEmpty()) {
                    serviceName = serviceParam.trim();
                }

                serviceName = SapServiceRegistry.canonicalize(serviceName);
                var desc = SapServiceRegistry.getDescriptor(serviceName);
                if (desc == null) {
                    sendJson(exchange, 400, "{\"error\":\"Unknown service '" + escapeJson(serviceName) + "'. Only the 7 configured SAP Subscription Billing services are supported.\"}");
                    return;
                }

                int count = syncService(serviceName);

                String tableName = DatabaseManager.resolveTableName(desc.getServiceId());
                sendJson(exchange, 200,
                    "{\"success\":true,\"service\":\"" + escapeJson(desc.getServiceId()) + "\",\"table\":\"" + escapeJson(tableName) + "\",\"hasHardcodedPojo\":" + desc.hasHardcodedPojo() + ",\"message\":\"Successfully processed " + count + " records for " + escapeJson(desc.getDisplayName()) + "\",\"count\":" + count + "}");
            } catch (Exception e) {
                LOGGER.error("Error syncing SAP service: {}", e.getMessage(), e);
                DatabaseManager.logFetchError(e.getMessage());
                sendJson(exchange, 500, "{\"success\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── REST API: Get Stored Data for Any Service ──────────────
        server.createContext("/api/data", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String path = exchange.getRequestURI().getPath();
                String serviceName = "bills";
                if (path.length() > "/api/data/".length()) {
                    serviceName = path.substring("/api/data/".length()).trim();
                } else {
                    Map<String, String> qParams = parseQuery(exchange.getRequestURI().getQuery());
                    if (qParams.containsKey("service")) {
                        serviceName = qParams.get("service").trim();
                    }
                }

                serviceName = SapServiceRegistry.canonicalize(serviceName);
                var desc = SapServiceRegistry.getDescriptor(serviceName);
                if (desc != null && !desc.hasHardcodedPojo()) {
                    LOGGER.info("[Data] POJO missing for '{}'. Triggering auto-creation from: {}", serviceName, desc.getDefaultEndpoint());
                    try {
                        SapAutoServiceManager.ensurePojo(serviceName, desc.getDefaultEndpoint());
                    } catch (Exception e) {
                        LOGGER.warn("[Data] Auto-creation note for '{}': {}", serviceName, e.getMessage());
                    }
                }

                String json = DatabaseManager.getServiceData(serviceName);
                sendJson(exchange, 200, json);
            } catch (Exception e) {
                LOGGER.error("Error handling /api/data request: {}", e.getMessage(), e);
                sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── REST API: Fetch Log History ────────────────────────────
        server.createContext("/api/fetch-log", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String json = DatabaseManager.getFetchLog();
                sendJson(exchange, 200, json);
            } catch (Exception e) {
                LOGGER.error("Error handling /api/fetch-log request: {}", e.getMessage(), e);
                sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── REST API: Registered SAP Services & Auto POJO Registry ─
        server.createContext("/api/services", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String method = exchange.getRequestMethod().toUpperCase();
                String path = exchange.getRequestURI().getPath();

                if ("GET".equals(method)) {
                    List<Map<String, Object>> serviceList = new ArrayList<>();
                    for (SapServiceRegistry.ServiceDescriptor desc : SapServiceRegistry.getAllDescriptors().values()) {
                        Map<String, Object> item = new HashMap<>();
                        item.put("serviceId", desc.getServiceId());
                        item.put("displayName", desc.getDisplayName());
                        item.put("defaultEndpoint", desc.getDefaultEndpoint());
                        item.put("pojoClass", desc.getPojoClassName());
                        item.put("hasHardcodedPojo", desc.hasHardcodedPojo());
                        item.put("description", desc.getDescription());
                        item.put("tableName", DatabaseManager.resolveTableName(desc.getServiceId()));
                        item.put("recordCount", DatabaseManager.getServiceCount(desc.getServiceId()));
                        serviceList.add(item);
                    }
                    sendJson(exchange, 200, GenericSapParser.toJson(serviceList));
                    return;
                }

                if ("POST".equals(method)) {
                    sendJson(exchange, 400, "{\"success\":false,\"error\":\"Adding new services is disabled. Only the 7 predefined SAP services are supported.\"}");
                    return;
                }

                if ("DELETE".equals(method)) {
                    sendJson(exchange, 400, "{\"success\":false,\"error\":\"Deleting predefined services is disabled.\"}");
                    return;
                }

                sendJson(exchange, 405, "{\"error\":\"Method not allowed\"}");
            } catch (Exception e) {
                LOGGER.error("Error handling /api/services request: {}", e.getMessage(), e);
                sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── Legacy Proxy Route ────────────────────────────────────
        server.createContext("/bills", exchange -> {
            addCorsHeaders(exchange);
            if (handlePreflight(exchange)) return;

            try {
                String json = SapApiClient.fetchBillsFromSAP();
                sendJson(exchange, 200, json);
            } catch (Exception e) {
                sendJson(exchange, 500, "{\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            }
        });

        // ── Static Files: Frontend assets ──────────────────────────
        server.createContext("/frontend/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String filePath = path.substring("/frontend/".length());
            serveFile(exchange, filePath);
        });

        // ── Root: Main Dashboard ──────────────────────────────────
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/") || path.equals("/index.html")) {
                serveFile(exchange, "index.html");
            } else {
                serveFile(exchange, path.startsWith("/") ? path.substring(1) : path);
            }
        });

        server.setExecutor(null);
        server.start();

        System.out.println("[Server] Server successfully started!");
        System.out.println("[Server] Dashboard URL : http://localhost:" + activePort);
        System.out.println("[Server] Active Database: " + DatabaseManager.getDbEngineName());
        System.out.println("=============================================");

        // ── 3. POJO Lifecycle: Verify & Auto-Create Missing POJOs on Startup ──
        ensureServicePojosOnStartup();

        // ── 4. Background Auto-Sync Loop ──────────────────────────────────────
        SapAutoSyncLoop.start();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            SapAutoSyncLoop.stop();
        }));
    }

    /**
     * Synchronizes a single SAP service by fetching live API data and persisting it.
     * Shared by both the /api/sync REST endpoint and the background auto-sync worker.
     */
    public static int syncService(String serviceName) throws Exception {
        serviceName = SapServiceRegistry.canonicalize(serviceName);
        var desc = SapServiceRegistry.getDescriptor(serviceName);
        if (desc == null) {
            throw new IllegalArgumentException("Unknown service '" + serviceName + "'. Only the 7 configured SAP Subscription Billing services are supported.");
        }

        String endpoint = desc.getDefaultEndpoint();
        LOGGER.info("[Sync] Processing sync for static service '{}' ({}) from: {}", desc.getServiceId(), desc.getDisplayName(), endpoint);
        String json;
        int count;

        // Flow: if hardcoded POJO exists, skip auto-conversion and use directly; otherwise auto-generate POJOs
        if (desc.hasHardcodedPojo()) {
            LOGGER.info("[Sync] Hardcoded POJO exists for '{}' ({}). Deserializing directly without auto-conversion.",
                    desc.getServiceId(), desc.getPojoClassName());
            if ("bills".equalsIgnoreCase(desc.getServiceId())) {
                json = SapApiClient.fetchBillsFromSAP();
                count = DatabaseManager.saveBills(json);
            } else {
                json = SapApiClient.fetchFromUrl(endpoint);
                Class<?> pojoClass = desc.getPojoClass();
                if (pojoClass != null) {
                    try {
                        GenericSapParser.parseList(json, pojoClass);
                    } catch (Exception parseEx) {
                        LOGGER.warn("[Sync] POJO parsing notice for '{}': {}", desc.getServiceId(), parseEx.getMessage());
                    }
                }
                count = DatabaseManager.saveServiceData(desc.getServiceId(), json);
            }
        } else {
            LOGGER.info("[Sync] Hardcoded POJO does NOT exist for '{}'. Automatically generating POJO from API response...",
                    desc.getServiceId());
            SapAutoServiceManager.setupService(desc.getServiceId(), endpoint);
            count = (int) DatabaseManager.getServiceCount(desc.getServiceId());
        }
        return count;
    }

    private static void ensureServicePojosOnStartup() {
        System.out.println("[Lifecycle] Verifying POJOs for the 7 static SAP services on startup...");
        for (SapServiceRegistry.ServiceDescriptor desc : SapServiceRegistry.getAllDescriptors().values()) {
            if (desc.hasHardcodedPojo()) {
                System.out.println("[Lifecycle]  Service '" + desc.getServiceId() + "' has existing POJO. Skipping auto-creation.");
            } else {
                System.out.println("[Lifecycle]  Service '" + desc.getServiceId() + "' POJO missing. Auto-creating POJO from: " + desc.getDefaultEndpoint());
                try {
                    SapAutoServiceManager.ensurePojo(desc.getServiceId(), desc.getDefaultEndpoint());
                } catch (Exception e) {
                    LOGGER.warn("[Lifecycle] Could not auto-generate POJO for '{}' on startup: {}", desc.getServiceId(), e.getMessage());
                }
            }
        }
    }

    private static void serveFile(HttpExchange exchange, String relativePath) throws IOException {
        File baseDir = new File(FRONTEND_DIR).getCanonicalFile();
        File file = new File(baseDir, relativePath).getCanonicalFile();

        // Path Traversal Security Verification (OWASP / CWE-22)
        if (!file.getPath().startsWith(baseDir.getPath())) {
            LOGGER.warn("Blocked path traversal attempt outside frontend directory: {}", relativePath);
            byte[] bytes = "403 Forbidden".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
            exchange.sendResponseHeaders(403, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            return;
        }

        if (file.exists() && file.isFile()) {
            String contentType = getContentType(relativePath);
            exchange.getResponseHeaders().add("Content-Type", contentType);
            byte[] bytes = Files.readAllBytes(file.toPath());
            if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().close();
                return;
            }
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } else {
            String notFound = "404 File Not Found: " + relativePath;
            exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
            byte[] bytes = notFound.getBytes(StandardCharsets.UTF_8);
            if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(404, bytes.length);
                exchange.getResponseBody().close();
                return;
            }
            exchange.sendResponseHeaders(404, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    static void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS, HEAD");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
    }

    static boolean handlePreflight(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        byte[] response = json.getBytes(StandardCharsets.UTF_8);
        if ("HEAD".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().close();
            return;
        }
        exchange.sendResponseHeaders(status, response.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response);
        }
    }

    static Map<String, String> parseQuery(String query) {
        Map<String, String> params = new HashMap<>();
        if (query == null || query.isEmpty()) return params;
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                try {
                    params.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                               URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
                } catch (Exception e) {
                    params.put(kv[0], kv[1]);
                }
            }
        }
        return params;
    }

    static String getContentType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=UTF-8";
        if (path.endsWith(".css"))  return "text/css; charset=UTF-8";
        if (path.endsWith(".js"))   return "application/javascript; charset=UTF-8";
        if (path.endsWith(".json")) return "application/json; charset=UTF-8";
        if (path.endsWith(".png"))  return "image/png";
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return "image/jpeg";
        if (path.endsWith(".svg"))  return "image/svg+xml";
        if (path.endsWith(".ico"))  return "image/x-icon";
        return "application/octet-stream";
    }

    private static String resolveFrontendDir() {
        String[] candidates = {
            "frontend",
            "../frontend",
            "../../frontend"
        };
        for (String candidate : candidates) {
            File dir = new File(candidate);
            if (dir.exists() && dir.isDirectory()) {
                try {
                    return dir.getCanonicalPath();
                } catch (IOException e) {
                    return dir.getAbsolutePath();
                }
            }
        }
        return "frontend";
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
