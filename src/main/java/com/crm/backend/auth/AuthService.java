package com.crm.backend.auth;

import com.crm.backend.common.EmailAlreadyExistsException;
import com.crm.backend.demo.DemoAccountService;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final String googleClientId;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            @Value("${app.google-client-id:}") String googleClientId) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.googleClientId = googleClientId;
    }

    public AuthResponse register(RegisterRequest request) {
        if (DemoAccountService.isDemoEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException("This email address is reserved");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException("Email already registered");
        }

        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));

        userRepository.save(user);

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, user.getName(), user.getEmail());
    }

    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, user.getName(), user.getEmail());
    }

    public AuthResponse updateProfile(User current, ProfileUpdateRequest request) {
        ensureNotDemo(current, "The demo account cannot change its profile");
        if (!current.getEmail().equals(request.getEmail()) && userRepository.existsByEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException("Email already registered");
        }
        if (DemoAccountService.isDemoEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException("This email address is reserved");
        }

        current.setName(request.getName());
        current.setEmail(request.getEmail());
        userRepository.save(current);

        // Issue a fresh token so the JWT subject stays in sync with a changed email.
        String token = jwtService.generateToken(current);
        return new AuthResponse(token, current.getName(), current.getEmail());
    }

    public void changePassword(User current, PasswordChangeRequest request) {
        ensureNotDemo(current, "The demo account cannot change its password");
        if (!passwordEncoder.matches(request.getCurrentPassword(), current.getPassword())) {
            throw new org.springframework.security.access.AccessDeniedException("Current password is incorrect");
        }

        current.setPassword(passwordEncoder.encode(request.getNewPassword()));
        // Tokens issued before this moment stop validating (see JwtService).
        current.setPasswordChangedAt(java.time.LocalDateTime.now());
        userRepository.save(current);
    }

    public AuthResponse googleLogin(GoogleAuthRequest request) {
        if (googleClientId == null || googleClientId.isBlank()) {
            throw new GoogleAuthenticationException("Google sign-in is not configured on this server");
        }
        if (request == null || request.getIdToken() == null || request.getIdToken().isBlank()) {
            throw new GoogleAuthenticationException("Missing Google ID token");
        }

        GoogleIdToken idToken;
        try {
            GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
                    new NetHttpTransport(), new GsonFactory())
                    .setAudience(List.of(googleClientId))
                    .build();
            idToken = verifier.verify(request.getIdToken());
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            // Includes malformed tokens (IllegalArgumentException) so callers
            // always see a 401 with a clear message, never a raw 500.
            throw new GoogleAuthenticationException("Google authentication failed");
        }

        if (idToken == null) {
            throw new GoogleAuthenticationException("Invalid or expired Google ID token");
        }

        GoogleIdToken.Payload payload = idToken.getPayload();
        if (!Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw new GoogleAuthenticationException("Google account email is not verified");
        }

        String email = payload.getEmail();
        if (DemoAccountService.isDemoEmail(email)) {
            throw new EmailAlreadyExistsException("This email address is reserved");
        }
        String name = (String) payload.get("name");

        User user = userRepository.findByEmail(email).orElseGet(() -> {
            User newUser = new User();
            newUser.setName(name != null ? name : email);
            newUser.setEmail(email);
            newUser.setPassword(passwordEncoder.encode(java.util.UUID.randomUUID().toString()));
            return userRepository.save(newUser);
        });

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, user.getName(), user.getEmail());
    }

    /** The shared demo account is read-only by design. */
    private void ensureNotDemo(User user, String message) {
        if (DemoAccountService.isDemo(user)) {
            throw new AccessDeniedException(message);
        }
    }
}
