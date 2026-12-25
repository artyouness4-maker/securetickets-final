package com.younes.securetickets.user;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** L'utilisateur connecte, tel que Spring Security le garde en session. */
public record CurrentUser(UUID id, String email, String passwordHash, Role role) implements UserDetails {

    public static CurrentUser of(UserAccount account) {
        return new CurrentUser(account.getId(), account.getEmail(), account.getPasswordHash(), account.getRole());
    }

    /** Agents et administrateurs traitent les tickets de tout le monde. */
    public boolean isStaff() {
        return role == Role.AGENT || role == Role.ADMIN;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // hasRole("ADMIN") cherche l'autorite "ROLE_ADMIN"
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() { return email; }

    @Override
    public String getPassword() { return passwordHash; }

    // Deux sessions du meme compte = le meme utilisateur (sert a fermer toutes ses sessions)
    @Override
    public boolean equals(Object other) {
        return other instanceof CurrentUser user && id.equals(user.id);
    }

    @Override
    public int hashCode() { return id.hashCode(); }

    // Evite que le hash finisse dans les journaux
    @Override
    public String toString() { return "CurrentUser[" + id + ", " + role + "]"; }
}
