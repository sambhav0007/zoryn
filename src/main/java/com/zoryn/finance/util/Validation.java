package com.zoryn.finance.util;

import com.zoryn.finance.http.ApiException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Pattern;

public final class Validation {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private Validation() {
    }

    public static String requiredString(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new ApiException(400, key + " is required.");
        }
        return text.trim();
    }

    public static String optionalString(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof String text)) {
            throw new ApiException(400, key + " must be a string.");
        }
        return text.trim();
    }

    public static double requiredPositiveAmount(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (!(value instanceof Number number)) {
            throw new ApiException(400, key + " must be a number.");
        }
        double amount = number.doubleValue();
        if (amount <= 0) {
            throw new ApiException(400, key + " must be greater than zero.");
        }
        return amount;
    }

    public static String requireEmail(String email) {
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new ApiException(400, "email must be a valid email address.");
        }
        return email;
    }

    public static LocalDate requireDate(String value, String key) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new ApiException(400, key + " must use ISO format YYYY-MM-DD.");
        }
    }
}
