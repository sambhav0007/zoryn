package com.zoryn.finance.model;

public enum RecordType {
    INCOME,
    EXPENSE;

    public static RecordType fromString(String value) {
        return RecordType.valueOf(value.trim().toUpperCase());
    }
}
