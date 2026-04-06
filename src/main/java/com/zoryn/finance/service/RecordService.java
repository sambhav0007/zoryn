package com.zoryn.finance.service;

import com.zoryn.finance.http.ApiException;
import com.zoryn.finance.model.FinancialRecord;
import com.zoryn.finance.model.RecordType;
import com.zoryn.finance.store.DataStore;
import com.zoryn.finance.util.Ids;
import com.zoryn.finance.util.Validation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RecordService {
    private static final Comparator<FinancialRecord> RECENT_FIRST =
        Comparator.comparing(FinancialRecord::getDate).reversed()
            .thenComparing(FinancialRecord::getCreatedAt).reversed();

    private final DataStore dataStore;
    private final List<FinancialRecord> ledger;
    private final Map<String, FinancialRecord> recordsById;
    private long version;

    public RecordService(DataStore dataStore) {
        this.dataStore = dataStore;
        this.ledger = new ArrayList<>(dataStore.loadRecords());
        this.recordsById = new HashMap<>();
        rebuildIndexes();
        seedDefaultsIfNeeded();
    }

    public synchronized List<Map<String, Object>> listRecords(Map<String, String> query) {
        LocalDate from = parseDateFilter(query.get("dateFrom"), "dateFrom");
        LocalDate to = parseDateFilter(query.get("dateTo"), "dateTo");
        String category = query.getOrDefault("category", "").trim();
        String type = query.getOrDefault("type", "").trim();
        boolean hasCategory = !category.isBlank();
        boolean hasType = !type.isBlank();

        List<FinancialRecord> filtered = new ArrayList<>();
        for (FinancialRecord entry : ledger) {
            if (from != null && entry.getDate().isBefore(from)) {
                continue;
            }
            if (to != null && entry.getDate().isAfter(to)) {
                continue;
            }
            if (hasCategory && !entry.getCategory().equalsIgnoreCase(category)) {
                continue;
            }
            if (hasType && !entry.getType().name().equalsIgnoreCase(type)) {
                continue;
            }
            filtered.add(entry);
        }

        filtered.sort(RECENT_FIRST);
        List<Map<String, Object>> rows = new ArrayList<>(filtered.size());
        for (FinancialRecord record : filtered) {
            rows.add(record.toMap());
        }
        return rows;
    }

    public synchronized Map<String, Object> getRecord(String recordId) {
        return requireRecord(recordId).toMap();
    }

    public synchronized Map<String, Object> createRecord(Map<String, Object> payload) {
        double amount = Validation.requiredPositiveAmount(payload, "amount");
        RecordType type = parseType(Validation.requiredString(payload, "type"));
        String category = Validation.requiredString(payload, "category");
        LocalDate date = Validation.requireDate(Validation.requiredString(payload, "date"), "date");
        String description = Validation.optionalString(payload, "description", "");
        Instant now = Instant.now();

        FinancialRecord created = new FinancialRecord(Ids.newId("rec"), amount, type, category, date, description, now, now);
        ledger.add(created);
        recordsById.put(created.getId(), created);
        markChanged();
        return created.toMap();
    }

    public synchronized Map<String, Object> updateRecord(String recordId, Map<String, Object> payload) {
        FinancialRecord existing = requireRecord(recordId);

        if (payload.containsKey("amount")) {
            existing.setAmount(Validation.requiredPositiveAmount(payload, "amount"));
        }
        if (payload.containsKey("type")) {
            existing.setType(parseType(Validation.requiredString(payload, "type")));
        }
        if (payload.containsKey("category")) {
            existing.setCategory(Validation.requiredString(payload, "category"));
        }
        if (payload.containsKey("date")) {
            existing.setDate(Validation.requireDate(Validation.requiredString(payload, "date"), "date"));
        }
        if (payload.containsKey("description")) {
            existing.setDescription(Validation.optionalString(payload, "description", ""));
        }

        existing.setUpdatedAt(Instant.now());
        markChanged();
        return existing.toMap();
    }

    public synchronized Map<String, Object> deleteRecord(String recordId) {
        FinancialRecord existing = requireRecord(recordId);
        ledger.remove(existing);
        recordsById.remove(recordId);
        markChanged();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", true);
        result.put("id", recordId);
        return result;
    }

    public synchronized List<FinancialRecord> snapshot() {
        return List.copyOf(ledger);
    }

    public synchronized long version() {
        return version;
    }

    private FinancialRecord requireRecord(String recordId) {
        FinancialRecord record = recordsById.get(recordId);
        if (record == null) {
            throw new ApiException(404, "Financial record not found.");
        }
        return record;
    }

    private RecordType parseType(String rawType) {
        try {
            return RecordType.fromString(rawType);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(400, "type must be INCOME or EXPENSE.");
        }
    }

    private LocalDate parseDateFilter(String rawValue, String field) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        return Validation.requireDate(rawValue, field);
    }

    private void seedDefaultsIfNeeded() {
        if (!ledger.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        addSeed(new FinancialRecord("rec_seed_salary", 7200.0, RecordType.INCOME, "Salary", LocalDate.now().minusDays(24), "Primary payroll", now, now));
        addSeed(new FinancialRecord("rec_seed_rent", 2100.0, RecordType.EXPENSE, "Housing", LocalDate.now().minusDays(19), "Office rent", now, now));
        addSeed(new FinancialRecord("rec_seed_marketing", 650.0, RecordType.EXPENSE, "Marketing", LocalDate.now().minusDays(9), "Campaign spend", now, now));
        addSeed(new FinancialRecord("rec_seed_services", 1800.0, RecordType.INCOME, "Services", LocalDate.now().minusDays(3), "Retainer payout", now, now));
        flush();
    }

    private void addSeed(FinancialRecord record) {
        ledger.add(record);
        recordsById.put(record.getId(), record);
    }

    private void rebuildIndexes() {
        recordsById.clear();
        for (FinancialRecord record : ledger) {
            recordsById.put(record.getId(), record);
        }
        version = 0L;
    }

    private void markChanged() {
        version++;
        flush();
    }

    private void flush() {
        dataStore.saveRecords(ledger);
    }
}
