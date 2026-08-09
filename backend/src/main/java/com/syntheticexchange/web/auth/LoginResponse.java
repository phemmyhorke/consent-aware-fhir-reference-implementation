package com.syntheticexchange.web.auth;

public record LoginResponse(String token, AuthUserResponse user) {
}
