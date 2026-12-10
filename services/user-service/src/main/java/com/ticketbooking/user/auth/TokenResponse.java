package com.ticketbooking.user.auth;

public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
}
