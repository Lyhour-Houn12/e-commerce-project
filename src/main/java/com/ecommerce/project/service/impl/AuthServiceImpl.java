package com.ecommerce.project.service.impl;

import com.ecommerce.project.entity.Role;
import com.ecommerce.project.entity.User;
import com.ecommerce.project.entity.enumerated.RoleApp;
import com.ecommerce.project.exception.AuthException;
import com.ecommerce.project.repository.RoleRepository;
import com.ecommerce.project.repository.UserRepository;
import com.ecommerce.project.security.jwt.JwtUtils;
import com.ecommerce.project.security.request.LoginRequest;
import com.ecommerce.project.security.request.SignUpRequest;
import com.ecommerce.project.security.response.UserInfoResponse;
import com.ecommerce.project.security.services.UserDetailsImpl;
import com.ecommerce.project.security.services.UserDetailsServiceImpl;
import com.ecommerce.project.entity.enumerated.Permission;
import com.ecommerce.project.service.AuditService;
import com.ecommerce.project.service.AuthService;
import com.ecommerce.project.util.AuthUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final AuthenticationManager authenticationManager;
    private final UserDetailsServiceImpl userDetailsService;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder  encoder;
    private final JwtUtils  jwtUtils;
    private final AuthUtil authUtil;
    private final AuditService auditService;
    @Override
    public UserInfoResponse login(LoginRequest loginRequest) {
        Authentication authentication;
        try {
            authentication = authenticationManager
                    .authenticate(new UsernamePasswordAuthenticationToken(loginRequest.getUsername(), loginRequest.getPassword()));
        } catch (AuthenticationException e) {
            throw new AuthException("Invalid username and password");
        }
        SecurityContextHolder.getContext().setAuthentication(authentication);

        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        String jwtToken = jwtUtils.generateTokenFromUsername(userDetails);
        List<String> roles = userDetails.getAuthorities().stream()
                .map(item -> item.getAuthority())
                .toList();
        UserInfoResponse  userInfoResponse = new UserInfoResponse(userDetails.getId(), jwtToken, userDetails.getUsername(), userDetails.getEmail(), roles);
        return userInfoResponse;
    }

    @Override
    public void signUp(SignUpRequest signUpRequest) {
        if (userRepository.existsByUserName(signUpRequest.getUsername())) {
            throw new AuthException("Error: Username is already taken!");
        }

        if (userRepository.existsByEmail(signUpRequest.getEmail())) {
            throw new AuthException("Error: Email is already taken!");
        }

        // Create new user's account
        User user = new User(
                signUpRequest.getUsername(),
                signUpRequest.getEmail(),
                encoder.encode(signUpRequest.getPassword()));

        user.setRoles(resolveRoles(signUpRequest.getRole()));
        User saved = userRepository.save(user);
        if (saved.getRoles().stream().anyMatch(r -> RoleApp.ROLE_ADMIN.name().equals(r.getRoleName()))) {
            auditService.record("CREATE", "USER", saved.getUserId(), "Created admin account " + saved.getUserName(),
                    null, java.util.Map.of("username", saved.getUserName(), "email", saved.getEmail(), "roles", "ROLE_ADMIN"));
        }
    }

    @Override
    public String getUsername(Authentication authentication) {
        String username = authentication.getName();
        if(username != null){
            return username;
        }else{
            return " ";
        }
    }


    @Override
    public UserInfoResponse getUserInfo(Authentication authentication) {
        UserDetailsImpl userDetails= (UserDetailsImpl) authentication.getPrincipal();

        List<String> roles = userDetails.getAuthorities().stream()
                .map(item -> item.getAuthority())
                .toList();
        UserInfoResponse userInfoResponse = new  UserInfoResponse(userDetails.getId(), null, userDetails.getUsername(), userDetails.getEmail(), roles);
        return  userInfoResponse;
    }

    /**
     * Public sign-up always creates a customer. An admin account can only be created by a
     * request whose token has USER_WRITE (the owner adding another admin).
     */
    private Set<Role> resolveRoles(Set<String> requestedRoles) {
        Set<Role> roles = new HashSet<>();
        roles.add(findRole(RoleApp.ROLE_USER));
        if (requestedRoles == null) {
            return roles;
        }
        boolean wantsAdmin = requestedRoles.stream().anyMatch(r -> r != null && r.equalsIgnoreCase("admin"));
        if (wantsAdmin) {
            if (!authUtil.hasPermission(Permission.USER_WRITE)) {
                throw new AccessDeniedException("Only the owner can create admin accounts");
            }
            roles.add(findRole(RoleApp.ROLE_ADMIN));
        }
        return roles;
    }

    private Role findRole(RoleApp roleApp) {
        return roleRepository.findByRoleName(roleApp.name())
                .orElseThrow(() -> new IllegalStateException("Role " + roleApp + " is not set up"));
    }
}
