package com.csvlighthouse.auth.dto;

public record AuthResponse(String token, UserDto user) {
}
