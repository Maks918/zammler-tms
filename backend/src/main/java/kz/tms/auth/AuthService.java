package kz.tms.auth;

import kz.tms.common.ApiError;
import kz.tms.common.ApiException;
import kz.tms.user.User;
import kz.tms.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    public record LoginResult(AuthUser user, MeResponse me) {
    }

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    /** Compared when the email is unknown, so the response time does not reveal which emails exist. */
    private final String unknownUserHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.unknownUserHash = passwordEncoder.encode("unknown-user");
    }

    @Transactional(readOnly = true)
    public LoginResult login(String email, String password) {
        User user = users.findByEmail(email.strip().toLowerCase(Locale.ROOT)).orElse(null);
        boolean matches = passwordEncoder.matches(password, user == null ? unknownUserHash : user.getPasswordHash());
        if (user == null || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Неверный email или пароль");
        }
        // Checked after the password: a stranger must not learn that the account is blocked
        if (!user.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "USER_BLOCKED", "Учётная запись заблокирована");
        }
        return new LoginResult(AuthUser.of(user), MeResponse.of(user));
    }

    @Transactional(readOnly = true)
    public MeResponse me(Long userId) {
        return MeResponse.of(find(userId));
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = find(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw ApiException.invalidField("currentPassword", "Неверный текущий пароль");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
    }

    private User find(Long userId) {
        return users.findById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, ApiError.ofStatus(HttpStatus.UNAUTHORIZED)));
    }
}
