package projectsap.sap;

import projectsap.sap.core.server.BillServer;

/**
 * Main application entrypoint delegating to the REST API server.
 */
public class Main {
    public static void main(String[] args) throws Exception {
        BillServer.main(args);
    }
}
