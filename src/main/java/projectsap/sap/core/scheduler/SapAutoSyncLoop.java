package projectsap.sap.core.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import projectsap.sap.common.SapServiceRegistry;
import projectsap.sap.core.db.DatabaseManager;
import projectsap.sap.core.server.BillServer;

/**
 * Background auto-synchronization worker using a continuous loop.
 * Periodically crawls SAP APIs to fetch updated data and persist it into the database.
 */
public class SapAutoSyncLoop {

    private static final Logger LOGGER = LoggerFactory.getLogger(SapAutoSyncLoop.class);

    private static volatile boolean running = false;
    private static Thread workerThread = null;

    // Default configuration: 5 minutes (300 seconds) interval, 20 seconds initial delay
    private static final long DEFAULT_INTERVAL_SECONDS = 300;
    private static final long DEFAULT_INITIAL_DELAY_SECONDS = 20;

    /**
     * Starts the auto-sync daemon thread.
     */
    public static synchronized void start() {
        if (running) {
            LOGGER.info("[AutoSyncLoop] Loop is already running.");
            return;
        }

        String enabledVal = DatabaseManager.getSetting("auto.sync.enabled", "AUTO_SYNC_ENABLED", "true");
        boolean enabled = "true".equalsIgnoreCase(enabledVal) || "1".equals(enabledVal) || "yes".equalsIgnoreCase(enabledVal);

        if (!enabled) {
            LOGGER.info("[AutoSyncLoop] Auto-sync loop is disabled (AUTO_SYNC_ENABLED=false).");
            return;
        }

        String intervalVal = DatabaseManager.getSetting("auto.sync.interval.seconds", "AUTO_SYNC_INTERVAL_SECONDS", String.valueOf(DEFAULT_INTERVAL_SECONDS));
        long intervalSeconds = parseLongOrDefault(intervalVal, DEFAULT_INTERVAL_SECONDS);

        String delayVal = DatabaseManager.getSetting("auto.sync.initial.delay.seconds", "AUTO_SYNC_INITIAL_DELAY_SECONDS", String.valueOf(DEFAULT_INITIAL_DELAY_SECONDS));
        long initialDelaySeconds = parseLongOrDefault(delayVal, DEFAULT_INITIAL_DELAY_SECONDS);

        running = true;

        workerThread = new Thread(() -> {
            LOGGER.info("[AutoSyncLoop] Worker started. Initial delay: {}s, Repeat interval: {}s",
                    initialDelaySeconds, intervalSeconds);

            // Initial delay before the first synchronization cycle
            try {
                Thread.sleep(initialDelaySeconds * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                LOGGER.info("[AutoSyncLoop] Worker interrupted during initial delay. Terminating.");
                return;
            }

            // Continuous while(true) loop
            while (running) {
                try {
                    LOGGER.info("[AutoSyncLoop] >>> Starting periodic SAP synchronization cycle...");
                    long cycleStart = System.currentTimeMillis();
                    int totalRecords = 0;

                    for (SapServiceRegistry.ServiceDescriptor desc : SapServiceRegistry.getAllDescriptors().values()) {
                        String serviceId = desc.getServiceId();
                        try {
                            LOGGER.info("[AutoSyncLoop] Syncing service '{}' ({})...", serviceId, desc.getDisplayName());
                            int count = BillServer.syncService(serviceId);
                            totalRecords += count;
                            LOGGER.info("[AutoSyncLoop] Service '{}' updated successfully: {} records.", serviceId, count);
                        } catch (Exception ex) {
                            String errMsg = ex.getMessage() != null ? ex.getMessage() : ex.toString();
                            LOGGER.error("[AutoSyncLoop] Failed to sync service '{}': {}", serviceId, errMsg);
                        }
                    }

                    long cycleDuration = System.currentTimeMillis() - cycleStart;
                    LOGGER.info("[AutoSyncLoop] <<< Cycle completed in {} ms. Total records processed: {}. Next cycle in {} seconds.",
                            cycleDuration, totalRecords, intervalSeconds);

                } catch (Throwable t) {
                    LOGGER.error("[AutoSyncLoop] Unexpected error in sync cycle: {}", t.getMessage(), t);
                }

                // Sleep before next cycle
                try {
                    Thread.sleep(intervalSeconds * 1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    LOGGER.info("[AutoSyncLoop] Worker interrupted. Exiting loop.");
                    break;
                }
            }
        }, "sap-auto-sync-worker");

        workerThread.setDaemon(true);
        workerThread.start();
        LOGGER.info("[AutoSyncLoop] Daemon thread started successfully.");
    }

    /**
     * Gracefully stops the auto-sync loop.
     */
    public static synchronized void stop() {
        if (!running) return;
        running = false;
        if (workerThread != null) {
            workerThread.interrupt();
            workerThread = null;
        }
        LOGGER.info("[AutoSyncLoop] Background loop stopped.");
    }

    public static boolean isRunning() {
        return running;
    }

    private static long parseLongOrDefault(String str, long defaultVal) {
        if (str == null || str.trim().isEmpty()) return defaultVal;
        try {
            return Long.parseLong(str.trim());
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }
}
