package com.example.authsystem.store;

import com.example.authsystem.exception.ApiException;
import com.example.authsystem.model.UserAccount;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Thread-safe in-memory user repository (requirement: "in-memory data for users").
 * All data is lost on restart; JWTs issued before a restart are therefore rejected because
 * the filter re-checks that the user still exists.
 */
@Component
public class InMemoryUserStore {

    private final Map<String, UserAccount> byUsername = new ConcurrentHashMap<>();
    private final Set<String> emails = ConcurrentHashMap.newKeySet();

    /** Atomically registers a user, enforcing case-insensitive uniqueness of username and email. */
    public synchronized void register(UserAccount user) {
        String usernameKey = key(user.getUsername());
        String emailKey = key(user.getEmail());
        if (byUsername.containsKey(usernameKey)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username is already taken");
        }
        if (emails.contains(emailKey)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email is already registered");
        }
        byUsername.put(usernameKey, user);
        emails.add(emailKey);
    }

    public Optional<UserAccount> findByUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byUsername.get(key(username)));
    }

    private static String key(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
