package com.zoryn.finance.service;

import com.zoryn.finance.model.FinancialRecord;
import com.zoryn.finance.model.RecordType;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DashboardService {
    private static final Comparator<FinancialRecord> RECENT_FIRST =
        Comparator.comparing(FinancialRecord::getDate).reversed()
            .thenComparing(FinancialRecord::getCreatedAt).reversed();

    private final RecordService recordService;
    private long cachedVersion = Long.MIN_VALUE;
    private Map<String, Object> cachedSummary = Map.of();

    public DashboardService(RecordService recordService) {
        this.recordService = recordService;
    }

    public synchronized Map<String, Object> buildSummary() {
        long currentVersion = recordService.version();
        if (currentVersion == cachedVersion) {
            return cachedSummary;
        }

        List<FinancialRecord> entries = recordService.snapshot();
        double totalIncome = 0.0;
        double totalExpenses = 0.0;
        Map<String, Double> categoryRollup = new LinkedHashMap<>();
        Map<String, Map<String, Double>> periodRollup = new LinkedHashMap<>();
        List<FinancialRecord> recent = new ArrayList<>(entries);

        for (FinancialRecord entry : entries) {
            if (entry.getType() == RecordType.INCOME) {
                totalIncome += entry.getAmount();
            } else {
                totalExpenses += entry.getAmount();
            }

            categoryRollup.merge(entry.getCategory(), entry.getAmount(), Double::sum);

            String bucketKey = YearMonth.from(entry.getDate()).toString();
            Map<String, Double> bucket = periodRollup.computeIfAbsent(bucketKey, ignored -> emptyMonthBucket());
            String amountKey = entry.getType() == RecordType.INCOME ? "income" : "expense";
            bucket.put(amountKey, bucket.get(amountKey) + entry.getAmount());
        }

        recent.sort(RECENT_FIRST);
        if (recent.size() > 5) {
            recent = new ArrayList<>(recent.subList(0, 5));
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalIncome", totalIncome);
        summary.put("totalExpenses", totalExpenses);
        summary.put("netBalance", totalIncome - totalExpenses);
        summary.put("recordCount", entries.size());
        summary.put("categoryTotals", buildCategoryRows(categoryRollup));
        summary.put("monthlyTrends", buildTrendRows(periodRollup));
        summary.put("recentActivity", recentEntries(recent));

        cachedVersion = currentVersion;
        cachedSummary = summary;
        return cachedSummary;
    }

    private Map<String, Double> emptyMonthBucket() {
        Map<String, Double> bucket = new LinkedHashMap<>();
        bucket.put("income", 0.0);
        bucket.put("expense", 0.0);
        return bucket;
    }

    private List<Map<String, Object>> buildCategoryRows(Map<String, Double> categoryRollup) {
        List<Map<String, Object>> rows = new ArrayList<>(categoryRollup.size());
        categoryRollup.entrySet().stream()
            .sorted((left, right) -> Double.compare(right.getValue(), left.getValue()))
            .forEach(entry -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("category", entry.getKey());
                row.put("total", entry.getValue());
                rows.add(row);
            });
        return rows;
    }

    private List<Map<String, Object>> buildTrendRows(Map<String, Map<String, Double>> periodRollup) {
        return periodRollup.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> {
                Map<String, Object> row = new LinkedHashMap<>();
                double income = entry.getValue().get("income");
                double expense = entry.getValue().get("expense");
                row.put("month", entry.getKey());
                row.put("income", income);
                row.put("expense", expense);
                row.put("net", income - expense);
                return row;
            })
            .toList();
    }

    private List<Map<String, Object>> recentEntries(List<FinancialRecord> entries) {
        List<Map<String, Object>> rows = new ArrayList<>(entries.size());
        for (FinancialRecord entry : entries) {
            rows.add(entry.toMap());
        }
        return rows;
    }
}
