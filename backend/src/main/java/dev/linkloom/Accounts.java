package dev.linkloom;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.util.Locale;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
class Accounts implements UserDetailsService {
    static final String DEMO_EMAIL = "demo@linkloom.local";
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final boolean demoEnabled;

    Accounts(JdbcTemplate jdbc, PasswordEncoder passwords, @Value("${app.demo-enabled}") boolean demoEnabled) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.demoEnabled = demoEnabled;
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        if (email.length() <= 254 && (demoEnabled || !DEMO_EMAIL.equals(normalize(email)))) {
            return jdbc.query("SELECT email, password_hash FROM accounts WHERE email = ?",
                (rs, row) -> User.withUsername(rs.getString("email")).password(rs.getString("password_hash"))
                    .roles("MEMBER").build(), normalize(email)).stream().findFirst()
                .orElseThrow(() -> new UsernameNotFoundException("Account missing"));
        }
        throw new UsernameNotFoundException("Account missing");
    }

    String displayName(String email) {
        return jdbc.queryForObject("SELECT display_name FROM accounts WHERE email = ?", String.class, email);
    }

    void create(String email, String name, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a password of 72 UTF-8 bytes or fewer.");
        }
        jdbc.update("INSERT INTO accounts(email, display_name, password_hash) VALUES (?, ?, ?)",
            email, name.strip(), passwords.encode(password));
    }
}

@RestController
@RequestMapping("/api")
class AccountController {
    private final Accounts accounts;
    private final boolean demoEnabled;
    private final boolean inviteRequired;
    private final byte[] inviteCode;
    private final JdbcTemplate jdbc;

    AccountController(Accounts accounts, JdbcTemplate jdbc, @Value("${app.demo-enabled}") boolean demoEnabled,
                      @Value("${app.invite-required}") boolean inviteRequired,
                      @Value("${app.invite-code}") String inviteCode) {
        this.accounts = accounts;
        this.jdbc = jdbc;
        this.demoEnabled = demoEnabled;
        this.inviteRequired = inviteRequired;
        if (inviteRequired && (inviteCode.isBlank() || inviteCode.length() < 24 || inviteCode.length() > 128)) {
            throw new IllegalStateException("Set INVITE_CODE to a random secret of 24 to 128 characters.");
        }
        this.inviteCode = inviteCode.getBytes(StandardCharsets.UTF_8);
    }

    record AccountView(String email, String name) {}
    record SessionView(AccountView user, String csrfToken, boolean demoEnabled, boolean inviteRequired) {}
    record Registration(@NotBlank @Email @Size(max = 254) String email,
                        @NotBlank @Size(max = 60) String name,
                        @NotBlank @Size(min = 10, max = 72) String password,
                        @Size(max = 128) String inviteCode) {}

    @GetMapping("/session")
    SessionView session(Principal principal, CsrfToken csrf) {
        AccountView user = principal == null ? null
            : new AccountView(principal.getName(), accounts.displayName(principal.getName()));
        return new SessionView(user, csrf.getToken(), demoEnabled, inviteRequired);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AccountView register(@Valid @RequestBody Registration input) {
        if (inviteRequired && (input.inviteCode() == null
            || !MessageDigest.isEqual(inviteCode, input.inviteCode().getBytes(StandardCharsets.UTF_8)))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid invite code is required.");
        }
        String email = Accounts.normalize(input.email());
        try {
            if (Accounts.DEMO_EMAIL.equals(email)) {
                throw new DuplicateKeyException("Reserved address");
            }
            accounts.create(email, input.name(), input.password());
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already uses this email.");
        }
        return new AccountView(email, input.name().strip());
    }

    @GetMapping("/health")
    Map<String, String> health() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return Map.of("status", "ok");
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Database unavailable.");
        }
    }
}
