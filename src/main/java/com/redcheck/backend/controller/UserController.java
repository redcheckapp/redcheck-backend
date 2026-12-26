package com.redcheck.backend.controller;

import com.redcheck.backend.dto.request.ChangePasswordRequestDTO;
import com.redcheck.backend.dto.request.UpdateAliasRequestDTO;
import com.redcheck.backend.dto.request.UpdateUiPreferencesRequestDTO;
import com.redcheck.backend.dto.response.UserResponseDTO;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.exception.DemoAccountRestrictedException;
import com.redcheck.backend.exception.InvalidCurrentPasswordException;
import com.redcheck.backend.exception.NewPasswordSameAsCurrentException;
import com.redcheck.backend.service.AdminAccessService;
import com.redcheck.backend.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class UserController {

    private final UserService userService;
    private final AdminAccessService adminAccessService;

    @GetMapping("/profile")
    public ResponseEntity<UserResponseDTO> getUsername(@AuthenticationPrincipal User currentUser) {
        UserResponseDTO responseDTO = UserResponseDTO.builder()
                .username(currentUser.getActualUsername())
                .alias(currentUser.getDisplayAlias())
                .email(currentUser.getEmail())
                .hasPassword(currentUser.getPassword() != null)
                .isAdmin(adminAccessService.isAdmin(currentUser))
                .uiStyle(currentUser.getUiStyle())
                .uiLayout(currentUser.getUiLayout())
                .build();
        return ResponseEntity.ok(responseDTO);
    }

    @DeleteMapping("/me")
    public ResponseEntity<?> deleteMyAccount() {
        // We obtain the authenticated user via security context
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        User currentUser = (User) authentication.getPrincipal();

        // Check for the Spanish demo account
        if ("demo-es@redcheck.com".equalsIgnoreCase(currentUser.getEmail())) {
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("{\"error\": \"Acción denegada. La cuenta de demostración no puede ser eliminada.\"}");
        }

        // Check for the English demo account
        if ("demo-en@redcheck.com".equalsIgnoreCase(currentUser.getEmail())) {
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("{\"error\": \"Action denied. The demo account cannot be deleted.\"}");
        }

        userService.deleteUser(currentUser.getEmail());

        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/me/password")
    public ResponseEntity<?> changePassword(@AuthenticationPrincipal User currentUser,
                                             @RequestBody ChangePasswordRequestDTO requestDTO) {
        try {
            userService.changePassword(currentUser.getEmail(), requestDTO);
        } catch (DemoAccountRestrictedException e) {
            // Same bilingual-by-account convention as deleteMyAccount above.
            boolean spanish = "demo-es@redcheck.com".equalsIgnoreCase(currentUser.getEmail());
            String message = spanish
                    ? "Acción denegada. La contraseña de la cuenta de demostración no se puede cambiar."
                    : "Action denied. The demo account's password cannot be changed.";
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("{\"error\": \"" + message + "\"}");
        } catch (InvalidCurrentPasswordException e) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body("{\"error\": \"" + e.getMessage() + "\"}");
        } catch (NewPasswordSameAsCurrentException e) {
            // A distinct status from InvalidCurrentPasswordException's 400
            // so the frontend can tell the two apart without parsing the
            // (English-only) message body.
            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body("{\"error\": \"" + e.getMessage() + "\"}");
        }

        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/me/alias")
    public ResponseEntity<?> updateAlias(@AuthenticationPrincipal User currentUser,
                                          @RequestBody UpdateAliasRequestDTO requestDTO) {
        try {
            userService.updateAlias(currentUser.getEmail(), requestDTO);
        } catch (DemoAccountRestrictedException e) {
            // Same bilingual-by-account convention as changePassword above.
            boolean spanish = "demo-es@redcheck.com".equalsIgnoreCase(currentUser.getEmail());
            String message = spanish
                    ? "Acción denegada. El alias de la cuenta de demostración no se puede cambiar."
                    : "Action denied. The demo account's alias cannot be changed.";
            return ResponseEntity
                    .status(HttpStatus.FORBIDDEN)
                    .body("{\"error\": \"" + message + "\"}");
        }

        return ResponseEntity.noContent().build();
    }

    // The frontend never calls this for a demo account, so the 403 is left to
    // GlobalExceptionHandler and has no localized message.
    @PatchMapping("/me/ui-preferences")
    public ResponseEntity<Void> updateUiPreferences(@AuthenticationPrincipal User currentUser,
                                                    @RequestBody UpdateUiPreferencesRequestDTO requestDTO) {
        userService.updateUiPreferences(currentUser.getEmail(), requestDTO);
        return ResponseEntity.noContent().build();
    }

    // An unknown enum value or broken JSON. Without this, Spring's own 400 is
    // sent through /error, which needs a session, and arrives as a 403.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableBody() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request body is not valid");
    }
}