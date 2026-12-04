package net.focik.homeoffice.userservice.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.focik.homeoffice.audit.AuditService;
import net.focik.homeoffice.userservice.api.dto.AccountActivityResponse;
import net.focik.homeoffice.userservice.api.dto.ChangePasswordRequest;
import net.focik.homeoffice.userservice.api.dto.UpdateProfileRequest;
import net.focik.homeoffice.userservice.api.dto.UserDto;
import net.focik.homeoffice.userservice.api.dto.UserNameDto;
import net.focik.homeoffice.userservice.domain.AppUser;
import net.focik.homeoffice.userservice.domain.exceptions.EmailAlreadyExistsException;
import net.focik.homeoffice.userservice.domain.exceptions.UserAlreadyExistsException;
import net.focik.homeoffice.userservice.domain.exceptions.UserNotFoundException;
import net.focik.homeoffice.userservice.domain.port.primary.*;
import net.focik.homeoffice.utils.UserHelper;
import net.focik.homeoffice.utils.exceptions.ExceptionHandling;
import net.focik.homeoffice.utils.exceptions.HttpResponse;
import org.modelmapper.ModelMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.webauthn.api.PublicKeyCredentialUserEntity;
import org.springframework.security.web.webauthn.management.PublicKeyCredentialUserEntityRepository;
import org.springframework.security.web.webauthn.management.UserCredentialRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static net.focik.homeoffice.utils.PrivilegeHelper.*;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.OK;

@Slf4j
@RequiredArgsConstructor
@RestController
@RequestMapping(path = {"/api/v1/user"})

public class UserController extends ExceptionHandling {

    private final ModelMapper mapper;
    private final GetUserUseCase getUserUseCase;
    private final IAddNewUserUseCase addNewUserUseCase;
    private final IUpdateUserUseCase updateUserUseCase;
    private final IDeleteUserUseCase deleteUserUseCase;
    private final IChangePasswordUseCase changePasswordUseCase;
    private final AuditService auditService;
    private final ActivityFormatter activityFormatter;
    private final RequestPasswordResetUseCase requestPasswordResetUseCase;
    private final PublicKeyCredentialUserEntityRepository webAuthnUserEntityRepository;
    private final UserCredentialRepository webAuthnUserCredentialRepository;

    @GetMapping("/me")
    public ResponseEntity<UserDto> getMyProfile() {
        AppUser currentUser = getUserUseCase.findUserById(UserHelper.getUser().getId());
        return new ResponseEntity<>(mapper.map(currentUser, UserDto.class), HttpStatus.OK);
    }

    @PutMapping("/me")
    public ResponseEntity<UserDto> updateMyProfile(@RequestBody UpdateProfileRequest request) {
        AppUser currentUser = UserHelper.getUser();
        AppUser updatedUser = updateUserUseCase.updateUser(currentUser.getId(), request.getFirstName(),
                request.getLastName(), currentUser.getUsername(), request.getEmail());
        return new ResponseEntity<>(mapper.map(updatedUser, UserDto.class), HttpStatus.OK);
    }

    @PutMapping("/me/password")
    public ResponseEntity<HttpResponse> changeMyPassword(@RequestBody ChangePasswordRequest request) {
        Long currentUserId = UserHelper.getUser().getId();
        changePasswordUseCase.changePassword(currentUserId, request.getOldPassword(), request.getNewPassword());
        return response(HttpStatus.OK, "Hasło zmienione.");
    }

