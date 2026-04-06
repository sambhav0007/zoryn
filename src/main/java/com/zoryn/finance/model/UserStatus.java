package com.zoryn.finance.model;

public enum UserStatus {
    ACTIVE,
    INACTIVE;

    public static UserStatus fromString(String value) {
        return UserStatus.valueOf(value.trim().toUpperCase());
    }
}
