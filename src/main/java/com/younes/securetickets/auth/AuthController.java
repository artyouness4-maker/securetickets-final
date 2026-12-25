package com.younes.securetickets.auth;

import com.younes.securetickets.user.CurrentUser;
import com.younes.securetickets.user.Role;
import com.younes.securetickets.user.UserAccount;
import com.younes.securetickets.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inscription et profil. La connexion et la deconnexion sont gerees par Spring Security (SecurityConfig). */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    // Pas de champ "role" ici : un utilisateur ne peut pas se declarer admin a l'inscription
    public record RegisterRequest(@NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Size(min = 12, max = 72) String password) {}

    public record UserView(UUID id, String email, Role role) {}

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserView register(@Valid @RequestBody RegisterRequest request) {
        UserAccount account = userService.create(request.email(), request.password(), Role.USER);
        return new UserView(account.getId(), account.getEmail(), account.getRole());
    }

    @GetMapping("/me")
    public UserView me(@AuthenticationPrincipal CurrentUser user) {
        return new UserView(user.id(), user.email(), user.role());
    }
}
