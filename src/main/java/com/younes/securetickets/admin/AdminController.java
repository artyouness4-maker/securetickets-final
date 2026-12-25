package com.younes.securetickets.admin;

import com.younes.securetickets.audit.AuditLog;
import com.younes.securetickets.audit.AuditLogRepository;
import com.younes.securetickets.audit.AuditService;
import com.younes.securetickets.auth.AuthController.UserView;
import com.younes.securetickets.common.PageResponse;
import com.younes.securetickets.user.CurrentUser;
import com.younes.securetickets.user.Role;
import com.younes.securetickets.user.UserAccount;
import com.younes.securetickets.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Protege deux fois : par l'URL dans SecurityConfig, et ici par @PreAuthorize (defense en profondeur). */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    public record ChangeRole(@NotNull Role role) {}

    private final UserRepository users;
    private final AuditLogRepository logs;
    private final AuditService audit;
    private final SessionRegistry sessions;

    public AdminController(UserRepository users, AuditLogRepository logs, AuditService audit,
                           SessionRegistry sessions) {
        this.users = users;
        this.logs = logs;
        this.audit = audit;
        this.sessions = sessions;
    }

    @GetMapping("/users")
    public PageResponse<UserView> users(@RequestParam(defaultValue = "0") int page) {
        return PageResponse.of(users.findAll(PageResponse.request(page)), AdminController::view);
    }

    @PatchMapping("/users/{id}/role")
    public UserView changeRole(@PathVariable UUID id, @Valid @RequestBody ChangeRole input,
                               @AuthenticationPrincipal CurrentUser admin) {
        if (id.equals(admin.id())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Vous ne pouvez pas changer votre propre role");
        }
        UserAccount account = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
        account.setRole(input.role());
        UserAccount saved = users.save(account);
        // Le role est garde en session : on ferme les sessions ouvertes, sinon l'ancien role resterait actif
        sessions.getAllSessions(CurrentUser.of(saved), false).forEach(SessionInformation::expireNow);
        audit.record("ROLE_CHANGED", admin.email(), saved.getEmail() + " -> " + input.role());
        return view(saved);
    }

    @GetMapping("/audit")
    public List<AuditLog> audit() {
        return logs.findTop100ByOrderByIdDesc();
    }

    private static UserView view(UserAccount account) {
        return new UserView(account.getId(), account.getEmail(), account.getRole());
    }
}