    @GetMapping("/me/activity")
    public ResponseEntity<AccountActivityResponse> getMyActivity(@RequestParam(defaultValue = "10") int limit) {
        AppUser currentUser = UserHelper.getUser();
        var recentChanges = auditService.getLatestEntriesByUser(currentUser.getUsername(), limit).stream()
                .map(activityFormatter::format)
                .toList();
        var response = new AccountActivityResponse(currentUser.getLastLoginDateDisplay(), recentChanges);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/names")
    public ResponseEntity<List<UserNameDto>> getUserNames() {
        List<AppUser> allUsers = getUserUseCase.getAllUsers();
        List<UserNameDto> userNameDtos = allUsers.stream()
                .map(user -> mapper.map(user, UserNameDto.class))
                .toList();
        return new ResponseEntity<>(userNameDtos, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ROLE_ADMIN')")
    ResponseEntity<AppUser> getUser(@PathVariable Long id) {
        log.info("Try find user by ID: {}",id);
        AppUser user = getUserUseCase.findUserById(id);
        if (user == null) {
            log.warn("User not found with ID: {}",id);
        }else {
            log.info("Found user with ID: {}", id);
        }
        return new ResponseEntity<>(user, HttpStatus.OK);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    ResponseEntity<List<UserDto>> getUsers( @RequestHeader(name = AUTHORITIES, required = false) String[] roles) {
        log.info("Try find all users");
        List<AppUser> allUsers = getUserUseCase.getAllUsers();
        if (allUsers.isEmpty()) {
            log.warn("Users not found");
        }else {
            log.info("Found {} users", allUsers.size());
        }
        List<UserDto> userDtos = allUsers.stream()
                .map(this::toAdminDto)
                .toList();
        return new ResponseEntity<>(userDtos, HttpStatus.OK);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<AppUser> register(@RequestBody AppUser user,
                                            //konta zaklada tylko administrator - zaproszenie (link do ustawienia hasla) od razu
                                            @RequestParam(defaultValue = "false") boolean sendInvitation)
            throws UserNotFoundException, UserAlreadyExistsException, EmailAlreadyExistsException {
        AppUser newUser = addNewUserUseCase.addNewUser(user.getFirstName(), user.getLastName(), user.getUsername(), user.getPassword(),
                user.getEmail(), user.isEnabled(), user.isNotLocked());
        if (sendInvitation) {
            requestPasswordResetUseCase.sendPasswordSetupLink(newUser.getId());
        }
        return new ResponseEntity<>(newUser, CREATED);
    }

    @PutMapping("/update")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<AppUser> updateUser(@RequestBody AppUser user) {
        AppUser updatedUser = updateUserUseCase.updateUser(user.getId(), user.getFirstName(),
                user.getLastName(), user.getUsername(), user.getEmail());
        return new ResponseEntity<>(updatedUser, OK);
    }

    @PutMapping("/update/active/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<HttpResponse> updateUserActive(@PathVariable Long id, @RequestParam("enabled") boolean isEnabled) {
        updateUserUseCase.updateIsActive(id, isEnabled);
        return response(HttpStatus.OK, "Zaaktualizowano status użytkownika.");
    }

    @PutMapping("/update/lock/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<HttpResponse> updateUserLock(@PathVariable Long id, @RequestParam("lock") boolean isLock) {
        updateUserUseCase.updateIsLock(id, isLock);
        return response(HttpStatus.OK, "Zaaktualizowano status użytkownika.");
    }

    @PutMapping("/changepass/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<HttpResponse> changePassword(@PathVariable Long id, @RequestParam("oldPass") String oldPass, @RequestParam("newPass") String newPass) {
        changePasswordUseCase.changePassword(id, oldPass, newPass);
        return response(HttpStatus.OK, "Hasło zmienione.");
    }


    //link do ustawienia hasla (mail) - zamiast PUT /changepass/{id}, ktory wymaga starego hasla
    @PostMapping("/{id}/password-setup-link")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<HttpResponse> sendPasswordSetupLink(@PathVariable Long id) {
        requestPasswordResetUseCase.sendPasswordSetupLink(id);
        return response(HttpStatus.OK, "Wysłano link do ustawienia hasła.");
    }

    @DeleteMapping("/delete/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<HttpResponse> deleteUser(@PathVariable Long id) {
        deleteUserUseCase.deleteUserById(id);
        return response(HttpStatus.NO_CONTENT, "Użytkownik usunięty.");
    }

    /** Wpis listy administratora: + logowanie przez Google i liczba kluczy dostępu (WebAuthn). */
    private UserDto toAdminDto(AppUser user) {
        UserDto dto = mapper.map(user, UserDto.class);
        dto.setGoogleLinked(user.getGoogleSub() != null && !user.getGoogleSub().isBlank());
        PublicKeyCredentialUserEntity entity = webAuthnUserEntityRepository.findByUsername(user.getUsername());
        //brak wpisu w user_entities = uzytkownik nigdy nie zarejestrowal klucza
        dto.setPasskeyCount(entity == null ? 0 : webAuthnUserCredentialRepository.findByUserId(entity.getId()).size());
        if (user.getLastLoginDate() == null) {
            requestPasswordResetUseCase.findLatestUnusedToken(user.getId()).ifPresent(token -> {
                dto.setInvitationSentAt(token.getCreatedAt());
                dto.setInvitationExpiresAt(token.getExpiresAt());
            });
        }
        return dto;
    }

    private ResponseEntity<HttpResponse> response(HttpStatus status, String message) {
        HttpResponse body = new HttpResponse(status.value(), status, status.getReasonPhrase(), message);
        return new ResponseEntity<>(body, status);
    }
}
