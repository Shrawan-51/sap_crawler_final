package projectsap.sap.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import projectsap.sap.bill.model.Bill;

import static org.junit.jupiter.api.Assertions.*;

class SapServiceRegistryTest {

    @Test
    @DisplayName("Should contain all 7 fixed SAP Subscription Billing services")
    void testSevenFixedServicesRegistered() {
        var services = SapServiceRegistry.getAvailableServices();
        assertNotNull(services);
        assertEquals(7, services.size(), "Registry must contain exactly 7 fixed SAP services");
        assertTrue(services.contains(SapServiceRegistry.SERVICE_BILLS));
        assertTrue(services.contains(SapServiceRegistry.SERVICE_SUBSCRIPTIONS));
        assertTrue(services.contains(SapServiceRegistry.SERVICE_PRODUCTS));
        assertTrue(services.contains(SapServiceRegistry.SERVICE_USAGE_RECORDS));
        assertTrue(services.contains(SapServiceRegistry.SERVICE_ALLOWANCES));
        assertTrue(services.contains(SapServiceRegistry.SERVICE_FORECASTS));
        assertTrue(services.contains(SapServiceRegistry.SERVICE_RATE_PLANS));
    }

    @Test
    @DisplayName("Should look up descriptor case-insensitively")
    void testCaseInsensitiveLookup() {
        var lower = SapServiceRegistry.getDescriptor("bills");
        var upper = SapServiceRegistry.getDescriptor("BILLS");
        var mixed = SapServiceRegistry.getDescriptor("BiLLs");

        assertNotNull(lower);
        assertSame(lower, upper);
        assertSame(lower, mixed);
        assertEquals(Bill.class, lower.getPojoClass());
        assertNotNull(lower.getDefaultEndpoint());
    }

    @Test
    @DisplayName("Should resolve service aliases to canonical static service IDs")
    void testAliasesResolve() {
        assertEquals("usage_records", SapServiceRegistry.canonicalize("usagerecords"));
        assertEquals("usage_records", SapServiceRegistry.canonicalize("usage-records"));
        assertEquals("products", SapServiceRegistry.canonicalize("product"));
        assertEquals("forecasts", SapServiceRegistry.canonicalize("forecast"));
        assertEquals("rate_plans", SapServiceRegistry.canonicalize("rate_plan"));
        assertEquals("rate_plans", SapServiceRegistry.canonicalize("rateplans"));

        assertNotNull(SapServiceRegistry.getDescriptor("usagerecords"));
        assertEquals("usage_records", SapServiceRegistry.getDescriptor("usagerecords").getServiceId());
    }

    @Test
    @DisplayName("Should verify hasHardcodedPojo for compiled models")
    void testHasHardcodedPojo() {
        var bills = SapServiceRegistry.getDescriptor("bills");
        assertNotNull(bills);
        assertTrue(bills.hasHardcodedPojo(), "bills must have hardcoded POJO on classpath");

        var subs = SapServiceRegistry.getDescriptor("subscriptions");
        assertNotNull(subs);
        assertTrue(subs.hasHardcodedPojo(), "subscriptions must have hardcoded POJO on classpath");
    }

    @Test
    @DisplayName("Should return null safely for unknown or null service ID")
    void testUnknownServiceReturnsNull() {
        assertNull(SapServiceRegistry.getDescriptor("unknown_service_xyz"));
        assertNull(SapServiceRegistry.getDescriptor(null));
        assertFalse(SapServiceRegistry.isSupportedService("unknown_service_xyz"));
    }
}
