package com.zoryn.finance.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.zoryn.finance.auth.AccessManager;
import com.zoryn.finance.model.User;
import com.zoryn.finance.model.UserRole;
import com.zoryn.finance.service.DashboardService;
import com.zoryn.finance.service.RecordService;
import com.zoryn.finance.service.UserService;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ApiHandler implements HttpHandler {
    private final AccessManager accessManager;
    private final UserService userService;
    private final RecordService recordService;
    private final DashboardService dashboardService;

    public ApiHandler(AccessManager accessManager, UserService userService, RecordService recordService, DashboardService dashboardService) {
        this.accessManager = accessManager;
        this.userService = userService;
        this.recordService = recordService;
        this.dashboardService = dashboardService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            route(exchange);
        } catch (ApiException exception) {
            HttpUtil.sendJson(exchange, exception.getStatusCode(), failure(exception.getMessage()));
        } catch (Exception exception) {
            HttpUtil.sendJson(exchange, 500, failure("Unexpected server error."));
        }
    }

    private void route(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        List<String> path = HttpUtil.pathSegments(exchange.getRequestURI());

        if (isRoot(method, path)) {
            HttpUtil.sendJson(exchange, 200, Map.of(
                "service", "zoryn-ledger-api",
                "status", "ok",
                "timestamp", Instant.now().toString()
            ));
            return;
        }

        if (matches(path, "health") && method.equalsIgnoreCase("GET")) {
            HttpUtil.sendJson(exchange, 200, Map.of("status", "ok", "clock", Instant.now().toString()));
            return;
        }

        User actor = accessManager.requireActor(exchange);

        if (matches(path, "me") && method.equalsIgnoreCase("GET")) {
            ok(exchange, userService.currentUserView(actor));
            return;
        }

        if (matches(path, "users")) {
            handleUsers(exchange, actor, method, path);
            return;
        }

        if (matches(path, "records")) {
            handleRecords(exchange, actor, method, path);
            return;
        }

        if (matches(path, "dashboard", "summary") && method.equalsIgnoreCase("GET")) {
            accessManager.requireAtLeast(actor, UserRole.VIEWER);
            ok(exchange, dashboardService.buildSummary());
            return;
        }

        throw new ApiException(404, "Route not found.");
    }

    private void handleUsers(HttpExchange exchange, User actor, String method, List<String> path) throws IOException {
        accessManager.requireAtLeast(actor, UserRole.ADMIN);

        if (path.size() == 1 && method.equalsIgnoreCase("GET")) {
            ok(exchange, userService.listUsers());
            return;
        }
        if (path.size() == 1 && method.equalsIgnoreCase("POST")) {
            created(exchange, userService.createUser(HttpUtil.readJsonBody(exchange)));
            return;
        }
        if (path.size() == 2 && method.equalsIgnoreCase("GET")) {
            ok(exchange, userService.requireUser(path.get(1)).toMap());
            return;
        }
        if (path.size() == 2 && (method.equalsIgnoreCase("PATCH") || method.equalsIgnoreCase("PUT"))) {
            ok(exchange, userService.updateUser(path.get(1), HttpUtil.readJsonBody(exchange)));
            return;
        }

        throw new ApiException(404, "Route not found.");
    }

    private void handleRecords(HttpExchange exchange, User actor, String method, List<String> path) throws IOException {
        if (path.size() == 1 && method.equalsIgnoreCase("GET")) {
            accessManager.requireAtLeast(actor, UserRole.ANALYST);
            ok(exchange, recordService.listRecords(HttpUtil.queryParams(exchange.getRequestURI())));
            return;
        }
        if (path.size() == 1 && method.equalsIgnoreCase("POST")) {
            accessManager.requireAtLeast(actor, UserRole.ADMIN);
            created(exchange, recordService.createRecord(HttpUtil.readJsonBody(exchange)));
            return;
        }
        if (path.size() == 2 && method.equalsIgnoreCase("GET")) {
            accessManager.requireAtLeast(actor, UserRole.ANALYST);
            ok(exchange, recordService.getRecord(path.get(1)));
            return;
        }
        if (path.size() == 2 && (method.equalsIgnoreCase("PATCH") || method.equalsIgnoreCase("PUT"))) {
            accessManager.requireAtLeast(actor, UserRole.ADMIN);
            ok(exchange, recordService.updateRecord(path.get(1), HttpUtil.readJsonBody(exchange)));
            return;
        }
        if (path.size() == 2 && method.equalsIgnoreCase("DELETE")) {
            accessManager.requireAtLeast(actor, UserRole.ADMIN);
            ok(exchange, recordService.deleteRecord(path.get(1)));
            return;
        }

        throw new ApiException(404, "Route not found.");
    }

    private boolean isRoot(String method, List<String> path) {
        return method.equalsIgnoreCase("GET") && path.isEmpty();
    }

    private boolean matches(List<String> actual, String... expected) {
        if (actual.size() < expected.length) {
            return false;
        }
        for (int index = 0; index < expected.length; index++) {
            if (!actual.get(index).equalsIgnoreCase(expected[index])) {
                return false;
            }
        }
        return true;
    }

    private void ok(HttpExchange exchange, Object data) throws IOException {
        HttpUtil.sendJson(exchange, 200, envelope(data));
    }

    private void created(HttpExchange exchange, Object data) throws IOException {
        HttpUtil.sendJson(exchange, 201, envelope(data));
    }

    private Map<String, Object> envelope(Object data) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("data", data);
        response.put("servedAt", Instant.now().toString());
        return response;
    }

    private Map<String, Object> failure(String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("error", message);
        error.put("servedAt", Instant.now().toString());
        return error;
    }
}
