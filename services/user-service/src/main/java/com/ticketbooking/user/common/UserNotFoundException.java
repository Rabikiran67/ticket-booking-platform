package com.ticketbooking.user.common;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException() {
        super("Invalid or missing token");
    }
}
