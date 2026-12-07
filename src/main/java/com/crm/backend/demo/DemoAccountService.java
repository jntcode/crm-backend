package com.crm.backend.demo;

import com.crm.backend.auth.AuthResponse;
import com.crm.backend.auth.JwtService;
import com.crm.backend.auth.User;
import com.crm.backend.auth.UserRepository;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Owns the shared, public demo account.
 *
 * <p>Design goals:</p>
 * <ul>
 *   <li>No credentials are ever shipped to the browser — visitors receive a
 *       normal short-lived JWT from {@code POST /api/auth/demo}.</li>
 *   <li>The demo is a regular user, so the existing per-user isolation keeps
 *       its data away from real accounts (and vice versa).</li>
 *   <li>Nothing depends on manually creating a row in production: the account
 *       and its dataset are created on first use.</li>
 *   <li>Visitors can restore a pristine dataset via
 *       {@code POST /api/auth/demo/reset}.</li>
 * </ul>
 */
@Service
public class DemoAccountService {

    /** Reserved address for the demo account; never usable for registration. */
    public static final String DEMO_EMAIL = "demo@example.com";
    public static final String DEMO_NAME = "Demo User";

    /**
     * Guards seed/reset against concurrent demo logins so two visitors
     * entering at the same time cannot double-seed the dataset.
     */
    private static final Object DEMO_LOCK = new Object();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final DemoDataSeeder demoDataSeeder;
    private final TransactionTemplate transactionTemplate;

    public DemoAccountService(UserRepository userRepository,
                              PasswordEncoder passwordEncoder,
                              JwtService jwtService,
                              DemoDataSeeder demoDataSeeder,
                              PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.demoDataSeeder = demoDataSeeder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Returns a session for the demo account, creating the account and its
     * sample dataset on first use. Runs entirely inside one transaction while
     * holding {@link #DEMO_LOCK} so seeding is atomic and idempotent.
     */
    public AuthResponse startDemo() {
        synchronized (DEMO_LOCK) {
            return transactionTemplate.execute(status -> {
                User demo = userRepository.findByEmail(DEMO_EMAIL).orElseGet(this::createDemoUser);
                demoDataSeeder.seedIfEmpty(demo);
                return buildSession(demo);
            });
        }
    }

    /**
     * Wipes every demo-owned record and seeds a pristine dataset, then issues
     * a fresh token. Only the demo account itself may call this.
     */
    public AuthResponse resetDemo(User current) {
        if (!isDemo(current)) {
            throw new AccessDeniedException("Only the demo account can reset demo data");
        }
        synchronized (DEMO_LOCK) {
            return transactionTemplate.execute(status -> {
                demoDataSeeder.resetAndSeed(current);
                return buildSession(current);
            });
        }
    }

    public static boolean isDemo(User user) {
        return user != null && isDemoEmail(user.getEmail());
    }

    public static boolean isDemoEmail(String email) {
        return DEMO_EMAIL.equalsIgnoreCase(email);
    }

    private User createDemoUser() {
        User demo = new User();
        demo.setName(DEMO_NAME);
        demo.setEmail(DEMO_EMAIL);
        // Random, unknown password: the demo can only be entered through the
        // dedicated endpoint, never through email/password login.
        demo.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        return userRepository.save(demo);
    }

    private AuthResponse buildSession(User demo) {
        return new AuthResponse(jwtService.generateToken(demo), demo.getName(), demo.getEmail(), true);
    }
}
