package com.syntheticexchange.security;

import com.syntheticexchange.domain.AppUserEntity;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.PatientEntity;
import com.syntheticexchange.repository.AppUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private static final String INVALID_CREDENTIALS = "Invalid credentials";

    private final AppUserRepository appUserRepository;

    public DatabaseUserDetailsService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        AppUserEntity user = appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException(INVALID_CREDENTIALS));
        return toPrincipal(user, true);
    }

    @Transactional(readOnly = true)
    public UserPrincipal loadById(String userId) throws UsernameNotFoundException {
        AppUserEntity user = appUserRepository.findById(userId)
                .orElseThrow(() -> new UsernameNotFoundException(INVALID_CREDENTIALS));
        return toPrincipal(user, false);
    }

    private static UserPrincipal toPrincipal(AppUserEntity user, boolean includePassword) {
        OrganizationEntity organization = user.getOrganization();
        PatientEntity patient = user.getPatient();

        String organizationId = organization == null ? null : organization.getId();
        String organizationName = organization == null ? null : organization.getName();
        String patientId = patient == null ? null : patient.getId();

        boolean roleAssignmentValid = switch (user.getRole()) {
            case FACILITY_USER -> organization != null && organization.isActive();
            case PATIENT -> patient != null;
            case SYSTEM_AUDITOR -> organization == null && patient == null;
        };

        return new UserPrincipal(
                user.getId(),
                user.getEmail(),
                includePassword ? user.getPasswordHash() : null,
                user.getDisplayName(),
                user.getRole(),
                organizationId,
                organizationName,
                patientId,
                user.isEnabled() && roleAssignmentValid
        );
    }
}
