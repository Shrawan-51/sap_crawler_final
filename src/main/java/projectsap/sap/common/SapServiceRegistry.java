package projectsap.sap.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import projectsap.sap.core.db.DatabaseManager;

import java.util.*;

/**
 * Static registry defining the 7 supported SAP Subscription Billing services.
 * Dynamically checks whether hardcoded POJO classes exist at runtime:
 * - If hardcoded POJOs exist on classpath, deserialization uses them directly (no auto-conversion).
 * - If hardcoded POJOs do not exist, auto-generates them from the API response.
 */
public class SapServiceRegistry {

    private static final Logger LOGGER = LoggerFactory.getLogger(SapServiceRegistry.class);

    public static class ServiceDescriptor {
        private final String serviceId;
        private final String displayName;
        private final String defaultEndpoint;
        private final String pojoClassName;
        private final String description;

        public ServiceDescriptor(String serviceId, String displayName, String defaultEndpoint, String pojoClassName, String description) {
            this.serviceId = serviceId;
            this.displayName = displayName;
            this.defaultEndpoint = defaultEndpoint;
            this.pojoClassName = pojoClassName;
            this.description = description;
        }

        public String getServiceId() {
            return serviceId;
        }

        public String getDisplayName() {
            return displayName;
        }

        /**
         * Resolves the API endpoint, allowing user override via environment variable or .env
         * (e.g. SAP_BILLS_URL, SAP_SUBSCRIPTIONS_URL, SAP_PRODUCTS_URL, etc.).
         */
        public String getDefaultEndpoint() {
            String envKey = "SAP_" + serviceId.toUpperCase().replace("-", "_") + "_URL";
            String propKey = "sap." + serviceId.toLowerCase().replace("_", "") + ".url";
            return DatabaseManager.getSetting(propKey, envKey, defaultEndpoint);
        }

        public String getPojoClassName() {
            return pojoClassName;
        }

        public String getDescription() {
            return description;
        }

        /**
         * Checks whether the hardcoded/compiled POJO class exists on the classpath or on disk in src/main/java.
         */
        public boolean hasHardcodedPojo() {
            try {
                Class.forName(pojoClassName);
                return true;
            } catch (ClassNotFoundException e) {
                String sourceFile = "src/main/java/" + pojoClassName.replace('.', '/') + ".java";
                if (new java.io.File(sourceFile).exists()) return true;

                // Also check service model directory for any generated .java files
                String[] candidates = {
                    serviceId.toLowerCase().replace("-", "_"),
                    serviceId.toLowerCase().replace("_", ""),
                    serviceId.endsWith("s") ? serviceId.substring(0, serviceId.length() - 1).toLowerCase() : serviceId.toLowerCase()
                };
                for (String c : candidates) {
                    java.io.File dir = new java.io.File("src/main/java/projectsap/sap/" + c + "/model");
                    if (dir.exists() && dir.isDirectory()) {
                        java.io.File[] files = dir.listFiles((d, name) -> name.endsWith(".java"));
                        if (files != null && files.length > 0) return true;
                    }
                }
                return false;
            }
        }

        /**
         * Returns the resolved POJO Class if present, or null.
         */
        public Class<?> getPojoClass() {
            try {
                return Class.forName(pojoClassName);
            } catch (ClassNotFoundException e) {
                // Dynamically resolve matching generated POJO class candidates
                String pascal = toPascalCase(serviceId);
                String[] candidates = {
                    "projectsap.sap." + serviceId.toLowerCase() + ".model." + pascal,
                    "projectsap.sap." + serviceId.toLowerCase().replace("-", "_") + ".model." + pascal,
                    "projectsap.sap." + serviceId.toLowerCase().replace("_", "") + ".model." + pascal,
                    "projectsap.sap." + (serviceId.endsWith("s") ? serviceId.substring(0, serviceId.length() - 1) : serviceId) + ".model." + pascal
                };
                for (String c : candidates) {
                    try {
                        return Class.forName(c);
                    } catch (ClassNotFoundException ignored) {}
                }
                return null;
            }
        }

        private static String toPascalCase(String s) {
            if (s == null || s.isEmpty()) return "";
            StringBuilder sb = new StringBuilder();
            boolean capitalizeNext = true;
            for (char ch : s.toCharArray()) {
                if (ch == '_' || ch == '-') {
                    capitalizeNext = true;
                } else if (capitalizeNext) {
                    sb.append(Character.toUpperCase(ch));
                    capitalizeNext = false;
                } else {
                    sb.append(ch);
                }
            }
            return sb.toString();
        }
    }

    // ── The 7 Fixed SAP Subscription Billing Services ────────────────────────
    public static final String SERVICE_BILLS = "bills";
    public static final String SERVICE_SUBSCRIPTIONS = "subscriptions";
    public static final String SERVICE_PRODUCTS = "products";
    public static final String SERVICE_USAGE_RECORDS = "usage_records";
    public static final String SERVICE_ALLOWANCES = "allowances";
    public static final String SERVICE_FORECASTS = "forecasts";
    public static final String SERVICE_RATE_PLANS = "rate_plans";

