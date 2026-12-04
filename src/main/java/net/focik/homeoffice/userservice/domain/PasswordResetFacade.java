package net.focik.homeoffice.userservice.domain;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.emailservice.domain.EmailNotificationPort;
import net.focik.homeoffice.emailservice.domain.EmailRequest;
import net.focik.homeoffice.userservice.domain.exceptions.InvalidPasswordResetTokenException;
import net.focik.homeoffice.userservice.domain.exceptions.UserNotFoundException;
import net.focik.homeoffice.userservice.domain.exceptions.WeakPasswordException;
import net.focik.homeoffice.userservice.domain.port.primary.RequestPasswordResetUseCase;
import net.focik.homeoffice.userservice.domain.port.primary.ResetPasswordUseCase;
import net.focik.homeoffice.userservice.domain.port.secondary.IAppUserRepository;
import net.focik.homeoffice.userservice.domain.port.secondary.IPasswordResetTokenRepository;
import net.focik.homeoffice.utils.exceptions.ObjectNotValidException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static net.focik.homeoffice.userservice.domain.security.constant.UserConstant.*;

/**
 * Reset hasla przez link mailowy ("zapomnialem hasla"). Dwa UseCase (zadanie resetu + faktyczny
 * reset) sa tu polaczone w jednym Facade, bo obie operacje orkiestruja te same zaleznosci
 * (user repo, token repo, mail) i dziela logike haszowania/walidacji tokena.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PasswordResetFacade implements RequestPasswordResetUseCase, ResetPasswordUseCase {

    private static final Duration TOKEN_TTL = Duration.ofMinutes(30);
    //link od administratora: konta zaklada tylko administrator, wiec dla kogos, kto jeszcze nigdy
    //sie nie logowal, to zaproszenie (bywa otwierane po kilku dniach); dla istniejacego konta -
    //wymuszona zmiana hasla. 30 minut jak przy "zapomnialem hasla" to w obu przypadkach za malo.
    private static final Duration INVITATION_TOKEN_TTL = Duration.ofHours(72);
    private static final Duration SETUP_TOKEN_TTL = Duration.ofHours(24);
    //anty-spam bez pelnego rate limitera: nie generuj kolejnego tokena, jesli poprzedni
    //powstal chwile temu
    private static final Duration MIN_INTERVAL_BETWEEN_REQUESTS = Duration.ofMinutes(2);
    private static final int TOKEN_BYTES = 32;

    private final IAppUserRepository userRepository;
    private final IPasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailNotificationPort emailNotificationPort;

    @Value("${app.password-reset.frontend-url}")
    private String frontendUrl;

    @Override
    public void requestPasswordReset(String email) {
        AppUser user = userRepository.findUserByEmail(email);
        if (user == null) {
            //celowo bez wyjatku/roznicy w odpowiedzi - nie ujawniamy, czy konto istnieje
            log.info("Password reset requested for an email with no matching account");
            return;
        }

        List<PasswordResetToken> activeTokens = tokenRepository.findActiveTokensByUserId(user.getId());
        boolean requestedTooRecently = activeTokens.stream()
                .anyMatch(t -> t.getCreatedAt() != null
                        && t.getCreatedAt().isAfter(LocalDateTime.now().minus(MIN_INTERVAL_BETWEEN_REQUESTS)));
        if (requestedTooRecently) {
            log.info("Password reset requested too soon after a previous request for user id: {}", user.getId());
            return;
        }

        String rawToken = issueToken(user, activeTokens, TOKEN_TTL);
        sendResetEmail(user, rawToken);
        log.info("Password reset email queued for user id: {}", user.getId());
    }

    @Override
    public void sendPasswordSetupLink(Long userId) {
        AppUser user = userRepository.findUserById(userId);
        if (user == null) {
            throw new UserNotFoundException(NO_USER_FOUND_BY_ID + userId);
        }
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new ObjectNotValidException("Użytkownik nie ma adresu e-mail - uzupełnij go przed wysłaniem linku.");
        }

        boolean invitation = user.getLastLoginDate() == null;
        Duration ttl = invitation ? INVITATION_TOKEN_TTL : SETUP_TOKEN_TTL;
        String rawToken = issueToken(user, tokenRepository.findActiveTokensByUserId(user.getId()), ttl);

        if (invitation) {
            sendEmail(user, rawToken, "Zaproszenie do HomeOffice", Map.of(
                    "title", "Witaj w HomeOffice",
                    "intro", "Administrator założył Ci konto w HomeOffice. Ustaw hasło, aby się zalogować:",
                    "loginName", user.getUsername(),
                    "buttonText", "Ustaw hasło",
                    "expiryText", ttl.toHours() + " godziny",
                    "securityNote", "Jeśli to adres konta Google, możesz też od razu wybrać „Zaloguj się przez Google” na stronie logowania. Jeśli nie spodziewałeś/aś się tej wiadomości, zignoruj ją."
            ));
        } else {
            sendEmail(user, rawToken, "Ustaw nowe hasło - HomeOffice", Map.of(
                    "title", "Ustaw nowe hasło",
                    "intro", "Administrator HomeOffice wysłał Ci link do ustawienia nowego hasła. Kliknij poniższy przycisk:",
                    "loginName", user.getUsername(),
                    "buttonText", "Ustaw nowe hasło",
                    "expiryText", ttl.toHours() + " godziny",
                    "securityNote", "Dopóki nie użyjesz linku, dotychczasowe hasło działa bez zmian. Jeśli nie spodziewałeś/aś się tej wiadomości, zignoruj ją."
            ));
        }
        log.info("Password setup link ({}) queued for user id: {}", invitation ? "invitation" : "reset", user.getId());
    }

    @Override
    public Optional<PasswordResetToken> findLatestUnusedToken(Long userId) {
        return tokenRepository.findActiveTokensByUserId(userId).stream()
                .filter(t -> t.getCreatedAt() != null)
                .max(Comparator.comparing(PasswordResetToken::getCreatedAt));
    }

    /** Unieważnia aktywne tokeny użytkownika i zapisuje nowy (hash) - zwraca token jawny do linku. */
    private String issueToken(AppUser user, List<PasswordResetToken> activeTokens, Duration ttl) {
        LocalDateTime now = LocalDateTime.now();
        activeTokens.forEach(t -> t.setUsedAt(now));
        activeTokens.forEach(tokenRepository::save);

        String rawToken = generateRawToken();
        PasswordResetToken token = PasswordResetToken.builder()
                .userId(user.getId())
                .tokenHash(hash(rawToken))
                .expiresAt(now.plus(ttl))
                .build();
        tokenRepository.save(token);
        return rawToken;
    }

    @Override
    public void resetPassword(String token, String newPassword) {
        PasswordResetToken resetToken = tokenRepository.findByTokenHash(hash(token))
                .filter(PasswordResetToken::isValid)
                .orElseThrow(() -> new InvalidPasswordResetTokenException(INVALID_RESET_TOKEN));

        if (!PASSWORD_POLICY.matcher(newPassword).matches()) {
            throw new WeakPasswordException(WEAK_PASSWORD);
        }

        AppUser user = userRepository.findUserById(resetToken.getUserId());
        if (user == null) {
            throw new InvalidPasswordResetTokenException(INVALID_RESET_TOKEN);
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        resetToken.setUsedAt(LocalDateTime.now());
        tokenRepository.save(resetToken);

        log.info("Password successfully reset for user id: {}", user.getId());
    }

    private void sendResetEmail(AppUser user, String rawToken) {
        sendEmail(user, rawToken, "Reset hasła - HomeOffice", Map.of(
                "title", "Reset hasła",
                "intro", "Otrzymaliśmy prośbę o zresetowanie hasła do Twojego konta. Kliknij poniższy przycisk, aby ustawić nowe hasło:",
                "buttonText", "Ustaw nowe hasło",
                "expiryText", TOKEN_TTL.toMinutes() + " minut",
                "securityNote", "Jeśli to nie Ty prosiłeś/aś o reset hasła, zignoruj tę wiadomość - Twoje hasło pozostanie bez zmian."
        ));
    }

    /** Jeden szablon (`password-reset.html`) dla resetu i linku od administratora - różnią się tylko teksty. */
    private void sendEmail(AppUser user, String rawToken, String subject, Map<String, Object> texts) {
        String resetLink = frontendUrl + "?token=" + rawToken;
        String displayName = user.getFirstName() != null && !user.getFirstName().isBlank()
                ? user.getFirstName() : user.getUsername();

        Map<String, Object> variables = new HashMap<>(texts);
        variables.put("userName", displayName);
        variables.put("resetLink", resetLink);
        variables.put("currentYear", Year.now().getValue());

        emailNotificationPort.sendTemplatedEmail(new EmailRequest(user.getEmail(), subject, "password-reset.html", variables));
    }

    private String generateRawToken() {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        new SecureRandom().nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
