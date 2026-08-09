package com.syntheticexchange.security;

import com.syntheticexchange.domain.UserRole;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Immutable identity and authorization attributes loaded from the database.
 * The password hash is retained only long enough for password authentication
 * and is erased by Spring Security afterwards.
 */
public final class UserPrincipal implements UserDetails, CredentialsContainer {
    private final String id;
    private final String email;
    private final String displayName;
    private final UserRole role;
    private final String organizationId;
    private final String organizationName;
    private final String patientId;
    private final boolean enabled;
    private final List<GrantedAuthority> authorities;
    private String passwordHash;

    public UserPrincipal(
            String id,
            String email,
            String passwordHash,
            String displayName,
            UserRole role,
            String organizationId,
            String organizationName,
            String patientId,
            boolean enabled
    ) {
        this.id = Objects.requireNonNull(id, "id");
        this.email = Objects.requireNonNull(email, "email");
        this.passwordHash = passwordHash;
        this.displayName = Objects.requireNonNull(displayName, "displayName");
        this.role = Objects.requireNonNull(role, "role");
        this.organizationId = organizationId;
        this.organizationName = organizationName;
        this.patientId = patientId;
        this.enabled = enabled;
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    public String id() {
        return id;
    }

    public String email() {
        return email;
    }

    public String displayName() {
        return displayName;
    }

    public UserRole role() {
        return role;
    }

    public String organizationId() {
        return organizationId;
    }

    public String organizationName() {
        return organizationName;
    }

    public String patientId() {
        return patientId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}
