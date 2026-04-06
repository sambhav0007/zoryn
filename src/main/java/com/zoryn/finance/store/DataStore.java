package com.zoryn.finance.store;

import com.zoryn.finance.http.ApiException;
import com.zoryn.finance.model.FinancialRecord;
import com.zoryn.finance.model.RecordType;
import com.zoryn.finance.model.User;
import com.zoryn.finance.model.UserRole;
import com.zoryn.finance.model.UserStatus;
import com.zoryn.finance.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DataStore {
    private final Path usersPath;
    private final Path recordsPath;

    public DataStore(Path dataDirectory) {
        this.usersPath = dataDirectory.resolve("users.json");
        this.recordsPath = dataDirectory.resolve("records.json");
        ensureStorage(dataDirectory);
    }

    public synchronized List<User> loadUsers() {
        return parseUsers(readJsonArray(usersPath));
    }

    public synchronized List<FinancialRecord> loadRecords() {
        return parseRecords(readJsonArray(recordsPath));
    }

    public synchronized void saveUsers(List<User> users) {
        writeJson(usersPath, users.stream().map(User::toMap).toList());
    }

    public synchronized void saveRecords(List<FinancialRecord> records) {
        writeJson(recordsPath, records.stream().map(FinancialRecord::toMap).toList());
    }

    private void ensureStorage(Path dataDirectory) {
        try {
            Files.createDirectories(dataDirectory);
            if (!Files.exists(usersPath)) {
                Files.writeString(usersPath, "[]", StandardCharsets.UTF_8);
            }
            if (!Files.exists(recordsPath)) {
                Files.writeString(recordsPath, "[]", StandardCharsets.UTF_8);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to initialize data storage.", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readJsonArray(Path path) {
        try {
            String content = Files.readString(path, StandardCharsets.UTF_8);
            Object parsed = Json.parse(content);
            if (!(parsed instanceof List<?> rawList)) {
                throw new IllegalStateException("Expected JSON array in " + path);
            }
            List<Map<String, Object>> rows = new ArrayList<>();
            for (Object item : rawList) {
                if (!(item instanceof Map<?, ?> rawMap)) {
                    throw new IllegalStateException("Expected JSON object entries in " + path);
                }
                rows.add((Map<String, Object>) rawMap);
            }
            return rows;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read " + path, exception);
        }
    }

    private void writeJson(Path path, List<Map<String, Object>> payload) {
        try {
            Files.writeString(path, Json.stringify(payload), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to write " + path, exception);
        }
    }

    private List<User> parseUsers(List<Map<String, Object>> rows) {
        List<User> users = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            users.add(new User(
                requiredString(row, "id"),
                requiredString(row, "name"),
                requiredString(row, "email"),
                UserRole.fromString(requiredString(row, "role")),
                UserStatus.fromString(requiredString(row, "status")),
                Instant.parse(requiredString(row, "createdAt")),
                Instant.parse(requiredString(row, "updatedAt"))
            ));
        }
        return users;
    }

    private List<FinancialRecord> parseRecords(List<Map<String, Object>> rows) {
        List<FinancialRecord> records = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            records.add(new FinancialRecord(
                requiredString(row, "id"),
                requiredNumber(row, "amount"),
                RecordType.fromString(requiredString(row, "type")),
                requiredString(row, "category"),
                LocalDate.parse(requiredString(row, "date")),
                String.valueOf(row.getOrDefault("description", "")),
                Instant.parse(requiredString(row, "createdAt")),
                Instant.parse(requiredString(row, "updatedAt"))
            ));
        }
        return records;
    }

    private String requiredString(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new ApiException(500, "Corrupted storage: missing " + key + ".");
        }
        return text;
    }

    private double requiredNumber(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (!(value instanceof Number number)) {
            throw new ApiException(500, "Corrupted storage: missing " + key + ".");
        }
        return number.doubleValue();
    }
}
