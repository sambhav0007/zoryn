package com.zoryn.finance.service;

import com.zoryn.finance.http.ApiException;
import com.zoryn.finance.model.User;
import com.zoryn.finance.model.UserRole;
import com.zoryn.finance.model.UserStatus;
import com.zoryn.finance.store.DataStore;
import com.zoryn.finance.util.Ids;
import com.zoryn.finance.util.Validation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class UserService {
    private static final Comparator<User> BY_CREATED_AT = Comparator.comparing(User::getCreatedAt);

    private final DataStore dataStore;
    private final List<User> directory;
    private final Map<String, User> usersById;
    private final Map<String, String> userIdByEmail;

    public UserService(DataStore dataStore) {
        this.dataStore = dataStore;
        this.directory = new ArrayList<>(dataStore.loadUsers());
        this.usersById = new HashMap<>();
        this.userIdByEmail = new HashMap<>();
        rebuildIndexes();
        seedDefaultsIfNeeded();
    }

    public synchronized List<Map<String, Object>> listUsers() {
        List<User> ordered = new ArrayList<>(directory);
        ordered.sort(BY_CREATED_AT);

        List<Map<String, Object>> rows = new ArrayList<>(ordered.size());
        for (User user : ordered) {
            rows.add(user.toMap());
        }
        return rows;
    }

    public synchronized User requireUser(String userId) {
        User user = usersById.get(userId);
        if (user == null) {
            throw new ApiException(404, "User not found.");
        }
        return user;
    }

    public synchronized Map<String, Object> createUser(Map<String, Object> payload) {
        String name = Validation.requiredString(payload, "name");
        String email = normalizeEmail(Validation.requiredString(payload, "email"));
        UserRole role = parseRole(Validation.requiredString(payload, "role"));
        UserStatus status = payload.containsKey("status")
            ? parseStatus(Validation.requiredString(payload, "status"))
            : UserStatus.ACTIVE;

        assertUniqueEmail(email, null);
        Instant now = Instant.now();
        User newUser = new User(Ids.newId("usr"), name, email, role, status, now, now);
        directory.add(newUser);
        indexUser(newUser);
        flush();
        return newUser.toMap();
    }

    public synchronized Map<String, Object> updateUser(String userId, Map<String, Object> payload) {
        User existing = requireUser(userId);
        String previousEmailKey = existing.getEmail().toLowerCase();

        if (payload.containsKey("name")) {
            existing.setName(Validation.requiredString(payload, "name"));
        }
        if (payload.containsKey("email")) {
            String email = normalizeEmail(Validation.requiredString(payload, "email"));
            assertUniqueEmail(email, existing.getId());
            existing.setEmail(email);
        }
        if (payload.containsKey("role")) {
            existing.setRole(parseRole(Validation.requiredString(payload, "role")));
        }
        if (payload.containsKey("status")) {
            existing.setStatus(parseStatus(Validation.requiredString(payload, "status")));
        }

        existing.setUpdatedAt(Instant.now());
        userIdByEmail.remove(previousEmailKey);
        indexUser(existing);
        flush();
        return existing.toMap();
    }

    public synchronized Optional<User> findActiveUserById(String userId) {
        User user = usersById.get(userId);
        if (user == null || user.getStatus() != UserStatus.ACTIVE) {
            return Optional.empty();
        }
        return Optional.of(user);
    }

    public synchronized Map<String, Object> currentUserView(User actor) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", actor.getId());
        view.put("name", actor.getName());
        view.put("email", actor.getEmail());
        view.put("role", actor.getRole().name());
        view.put("status", actor.getStatus().name());
        return view;
    }

    private String normalizeEmail(String rawEmail) {
        return Validation.requireEmail(rawEmail.trim().toLowerCase());
    }

    private void assertUniqueEmail(String email, String currentUserId) {
        String existingId = userIdByEmail.get(email);
        if (existingId != null && (currentUserId == null || !existingId.equals(currentUserId))) {
            throw new ApiException(409, "Another user already uses that email address.");
        }
    }

    private UserRole parseRole(String rawRole) {
        try {
            return UserRole.fromString(rawRole);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(400, "role must be VIEWER, ANALYST, or ADMIN.");
        }
    }

    private UserStatus parseStatus(String rawStatus) {
        try {
            return UserStatus.fromString(rawStatus);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(400, "status must be ACTIVE or INACTIVE.");
        }
    }

    private void seedDefaultsIfNeeded() {
        if (!directory.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        User admin = new User("usr_admin_seed", "Aarav Patel", "admin@zoryn.local", UserRole.ADMIN, UserStatus.ACTIVE, now, now);
        User analyst = new User("usr_analyst_seed", "Meera Iyer", "analyst@zoryn.local", UserRole.ANALYST, UserStatus.ACTIVE, now, now);
        User viewer = new User("usr_viewer_seed", "Rohan Sen", "viewer@zoryn.local", UserRole.VIEWER, UserStatus.ACTIVE, now, now);
        directory.add(admin);
        directory.add(analyst);
        directory.add(viewer);
        indexUser(admin);
        indexUser(analyst);
        indexUser(viewer);
        flush();
    }

    private void rebuildIndexes() {
        usersById.clear();
        userIdByEmail.clear();
        for (User user : directory) {
            indexUser(user);
        }
    }

    private void indexUser(User user) {
        usersById.put(user.getId(), user);
        userIdByEmail.put(user.getEmail().toLowerCase(), user.getId());
    }

    private void flush() {
        dataStore.saveUsers(directory);
    }
}
