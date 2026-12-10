package com.ecommerce.project.controller;
import com.ecommerce.project.security.request.LoginRequest;
import com.ecommerce.project.security.request.SignUpRequest;
import com.ecommerce.project.security.response.MessageResponse;
import com.ecommerce.project.security.response.UserInfoResponse;
import com.ecommerce.project.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/signin")
    public ResponseEntity<?> singIn(@Valid @RequestBody LoginRequest  loginRequest) {
        return ResponseEntity.ok(authService.login(loginRequest));
    }


        @PostMapping("/signup")
        public ResponseEntity<?> registerUser(@Valid @RequestBody SignUpRequest signUpRequest) {
            authService.signUp(signUpRequest);
            return new ResponseEntity<>(new MessageResponse("User registered successfully"), HttpStatus.CREATED);
        }

    @GetMapping("/username")
    public ResponseEntity<String> getUsername(Authentication authentication) {
        String username = authService.getUsername(authentication);
        return ResponseEntity.ok(username);
    }
    @GetMapping("/user")
    public ResponseEntity<?> getUser(Authentication authentication) {
        UserInfoResponse response = authService.getUserInfo(authentication);
        return  ResponseEntity.ok(response);

    }
}
