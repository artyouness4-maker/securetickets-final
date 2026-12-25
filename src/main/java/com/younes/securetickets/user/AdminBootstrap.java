package com.younes.securetickets.user;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Cree le premier administrateur : l'inscription publique ne donne que le role USER. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private final UserRepository users;
    private final UserService userService;
    private final String email;
    private final String password;

    public AdminBootstrap(UserRepository users, UserService userService,
                          @Value("${app.admin.email}") String email,
                          @Value("${app.admin.password}") String password) {
        this.users = users;
        this.userService = userService;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!email.isBlank() && !password.isBlank() && !users.existsByRole(Role.ADMIN)) {
            userService.create(email, password, Role.ADMIN);
        }
    }
}
