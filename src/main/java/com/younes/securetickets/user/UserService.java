package com.younes.securetickets.user;

import com.younes.securetickets.audit.AuditService;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService implements UserDetailsService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserService(UserRepository users, PasswordEncoder encoder, AuditService audit) {
        this.users = users;
        this.encoder = encoder;
        this.audit = audit;
    }

    /** Appele par Spring Security au moment de la connexion. */
    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(normalize(email))
                .map(CurrentUser::of)
                .orElseThrow(() -> new UsernameNotFoundException("Compte inconnu"));
    }

    public UserAccount create(String rawEmail, String password, Role role) {
        String email = normalize(rawEmail);
        // BCrypt ne sait traiter que 72 octets
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe : 12 caracteres minimum, 72 octets maximum");
        }
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est deja utilise");
        }
        UserAccount account = users.save(new UserAccount(email, encoder.encode(password), role));
        audit.record("USER_CREATED", email, role.name());
        return account;
    }

    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
