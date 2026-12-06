package com.clinic.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.clinic.model.StaffAccount;
import com.clinic.repository.StaffAccountRepository;

/**
 * Tells Spring Security how to find a person by username. Spring Security itself then compares the typed
 * password with the stored BCrypt hash using the PasswordEncoder bean. This class never sees a raw password.
 */
@Service
public class StaffUserDetailsService implements UserDetailsService {

    private final StaffAccountRepository accounts;

    public StaffUserDetailsService(StaffAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        StaffAccount account = accounts.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
        return User.withUsername(account.getUsername())
                .password(account.getPasswordHash())   // the BCrypt hash
                .roles(account.getRole())              // READER or MANAGER -> authority ROLE_READER / ROLE_MANAGER
                .disabled(!account.isActive())
                .build();
    }
}
