package com.younes.securetickets.auth;

import com.younes.securetickets.user.UserService;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Freine la force brute. Deux compteurs sur 15 minutes :
 * - 5 echecs pour un meme compte depuis une meme IP ;
 * - 30 echecs pour une meme IP, tous comptes confondus.
 * Bloquer le compte pour tout le monde permettrait a un attaquant d'empecher la victime de se connecter.
 */
@Service
public class LoginAttemptService {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_PER_ACCOUNT = 5;
    private static final int MAX_PER_IP = 30;
    private static final int CLEANUP_SIZE = 10_000;

    private record Attempts(int count, Instant start) {
        boolean expired() { return start.plus(WINDOW).isBefore(Instant.now()); }
    }

    private final Map<String, Attempts> failures = new ConcurrentHashMap<>();

    public boolean isBlocked(String email, String ip) {
        return count(accountKey(email, ip)) >= MAX_PER_ACCOUNT || count(ip) >= MAX_PER_IP;
    }

    public void recordFailure(String email, String ip) {
        if (failures.size() > CLEANUP_SIZE) {
            failures.values().removeIf(Attempts::expired);
        }
        increment(accountKey(email, ip));
        increment(ip);
    }

    public void recordSuccess(String email, String ip) {
        failures.remove(accountKey(email, ip));
    }

    private void increment(String key) {
        failures.compute(key, (k, old) -> old == null || old.expired()
                ? new Attempts(1, Instant.now())
                : new Attempts(old.count() + 1, old.start()));
    }

    private int count(String key) {
        Attempts attempts = failures.get(key);
        return attempts == null || attempts.expired() ? 0 : attempts.count();
    }

    private static String accountKey(String email, String ip) {
        return ip + "|" + UserService.normalize(email);
    }
}
