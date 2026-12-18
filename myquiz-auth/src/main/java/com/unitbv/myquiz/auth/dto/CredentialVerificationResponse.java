package com.unitbv.myquiz.auth.dto;

import lombok.Data;

@Data
public class CredentialVerificationResponse {
    private boolean valid;
    private Long id;
    private String username;
    private String email;
}
