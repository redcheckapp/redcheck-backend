package com.redcheck.backend;

import com.redcheck.backend.controller.UserController;
import com.redcheck.backend.dto.request.ChangePasswordRequestDTO;
import com.redcheck.backend.dto.request.UpdateAliasRequestDTO;
import com.redcheck.backend.dto.request.UpdateUiPreferencesRequestDTO;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.exception.DemoAccountRestrictedException;
import com.redcheck.backend.exception.InvalidCurrentPasswordException;
import com.redcheck.backend.exception.NewPasswordSameAsCurrentException;
import com.redcheck.backend.security.JwtService;
import com.redcheck.backend.service.AdminAccessService;
import com.redcheck.backend.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import tools.jackson.databind.ObjectMapper;

import java.util.Collections;

import static org.hamcrest.Matchers.hasEntry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@DisplayName("Integration Tests - UserController")
public class UserControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private AdminAccessService adminAccessService;

    @MockitoBean
    private JwtService jwtService;

    private User mockUser;
    private UsernamePasswordAuthenticationToken mockAuthToken;

    @BeforeEach
    void setUp() {
        mockUser = User.builder()
                .username("user")
                .email("user@redcheck.com")
                .password("redcheckUser")
                .build();
        mockUser.setId(1L);

        mockAuthToken = new UsernamePasswordAuthenticationToken(
                mockUser,
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Nested
    @DisplayName("Endpoint: GET")
    class GetProfileTests {

        @Test
        @DisplayName("When authenticated should return ok and user response DTO")
        void getProfile_ShouldReturnOkAndUserResponseDTO() throws Exception {
            // GIVEN:

            // WHEN & THEN:
            mockMvc.perform(get("/users/profile")
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON))

                    .andExpect(status().isOk())
                    .andExpect(MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))

                    .andExpect(MockMvcResultMatchers.jsonPath("$.username").value(mockUser.getActualUsername()))
                    .andExpect(MockMvcResultMatchers.jsonPath("$.alias").value(mockUser.getDisplayAlias()))
                    .andExpect(MockMvcResultMatchers.jsonPath("$.hasPassword").value(true))
                    .andExpect(MockMvcResultMatchers.jsonPath("$.isAdmin").value(false));
        }

        @Test
        @DisplayName("For an admin should flag isAdmin as true")
        void getProfile_ForAdmin_ShouldReturnIsAdminTrue() throws Exception {
            // GIVEN:
            org.mockito.Mockito.when(adminAccessService.isAdmin(any(User.class))).thenReturn(true);

            // WHEN & THEN:
            mockMvc.perform(get("/users/profile")
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON))

                    .andExpect(status().isOk())
                    .andExpect(MockMvcResultMatchers.jsonPath("$.isAdmin").value(true));
        }

        @Test
        @DisplayName("Without a chosen interface should return both fields as null")
        void getProfile_WithoutUiPreferences_ShouldReturnNulls() throws Exception {
            mockMvc.perform(get("/users/profile")
                            .with(authentication(mockAuthToken)))

                    .andExpect(status().isOk())
                    // hasEntry, because jsonPath can't tell a null from a missing field
                    .andExpect(MockMvcResultMatchers.jsonPath("$", hasEntry("uiStyle", null)))
                    .andExpect(MockMvcResultMatchers.jsonPath("$", hasEntry("uiLayout", null)));
        }

        @Test
        @DisplayName("With a chosen interface should return it")
        void getProfile_WithUiPreferences_ShouldReturnThem() throws Exception {
            // GIVEN:
            mockUser.setUiStyle(User.UiStyle.NEW);
            mockUser.setUiLayout(User.UiLayout.NOTEBOOK);

            // WHEN & THEN:
            mockMvc.perform(get("/users/profile")
                            .with(authentication(mockAuthToken)))

                    .andExpect(status().isOk())
                    .andExpect(MockMvcResultMatchers.jsonPath("$.uiStyle").value("NEW"))
                    .andExpect(MockMvcResultMatchers.jsonPath("$.uiLayout").value("NOTEBOOK"));
        }
    }

    @Nested
    @DisplayName("Endpoint: PATCH /users/me/ui-preferences")
    class UpdateUiPreferencesTests {

        @Test
        @DisplayName("With only one field should pass the other as null and return no content")
        void updateUiPreferences_WithOneField_ShouldReturnNoContent() throws Exception {
            mockMvc.perform(patch("/users/me/ui-preferences")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"uiStyle\": \"LEGACY\"}"))
                    .andExpect(status().isNoContent());

            verify(userService).updateUiPreferences("user@redcheck.com",
                    new UpdateUiPreferencesRequestDTO(User.UiStyle.LEGACY, null));
        }

        @Test
        @DisplayName("With an unknown value should return bad request and store nothing")
        void updateUiPreferences_WithUnknownValue_ShouldReturnBadRequest() throws Exception {
            mockMvc.perform(patch("/users/me/ui-preferences")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"uiStyle\": \"RETRO\", \"uiLayout\": \"CLASSIC\"}"))
                    .andExpect(status().isBadRequest())
                    // The body proves the controller answered and not Spring's
                    // default, which in production turns into a 403.
                    .andExpect(MockMvcResultMatchers.jsonPath("$.detail").value("Request body is not valid"));

            verify(userService, never()).updateUiPreferences(any(), any());
        }

        @Test
        @DisplayName("For the demo account should return forbidden")
        void updateUiPreferences_ForDemoAccount_ShouldReturnForbidden() throws Exception {
            // GIVEN
            doThrow(new DemoAccountRestrictedException())
                    .when(userService).updateUiPreferences(anyString(), any(UpdateUiPreferencesRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/ui-preferences")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"uiStyle\": \"NEW\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Endpoint: DELETE")
    class DeleteMyAccountTests {

        @Test
        @DisplayName("When authenticated should delete account and return no content")
        void deleteMyAccount_ShouldReturnNoContent() throws Exception {
            // GIVEN:
            doNothing().when(userService).deleteUser(anyString());

            // WHEN & THEN:
            mockMvc.perform(delete("/users/me")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON))

                    .andExpect(status().isNoContent());
        }
    }

    @Nested
    @DisplayName("Endpoint: PATCH /users/me/password")
    class ChangePasswordTests {

        @Test
        @DisplayName("With valid data should return no content")
        void changePassword_WithValidData_ShouldReturnNoContent() throws Exception {
            // GIVEN
            ChangePasswordRequestDTO requestDTO = new ChangePasswordRequestDTO("currentPassword", "newPassword123");
            doNothing().when(userService).changePassword(anyString(), any(ChangePasswordRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/password")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestDTO)))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("With wrong current password should return bad request")
        void changePassword_WithWrongCurrentPassword_ShouldReturnBadRequest() throws Exception {
            // GIVEN
            ChangePasswordRequestDTO requestDTO = new ChangePasswordRequestDTO("wrongPassword", "newPassword123");
            doThrow(new InvalidCurrentPasswordException())
                    .when(userService).changePassword(anyString(), any(ChangePasswordRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/password")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestDTO)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("When new password equals the current one should return conflict")
        void changePassword_WhenNewPasswordEqualsCurrent_ShouldReturnConflict() throws Exception {
            // GIVEN
            ChangePasswordRequestDTO requestDTO = new ChangePasswordRequestDTO("currentPassword", "currentPassword");
            doThrow(new NewPasswordSameAsCurrentException())
                    .when(userService).changePassword(anyString(), any(ChangePasswordRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/password")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestDTO)))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("For the demo account should return forbidden")
        void changePassword_ForDemoAccount_ShouldReturnForbidden() throws Exception {
            // GIVEN
            User demoUser = User.builder()
                    .username("demo-es")
                    .email("demo-es@redcheck.com")
                    .password("demoPassword")
                    .build();
            demoUser.setId(2L);
            UsernamePasswordAuthenticationToken demoAuthToken = new UsernamePasswordAuthenticationToken(
                    demoUser,
                    null,
                    Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
            );

            ChangePasswordRequestDTO requestDTO = new ChangePasswordRequestDTO("currentPassword", "newPassword123");
            doThrow(new DemoAccountRestrictedException())
                    .when(userService).changePassword(anyString(), any(ChangePasswordRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/password")
                            .with(csrf())
                            .with(authentication(demoAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestDTO)))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Endpoint: PATCH /users/me/alias")
    class UpdateAliasTests {

        @Test
        @DisplayName("With valid data should return no content")
        void updateAlias_WithValidData_ShouldReturnNoContent() throws Exception {
            // GIVEN
            UpdateAliasRequestDTO requestDTO = new UpdateAliasRequestDTO("Sergio");
            doNothing().when(userService).updateAlias(anyString(), any(UpdateAliasRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/alias")
                            .with(csrf())
                            .with(authentication(mockAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestDTO)))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("For the demo account should return forbidden")
        void updateAlias_ForDemoAccount_ShouldReturnForbidden() throws Exception {
            // GIVEN
            User demoUser = User.builder()
                    .username("demo-es")
                    .email("demo-es@redcheck.com")
                    .password("demoPassword")
                    .build();
            demoUser.setId(2L);
            UsernamePasswordAuthenticationToken demoAuthToken = new UsernamePasswordAuthenticationToken(
                    demoUser,
                    null,
                    Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
            );

            UpdateAliasRequestDTO requestDTO = new UpdateAliasRequestDTO("Nuevo Alias");
            doThrow(new DemoAccountRestrictedException())
                    .when(userService).updateAlias(anyString(), any(UpdateAliasRequestDTO.class));

            // WHEN & THEN
            mockMvc.perform(patch("/users/me/alias")
                            .with(csrf())
                            .with(authentication(demoAuthToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestDTO)))
                    .andExpect(status().isForbidden());
        }
    }
}