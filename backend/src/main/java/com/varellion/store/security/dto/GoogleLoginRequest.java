package com.varellion.store.security.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoogleLoginRequest {

    @NotBlank(message = "Google ID token is required")
    private String idToken;

    // Optional local account password required only when linking to an unverified local account
    private String password;

    public GoogleLoginRequest(String idToken) {
        this.idToken = idToken;
    }
}
