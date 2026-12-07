package com.crm.backend.auth;

import com.crm.backend.demo.DemoAccountService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final DemoAccountService demoAccountService;

    public AuthController(AuthService authService, DemoAccountService demoAccountService) {
        this.authService = authService;
        this.demoAccountService = demoAccountService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Public demo entry point: creates the demo account and its sample
     * dataset on first use, then returns a normal session. No credentials
     * are involved, so nothing sensitive ships to the browser.
     */
    @PostMapping("/demo")
    public ResponseEntity<AuthResponse> demo() {
        return ResponseEntity.ok(demoAccountService.startDemo());
    }

    /**
     * Restores the demo to a pristine dataset. Restricted to the demo
     * account itself (see {@link DemoAccountService#resetDemo}).
     */
    @PostMapping("/demo/reset")
    public ResponseEntity<AuthResponse> resetDemo(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(demoAccountService.resetDemo(user));
    }

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> googleLogin(@RequestBody GoogleAuthRequest request) {
        return ResponseEntity.ok(authService.googleLogin(request));
    }

    @PutMapping("/profile")
    public ResponseEntity<AuthResponse> updateProfile(
            @Valid @RequestBody ProfileUpdateRequest request,
            @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(authService.updateProfile(user, request));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody PasswordChangeRequest request,
            @AuthenticationPrincipal User user) {
        authService.changePassword(user, request);
        return ResponseEntity.noContent().build();
    }
}
