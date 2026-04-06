package com.zoryn.finance;

import com.sun.net.httpserver.HttpServer;
import com.zoryn.finance.auth.AccessManager;
import com.zoryn.finance.http.ApiHandler;
import com.zoryn.finance.service.DashboardService;
import com.zoryn.finance.service.RecordService;
import com.zoryn.finance.service.UserService;
import com.zoryn.finance.store.DataStore;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.Executors;

public class App {
    public static void main(String[] args) throws IOException {
        int port = configuredPort();
        Path dataDirectory = configuredDataDirectory();

        DataStore store = new DataStore(dataDirectory);
        UserService userService = new UserService(store);
        RecordService recordService = new RecordService(store);
        DashboardService dashboardService = new DashboardService(recordService);
        AccessManager accessManager = new AccessManager(userService);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new ApiHandler(accessManager, userService, recordService, dashboardService));
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("Ledger API listening on http://localhost:" + port);
        System.out.println("Using data directory: " + dataDirectory.toAbsolutePath());
        System.out.println("Admin header: X-User-Id=usr_admin_seed");
        System.out.println("Analyst header: X-User-Id=usr_analyst_seed");
        System.out.println("Viewer header: X-User-Id=usr_viewer_seed");
    }

    private static int configuredPort() {
        String value = System.getenv().getOrDefault("PORT", "8080");
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return 8080;
        }
    }

    private static Path configuredDataDirectory() {
        String configured = System.getenv("DATA_DIR");
        if (configured == null || configured.isBlank()) {
            return Path.of("data");
        }
        return Path.of(configured);
    }
}
