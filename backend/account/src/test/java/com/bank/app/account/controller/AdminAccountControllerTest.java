package com.bank.app.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.bank.app.account.config.SecurityConfig;
import com.bank.app.account.dto.AdminAccountResponse;
import com.bank.app.account.entity.CashOperation;
import com.bank.app.account.enums.AccountStatus;
import com.bank.app.account.enums.CashOperationStatus;
import com.bank.app.account.enums.CashOperationType;
import com.bank.app.account.repository.CashOperationRepository;
import com.bank.app.account.service.AccountService;
import com.bank.app.auth.JwtValidator;

@WebMvcTest(AdminAccountController.class)
@Import(SecurityConfig.class)
class AdminAccountControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AccountService accountService;

  @MockitoBean
  private CashOperationRepository cashOperationRepository;

  @MockitoBean
  private JwtValidator jwtValidator;

  @MockitoBean
  private RSAPublicKey publicKey;

  private UUID accountId;
  private AdminAccountResponse underReviewAccount;

  @BeforeEach
  void setUp() {
    accountId = UUID.randomUUID();
    underReviewAccount = new AdminAccountResponse(
        accountId,
        UUID.randomUUID(),
        "Checking",
        "4242",
        new BigDecimal("100.00"),
        AccountStatus.UNDER_REVIEW,
        "High fraud score",
        Instant.parse("2026-01-02T03:04:05Z"),
        UUID.randomUUID(),
        Instant.parse("2026-01-01T00:00:00Z"));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void listAccounts_asAdmin_returnsFilteredPage() throws Exception {
    when(accountService.searchAccounts(eq(AccountStatus.UNDER_REVIEW), eq("john"), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(underReviewAccount), PageRequest.of(0, 20), 1));

    mockMvc.perform(get("/admin/accounts")
            .param("status", "UNDER_REVIEW")
            .param("q", "john")
            .param("page", "0")
            .param("size", "20"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(accountId.toString()))
        .andExpect(jsonPath("$.content[0].name").value("Checking"))
        .andExpect(jsonPath("$.content[0].status").value("UNDER_REVIEW"))
        .andExpect(jsonPath("$.content[0].reviewReason").value("High fraud score"))
        .andExpect(jsonPath("$.totalElements").value(1));
  }

  @Test
  @WithMockUser
  void listAccounts_withoutAdminRole_returns403() throws Exception {
    mockMvc.perform(get("/admin/accounts"))
        .andExpect(status().isForbidden());
  }

  @Test
  void listAccounts_unauthenticated_returns401() throws Exception {
    mockMvc.perform(get("/admin/accounts"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void getAccount_asAdmin_returnsAccount() throws Exception {
    when(accountService.getAdminAccount(accountId)).thenReturn(underReviewAccount);

    mockMvc.perform(get("/admin/accounts/{id}", accountId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(accountId.toString()))
        .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
        .andExpect(jsonPath("$.flaggedByTransferId").exists());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void getAccount_notFound_returns404() throws Exception {
    when(accountService.getAdminAccount(accountId)).thenThrow(new IllegalArgumentException("Account not found"));

    mockMvc.perform(get("/admin/accounts/{id}", accountId))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void getCashOperations_asAdmin_returnsPage() throws Exception {
    var operation = new CashOperation();
    operation.setId(UUID.randomUUID());
    operation.setAccountId(accountId);
    operation.setType(CashOperationType.DEPOSIT);
    operation.setAmount(new BigDecimal("25.00"));
    operation.setStatus(CashOperationStatus.COMPLETED);
    when(cashOperationRepository.findByAccountId(eq(accountId), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(operation), PageRequest.of(0, 20), 1));

    mockMvc.perform(get("/admin/accounts/{id}/cash-operations", accountId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(operation.getId().toString()))
        .andExpect(jsonPath("$.content[0].type").value("DEPOSIT"))
        .andExpect(jsonPath("$.totalElements").value(1));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void clearReview_asAdmin_returnsActiveAccount() throws Exception {
    when(accountService.clearReview(accountId)).thenReturn(activeAccount());

    mockMvc.perform(post("/admin/accounts/{id}/clear-review", accountId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.reviewReason").doesNotExist());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void freeze_asAdmin_returnsFrozenAccount() throws Exception {
    when(accountService.adminFreeze(accountId)).thenReturn(responseWithStatus(AccountStatus.FROZEN));

    mockMvc.perform(post("/admin/accounts/{id}/freeze", accountId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FROZEN"));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void unfreeze_asAdmin_returnsActiveAccount() throws Exception {
    when(accountService.adminUnfreeze(accountId)).thenReturn(activeAccount());

    mockMvc.perform(post("/admin/accounts/{id}/unfreeze", accountId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void clearReview_invalidTransition_returns400() throws Exception {
    when(accountService.clearReview(accountId))
        .thenThrow(new IllegalStateException("Account is not under review"));

    mockMvc.perform(post("/admin/accounts/{id}/clear-review", accountId))
        .andExpect(status().isBadRequest());
  }

  private AdminAccountResponse activeAccount() {
    return responseWithStatus(AccountStatus.ACTIVE);
  }

  private AdminAccountResponse responseWithStatus(AccountStatus status) {
    return new AdminAccountResponse(
        accountId,
        underReviewAccount.userId(),
        "Checking",
        "4242",
        new BigDecimal("100.00"),
        status,
        null,
        null,
        null,
        underReviewAccount.createdAt());
  }
}
