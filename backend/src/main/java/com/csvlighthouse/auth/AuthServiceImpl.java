package com.csvlighthouse.auth;

import com.csvlighthouse.auth.dto.*;
import com.csvlighthouse.auth.entity.AppUser;
import com.csvlighthouse.auth.repository.AppUserRepository;
import com.csvlighthouse.common.exceptions.ConflictException;
import com.csvlighthouse.common.exceptions.NotFoundException;
import com.csvlighthouse.common.exceptions.UnauthorizedException;
import com.csvlighthouse.security.JwtService;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthServiceImpl implements AuthService {

    private final AppUserRepository repo;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthServiceImpl(AppUserRepository repo, PasswordEncoder encoder, JwtService jwt) {
        this.repo = repo;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (repo.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email already registered");
        }
        AppUser user = new AppUser();
        user.setName(req.name().trim());
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(req.password()));
        user = repo.save(user);
        return new AuthResponse(jwt.issueToken(user.getId()), toDto(user));
    }

    @Override
    public AuthResponse login(LoginRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        AppUser user = repo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials");
        }
        return new AuthResponse(jwt.issueToken(user.getId()), toDto(user));
    }

    @Override
    public UserDto me(Long userId) {
        return repo.findById(userId).map(this::toDto)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private UserDto toDto(AppUser u) {
        return new UserDto(u.getId(), u.getName(), u.getEmail(), u.getCreatedAt());
    }
}
