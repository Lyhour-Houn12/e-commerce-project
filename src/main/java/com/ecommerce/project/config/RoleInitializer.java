package com.ecommerce.project.config;

import com.ecommerce.project.entity.Role;
import com.ecommerce.project.entity.User;
import com.ecommerce.project.entity.enumerated.Permission;
import com.ecommerce.project.entity.enumerated.RoleApp;
import com.ecommerce.project.repository.RoleRepository;
import com.ecommerce.project.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;

/**
 * Runs at startup:
 * - makes sure the built-in roles exist,
 * - gives ROLE_ADMIN every permission (so permissions added in code reach the owner automatically),
 * - creates the demo accounts if they are missing.
 */
@Component
@RequiredArgsConstructor
public class RoleInitializer implements ApplicationRunner {
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Role customer = ensureRole(RoleApp.ROLE_USER.name(), "Customer");
        Role admin = ensureRole(RoleApp.ROLE_ADMIN.name(), "Business owner: full access");

        if (!admin.hasAllPermissions()) {
            admin.getPermissions().addAll(EnumSet.allOf(Permission.class));
            roleRepository.save(admin);
        }

        if (!userRepository.existsByUserName("user1")) {
            User user1 = new User("user1", "user1@example.com", passwordEncoder.encode("password1"));
            user1.setRoles(Set.of(customer));
            userRepository.save(user1);
        }
        if (!userRepository.existsByUserName("admin")) {
            User owner = new User("admin", "admin@example.com", passwordEncoder.encode("adminPass"));
            owner.setRoles(Set.of(customer, admin));
            userRepository.save(owner);
        }
    }

    private Role ensureRole(String name, String description) {
        return roleRepository.findByRoleName(name)
                .orElseGet(() -> roleRepository.save(new Role(name, description)));
    }
}
