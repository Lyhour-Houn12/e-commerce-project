package com.ecommerce.project.util;

import com.ecommerce.project.entity.User;
import com.ecommerce.project.entity.enumerated.Permission;
import com.ecommerce.project.entity.enumerated.RoleApp;
import com.ecommerce.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AuthUtil {
    private final UserRepository userRepository;

    public String loggedInEmail() {
        return loggedUser().getEmail();
    }

    public Long loggedInUserId() {
        return loggedUser().getUserId();
    }

    public User loggedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new UsernameNotFoundException("Username not found");
        }
        return userRepository.findByUserName(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("Username not found"));
    }

    /** True when the current request carries a valid token for a user with ROLE_ADMIN. */
    public boolean isAdmin() {
        return hasRole(RoleApp.ROLE_ADMIN);
    }

    public boolean hasRole(RoleApp role) {
        return hasAuthority(role.name());
    }

    public boolean hasPermission(Permission permission) {
        return hasAuthority(permission.name());
    }

    private static boolean hasAuthority(String name) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> name.equals(authority.getAuthority()));
    }
}
