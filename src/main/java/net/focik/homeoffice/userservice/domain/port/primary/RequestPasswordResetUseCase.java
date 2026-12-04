package net.focik.homeoffice.userservice.domain.port.primary;

public interface RequestPasswordResetUseCase {

    void requestPasswordReset(String email);

    /**
     * Link do ustawienia hasla wysylany przez administratora (np. nowemu uzytkownikowi) - ten sam
     * mechanizm tokenow co reset, ale dluzej wazny i bez anty-spamu.
     */
    void sendPasswordSetupLink(Long userId);
}
