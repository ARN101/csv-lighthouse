package com.csvlighthouse.auth;

import com.csvlighthouse.auth.dto.AuthResponse;
import com.csvlighthouse.auth.dto.LoginRequest;
import com.csvlighthouse.auth.dto.RegisterRequest;
import com.csvlighthouse.auth.dto.UserDto;

public interface AuthService {
    AuthResponse register(RegisterRequest request);
    AuthResponse login(LoginRequest request);
    UserDto me(Long userId);
}
