package com.redcheck.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class User implements UserDetails {

    public enum UiStyle {
        NEW, LEGACY
    }

    public enum UiLayout {
        NOTEBOOK, CLASSIC
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    // Nullable: a user who signed up via "Sign in with Google" has no
    // password of their own (see AuthService#loginWithGoogle).
    private String password;

    @Column(name = "google_id", unique = true)
    private String googleId;

    // Nullable: the display alias (dashboard greeting, "Buenos días, X")
    // defaults to the username whenever it's unset (see getDisplayAlias) —
    // deliberately not backfilled with a copy of the username at
    // registration, so there's no duplicate value to keep in sync. Set only
    // via PATCH /users/me/alias (see UserService#updateAlias).
    private String alias;

    @Column(name = "creation_date", nullable = false, updatable = false)
    private LocalDateTime creationDate;

    // Last authenticated request, at most ~1h stale (see UserActivityService).
    // Null = not seen since this column was added. Feeds the developer
    // dashboard's active-user counts only.
    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    // The web app's look and layout. Null = never chose; the frontend decides
    // what that shows, so no default is filled in here. VARCHAR because
    // Hibernate would otherwise make a native MySQL ENUM, which
    // ddl-auto=update can't extend with a new value.
    @Enumerated(EnumType.STRING)
    @Column(name = "ui_style", columnDefinition = "VARCHAR(20)")
    private UiStyle uiStyle;

    @Enumerated(EnumType.STRING)
    @Column(name = "ui_layout", columnDefinition = "VARCHAR(20)")
    private UiLayout uiLayout;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Subject> subjects = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProgressRecord> progressRecords = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Notification> notifications = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AiResponse> aiResponses = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<EventCategory> eventCategories = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CalendarEvent> calendarEvents = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RecurringCalendarEvent> recurringCalendarEvents = new ArrayList<>();

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Note> notes = new ArrayList<>();

    public String getActualUsername() {
        return username;
    }

    // The dashboard greeting shows this instead of the raw username — an
    // unset/blank alias falls back to the username itself, which is what
    // makes "no alias chosen yet" the same thing as "alias = username" by
    // default, with no separate write needed at registration time.
    public String getDisplayAlias() {
        return (alias != null && !alias.isBlank()) ? alias : username;
    }

    // This method executes automatically before saving the user for the first time
    @PrePersist
    protected void onCreate() {
        creationDate = LocalDateTime.now();
    }

    // --- UserDetails methods (Spring Security) ---

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // In the MVP, complex roles are not implemented; return a default role
        return List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Override
    public String getPassword() {
        return this.password;
    }

    @Override
    public String getUsername() {
        // Use email for authentication instead of username
        return this.email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}