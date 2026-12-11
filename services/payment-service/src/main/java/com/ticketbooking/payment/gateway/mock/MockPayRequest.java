package com.ticketbooking.payment.gateway.mock;

import jakarta.validation.constraints.NotBlank;

public class MockPayRequest {

    @NotBlank
    private String outcome;

    private boolean duplicate;

    public String outcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }

    public boolean duplicate() {
        return duplicate;
    }

    public void setDuplicate(boolean duplicate) {
        this.duplicate = duplicate;
    }
}
