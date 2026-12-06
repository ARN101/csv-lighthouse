package com.csvlighthouse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.csvlighthouse.auth.AuthServiceImpl;
import com.csvlighthouse.auth.dto.AuthResponse;
import com.csvlighthouse.auth.dto.LoginRequest;
import com.csvlighthouse.auth.dto.RegisterRequest;
import com.csvlighthouse.auth.dto.UserDto;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.exceptions.ApiException;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.common.exceptions.UnauthorizedException;
import com.csvlighthouse.security.JwtService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-0123456789";

    @Mock
    private AppUserRepository users;

    private PasswordEncoder encoder;
    private JwtService jwt;
    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder(4); // low cost keeps the tests fast
        jwt = new JwtService(SECRET, 24);
        service = new AuthServiceImpl(users, encoder, jwt);
    }

    // ---------- register ----------

    @Test
    void registerHashesPasswordWithBcryptAndReturnsToken() {
        when(users.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(users.save(any(AppUser.class))).thenAnswer(inv -> withId(inv.getArgument(0), 1L));

        AuthResponse response = service.register(
                new RegisterRequest("  Alice  ", "  Alice@Example.COM ", "secret-pass-1"));

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users).save(saved.capture());
        AppUser user = saved.getValue();

        assertThat(user.getName()).isEqualTo("Alice");
        assertThat(user.getEmail()).isEqualTo("alice@example.com");
        assertThat(user.getPasswordHash())
                .isNotEqualTo("secret-pass-1")
                .startsWith("$2");
        assertThat(encoder.matches("secret-pass-1", user.getPasswordHash())).isTrue();
        assertThat(encoder.matches("wrong-pass", user.getPasswordHash())).isFalse();

        assertThat(response.user()).isEqualTo(new UserDto(1L, "Alice", "alice@example.com"));
        assertThat(jwt.parseUserId(response.token())).contains(1L);
    }

    @Test
    void registerSaltsEachHashDifferently() {
        when(users.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(users.save(any(AppUser.class))).thenAnswer(inv -> withId(inv.getArgument(0), 1L));
        service.register(new RegisterRequest("A", "a@example.com", "same-password"));
        service.register(new RegisterRequest("B", "b@example.com", "same-password"));

        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users, org.mockito.Mockito.times(2)).save(saved.capture());

        assertThat(saved.getAllValues().get(0).getPasswordHash())
                .isNotEqualTo(saved.getAllValues().get(1).getPasswordHash());
    }

    @Test
    void registerWithDuplicateEmailThrows409() {
        when(users.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(
                new RegisterRequest("Bob", "Taken@Example.com", "secret-pass-1")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already registered")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(users, never()).save(any());
    }

    // ---------- login ----------

    @Test
    void loginWithCorrectCredentialsReturnsToken() {
        AppUser stored = withId(new AppUser("Alice", "alice@example.com", encoder.encode("secret-pass-1")), 9L);
        when(users.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(stored));

        AuthResponse response = service.login(new LoginRequest(" alice@example.com ", "secret-pass-1"));

        assertThat(response.user()).isEqualTo(new UserDto(9L, "Alice", "alice@example.com"));
        assertThat(jwt.parseUserId(response.token())).contains(9L);
    }

    @Test
    void loginWithWrongPasswordThrows401() {
        AppUser stored = withId(new AppUser("Alice", "alice@example.com", encoder.encode("secret-pass-1")), 9L);
        when(users.findByEmailIgnoreCase("alice@example.com")).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.login(new LoginRequest("alice@example.com", "wrong-password")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Wrong email or password")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void loginWithUnknownEmailThrows401WithSameMessage() {
        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("ghost@example.com", "whatever-pass")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Wrong email or password")
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ---------- me ----------

    @Test
    void meReturnsUserDto() {
        AppUser stored = withId(new AppUser("Alice", "alice@example.com", "hash"), 3L);
        when(users.findById(3L)).thenReturn(Optional.of(stored));

        UserDto dto = service.me(3L);

        assertThat(dto).isEqualTo(new UserDto(3L, "Alice", "alice@example.com"));
    }

    @Test
    void meForMissingUserThrows404() {
        when(users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.me(99L))
                .isInstanceOf(NotFoundException.class)
                .extracting(e -> ((ApiException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private static AppUser withId(AppUser user, Long id) {
        user.setId(id);
        return user;
    }
}
