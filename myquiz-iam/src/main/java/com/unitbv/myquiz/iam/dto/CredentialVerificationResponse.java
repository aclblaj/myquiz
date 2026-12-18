package com.unitbv.myquiz.iam.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CredentialVerificationResponse {
    private boolean valid;
    private Long id;
    private String username;
    private String email;

    public static CredentialVerificationResponse invalid() {
        return new CredentialVerificationResponse(false, null, null, null);
    }

    public static CredentialVerificationResponse valid(Long id, String username, String email) {
        return new CredentialVerificationResponse(true, id, username, email);
    }
}
