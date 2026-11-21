package com.csvlighthouse.auth;

import com.csvlighthouse.auth.dto.AuthResponse;
import com.csvlighthouse.auth.dto.LoginRequest;
import com.csvlighthouse.auth.dto.RegisterRequest;
import com.csvlighthouse.auth.dto.UserDto;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.common.exceptions.UnauthorizedException;
import com.csvlighthouse.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthServiceImpl(AppUserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email is already registered");
        }
        AppUser saved = users.save(new AppUser(request.name().trim(), email, encoder.encode(request.password())));
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        AppUser user = users.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new UnauthorizedException("Wrong email or password"));
        if (!encoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Wrong email or password");
        }
        return toResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return users.findById(userId).map(AuthServiceImpl::toDto)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private AuthResponse toResponse(AppUser user) {
        return new AuthResponse(jwt.createToken(user.getId(), user.getEmail()), toDto(user));
    }

    static UserDto toDto(AppUser user) {
        return new UserDto(user.getId(), user.getName(), user.getEmail());
    }
}
