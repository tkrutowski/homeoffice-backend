package net.focik.homeoffice.userservice.domain.port.primary;

import net.focik.homeoffice.userservice.domain.PasswordResetToken;

import java.util.Optional;

public interface RequestPasswordResetUseCase {

    void requestPasswordReset(String email);

    /**
     * Link do ustawienia hasla wysylany przez administratora (np. nowemu uzytkownikowi) - ten sam
     * mechanizm tokenow co reset, ale dluzej wazny i bez anty-spamu.
     */
    void sendPasswordSetupLink(Long userId);

    /** Najnowszy nieużyty token (także wygasły) - daty zaproszenia na liście administratora. */
    Optional<PasswordResetToken> findLatestUnusedToken(Long userId);
}
