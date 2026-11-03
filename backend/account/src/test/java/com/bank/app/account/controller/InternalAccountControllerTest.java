package com.bank.app.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.bank.app.account.config.SecurityConfig;
import com.bank.app.account.dto.FlagAccountRequest;
import com.bank.app.account.dto.RiskContextResponse;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.service.AccountService;
import com.bank.app.auth.JwtValidator;

@WebMvcTest(InternalAccountController.class)
@Import(SecurityConfig.class)
class InternalAccountControllerTest {

  private static final String SERVICE_API_KEY = "dev-account-api-key";

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AccountService accountService;

  @MockitoBean
  private JwtValidator jwtValidator;

  @MockitoBean
  private RSAPublicKey publicKey;

  private UUID accountId;
  private UUID transferId;
  private Instant createdAt;

  @BeforeEach
  void setUp() {
    accountId = UUID.randomUUID();
    transferId = UUID.randomUUID();
    createdAt = Instant.parse("2026-01-02T03:04:05Z");
  }

  @Test
  void riskContext_withServiceKey_returnsRiskContext() throws Exception {
    when(accountService.getRiskContext(accountId))
        .thenReturn(new RiskContextResponse(accountId, AccountStatus.UNDER_REVIEW, new BigDecimal("100.00"), createdAt));

    mockMvc.perform(get("/internal/accounts/{id}/risk-context", accountId)
            .header("X-Service-Api-Key", SERVICE_API_KEY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accountId").value(accountId.toString()))
        .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
        .andExpect(jsonPath("$.balance").value(100.0))
        .andExpect(jsonPath("$.createdAt").exists());
  }

  @Test
  void riskContext_withoutCredentials_returns401() throws Exception {
    mockMvc.perform(get("/internal/accounts/{id}/risk-context", accountId))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void riskContext_withInvalidServiceKey_returns401() throws Exception {
    mockMvc.perform(get("/internal/accounts/{id}/risk-context", accountId)
            .header("X-Service-Api-Key", "wrong-key"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void flag_withServiceKey_returns204AndFlagsAccount() throws Exception {
    mockMvc.perform(post("/internal/accounts/{id}/flag", accountId)
            .header("X-Service-Api-Key", SERVICE_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"transferId":"%s","reason":"High fraud score","score":0.92}
                """.formatted(transferId)))
        .andExpect(status().isNoContent());

    verify(accountService).flagAccount(eq(accountId),
        eq(new FlagAccountRequest(transferId, "High fraud score", 0.92)));
  }

  @Test
  void flag_accountNotFound_returns404() throws Exception {
    doThrow(new IllegalArgumentException("Account not found"))
        .when(accountService).flagAccount(eq(accountId), any(FlagAccountRequest.class));

    mockMvc.perform(post("/internal/accounts/{id}/flag", accountId)
            .header("X-Service-Api-Key", SERVICE_API_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"transferId":"%s","reason":"High fraud score","score":0.92}
                """.formatted(transferId)))
        .andExpect(status().isNotFound());
  }
}
