package com.bank.app.auth.dto;

import java.util.UUID;

public record UserEmailResponse(UUID userId, String email) {
}
