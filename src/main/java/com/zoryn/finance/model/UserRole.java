package com.zoryn.finance.model;

public enum UserRole {
    VIEWER,
    ANALYST,
    ADMIN;

    public static UserRole fromString(String value) {
        return UserRole.valueOf(value.trim().toUpperCase());
    }
}