    private static final Map<String, ServiceDescriptor> STATIC_SERVICES = new LinkedHashMap<>();
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        registerStatic(new ServiceDescriptor(
                SERVICE_BILLS,
                "SAP Subscription Billing - Bills",
                "https://sandbox.api.sap.com/subscriptionbilling/api/bill/v2/bills?pageNumber=1&pageSize=40&$count=true",
                "projectsap.sap.bill.model.Bill",
                "Retrieves customer bills and invoice items from SAP Subscription Billing API"
        ));
        registerStatic(new ServiceDescriptor(
                SERVICE_SUBSCRIPTIONS,
                "SAP Subscription Billing - Subscriptions",
                "https://sandbox.api.sap.com/subscriptionbilling/api/subscription/v1/subscriptions",
                "projectsap.sap.subscription.model.Subscription",
                "Customer subscription lifecycle contracts"
        ));
        registerStatic(new ServiceDescriptor(
                SERVICE_PRODUCTS,
                "SAP Subscription Billing - Products",
                "https://sandbox.api.sap.com/subscriptionbilling/api/product-service/v1/products?pageSize=100&pageNumber=0",
                "projectsap.sap.product.model.Product",
                "Product master catalog, pricing schemes, and commercialization terms"
        ));
        registerStatic(new ServiceDescriptor(
                SERVICE_USAGE_RECORDS,
                "SAP Subscription Billing - Usage Records",
                "https://sandbox.api.sap.com/subscriptionbilling/api/usage-record/v1/usage-records?paging=OFFSET",
                "projectsap.sap.usagerecords.model.Usagerecords",
                "Usage records and metering telemetry"
        ));
        registerStatic(new ServiceDescriptor(
                SERVICE_ALLOWANCES,
                "SAP Subscription Billing - Allowances",
                "https://sandbox.api.sap.com/subscriptionbilling/api/allowance-template/v1/allowance-templates?%24count=true&pageSize=10",
                "projectsap.sap.allowances.model.Allowances",
                "Allowance template configurations"
        ));
        registerStatic(new ServiceDescriptor(
                SERVICE_FORECASTS,
                "SAP Subscription Billing - Forecasts",
                "https://sandbox.api.sap.com/subscriptionbilling/api/billing-forecast/v1/forecasts/7CBB3447-2532-4BD9-B0B8-9F4D41CEBE9B",
                "projectsap.sap.forecast.model.Forecast",
                "Billing forecast and revenue horizon data"
        ));
        registerStatic(new ServiceDescriptor(
                SERVICE_RATE_PLANS,
                "SAP Subscription Billing - Rate Plans",
                "https://sandbox.api.sap.com/subscriptionbilling/api/rate-plan/v2/rate-plans?%24count=true&pageSize=16&pageNumber=1",
                "projectsap.sap.rate_plan.model.RatePlan",
                "Rate plans, pricing models, and rating charge rules"
        ));

        // Aliases for user convenience and backwards compatibility
        ALIASES.put("bill", SERVICE_BILLS);
        ALIASES.put("subscription", SERVICE_SUBSCRIPTIONS);
        ALIASES.put("product", SERVICE_PRODUCTS);
        ALIASES.put("usagerecords", SERVICE_USAGE_RECORDS);
        ALIASES.put("usage-records", SERVICE_USAGE_RECORDS);
        ALIASES.put("allowance", SERVICE_ALLOWANCES);
        ALIASES.put("forecast", SERVICE_FORECASTS);
        ALIASES.put("rate_plan", SERVICE_RATE_PLANS);
        ALIASES.put("rate-plans", SERVICE_RATE_PLANS);
        ALIASES.put("rateplans", SERVICE_RATE_PLANS);
    }

    private static void registerStatic(ServiceDescriptor desc) {
        STATIC_SERVICES.put(desc.getServiceId().toLowerCase(), desc);
    }

    /**
     * Resolves an alias or service identifier to its canonical service ID.
     */
    public static String canonicalize(String serviceId) {
        if (serviceId == null) return null;
        String s = serviceId.trim().toLowerCase();
        if (STATIC_SERVICES.containsKey(s)) return s;
        if (ALIASES.containsKey(s)) return ALIASES.get(s);
        return s;
    }

    /**
     * Checks if a service ID is one of the 7 supported static services.
     */
    public static boolean isSupportedService(String serviceId) {
        return STATIC_SERVICES.containsKey(canonicalize(serviceId));
    }

    /**
     * Retrieves the descriptor for a service ID.
     */
    public static ServiceDescriptor getDescriptor(String serviceId) {
        String key = canonicalize(serviceId);
        return key != null ? STATIC_SERVICES.get(key) : null;
    }

    /**
     * Returns all 7 supported service identifiers.
     */
    public static Set<String> getAvailableServices() {
        return Collections.unmodifiableSet(STATIC_SERVICES.keySet());
    }

    /**
     * Returns all 7 static service descriptors.
     */
    public static Map<String, ServiceDescriptor> getAllDescriptors() {
        return Collections.unmodifiableMap(STATIC_SERVICES);
    }
}
