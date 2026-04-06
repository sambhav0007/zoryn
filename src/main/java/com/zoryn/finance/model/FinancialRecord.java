package com.zoryn.finance.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

public class FinancialRecord {
    private final String id;
    private double amount;
    private RecordType type;
    private String category;
    private LocalDate date;
    private String description;
    private final Instant createdAt;
    private Instant updatedAt;

    public FinancialRecord(String id, double amount, RecordType type, String category, LocalDate date, String description, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.amount = amount;
        this.type = type;
        this.category = category;
        this.date = date;
        this.description = description;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() {
        return id;
    }

    public double getAmount() {
        return amount;
    }

    public RecordType getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setAmount(double amount) {
        this.amount = amount;
    }

    public void setType(RecordType type) {
        this.type = type;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("amount", amount);
        map.put("type", type.name());
        map.put("category", category);
        map.put("date", date.toString());
        map.put("description", description);
        map.put("createdAt", createdAt.toString());
        map.put("updatedAt", updatedAt.toString());
        return map;
    }
}
