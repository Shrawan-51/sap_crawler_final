package projectsap.sap.core.scheduler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SapAutoSyncLoopTest {

    @AfterEach
    void tearDown() {
        SapAutoSyncLoop.stop();
    }

    @Test
    @DisplayName("Should start and report running status")
    void testStartAndStop() {
        assertFalse(SapAutoSyncLoop.isRunning(), "Should not be running initially");

        SapAutoSyncLoop.start();
        assertTrue(SapAutoSyncLoop.isRunning(), "Should be running after start()");

        SapAutoSyncLoop.stop();
        assertFalse(SapAutoSyncLoop.isRunning(), "Should not be running after stop()");
    }

    @Test
    @DisplayName("Multiple start() calls should be idempotent and not fail")
    void testMultipleStarts() {
        SapAutoSyncLoop.start();
        assertTrue(SapAutoSyncLoop.isRunning());

        // Calling start() again should be a no-op
        assertDoesNotThrow(SapAutoSyncLoop::start);
        assertTrue(SapAutoSyncLoop.isRunning());

        SapAutoSyncLoop.stop();
        assertFalse(SapAutoSyncLoop.isRunning());
    }
}
