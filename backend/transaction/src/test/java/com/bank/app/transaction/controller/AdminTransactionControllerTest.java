package com.bank.app.transaction.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.bank.app.auth.JwtValidator;
import com.bank.app.transaction.config.SecurityConfig;
import com.bank.app.transaction.dto.AdminTransferResponse;
import com.bank.app.transaction.enums.TransactionStatus;
import com.bank.app.transaction.service.TransactionService;

@WebMvcTest(AdminTransactionController.class)
@Import(SecurityConfig.class)
class AdminTransactionControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private TransactionService transactionService;

  @MockitoBean
  private JwtValidator jwtValidator;

  @MockitoBean
  private RSAPublicKey publicKey;

  private UUID transferId;
  private UUID senderId;
  private UUID recipientId;
  private AdminTransferResponse blockedTransfer;

  @BeforeEach
  void setUp() {
    transferId = UUID.randomUUID();
    senderId = UUID.randomUUID();
    recipientId = UUID.randomUUID();
    blockedTransfer = new AdminTransferResponse(
        transferId,
        new BigDecimal("15000.00"),
        TransactionStatus.FRAUD_BLOCKED,
        senderId,
        recipientId,
        Instant.parse("2026-03-04T10:15:00Z"),
        Instant.parse("2026-03-04T10:15:01Z"),
        0.93,
        List.of("Too many transfers", "Drains balance"),
        "model-v1",
        Instant.parse("2026-03-04T10:15:00Z"));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void listTransfers_asAdmin_returnsFilteredPage() throws Exception {
    when(transactionService.searchTransfers(eq(senderId), eq(TransactionStatus.FRAUD_BLOCKED),
        any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(blockedTransfer), PageRequest.of(0, 10), 1));

    mockMvc.perform(get("/admin/transfers")
            .param("accountId", senderId.toString())
            .param("status", "FRAUD_BLOCKED")
            .param("page", "0")
            .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(transferId.toString()))
        .andExpect(jsonPath("$.content[0].status").value("FRAUD_BLOCKED"))
        .andExpect(jsonPath("$.content[0].senderAccountId").value(senderId.toString()))
        .andExpect(jsonPath("$.content[0].recipientAccountId").value(recipientId.toString()))
        .andExpect(jsonPath("$.content[0].fraudScore").value(0.93))
        .andExpect(jsonPath("$.content[0].fraudReasons[0]").value("Too many transfers"))
        .andExpect(jsonPath("$.content[0].fraudReasons[1]").value("Drains balance"))
        .andExpect(jsonPath("$.content[0].fraudModelVersion").value("model-v1"))
        .andExpect(jsonPath("$.totalElements").value(1));

    verify(transactionService).searchTransfers(eq(senderId), eq(TransactionStatus.FRAUD_BLOCKED),
        argThat(pageable -> pageable.getPageNumber() == 0 && pageable.getPageSize() == 10));
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void listTransfers_withoutFilters_passesNullFilters() throws Exception {
    when(transactionService.searchTransfers(isNull(), isNull(), any(Pageable.class)))
        .thenReturn(Page.empty());

    mockMvc.perform(get("/admin/transfers"))
        .andExpect(status().isOk());

    verify(transactionService).searchTransfers(isNull(), isNull(), any(Pageable.class));
  }

  @Test
  @WithMockUser
  void listTransfers_withoutAdminRole_returns403() throws Exception {
    mockMvc.perform(get("/admin/transfers"))
        .andExpect(status().isForbidden());

    verifyNoInteractions(transactionService);
  }

  @Test
  void listTransfers_unauthenticated_returns401() throws Exception {
    mockMvc.perform(get("/admin/transfers"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void getTransfer_asAdmin_returnsTransfer() throws Exception {
    when(transactionService.getAdminTransferById(transferId)).thenReturn(blockedTransfer);

    mockMvc.perform(get("/admin/transfers/{id}", transferId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(transferId.toString()))
        .andExpect(jsonPath("$.status").value("FRAUD_BLOCKED"))
        .andExpect(jsonPath("$.fraudScore").value(0.93))
        .andExpect(jsonPath("$.fraudReasons").isArray());
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void getTransfer_notFound_returns404() throws Exception {
    when(transactionService.getAdminTransferById(transferId))
        .thenThrow(new IllegalArgumentException("Transfer not found"));

    mockMvc.perform(get("/admin/transfers/{id}", transferId))
        .andExpect(status().isNotFound());
  }

  @Test
  @WithMockUser
  void getTransfer_withoutAdminRole_returns403() throws Exception {
    mockMvc.perform(get("/admin/transfers/{id}", transferId))
        .andExpect(status().isForbidden());

    verifyNoInteractions(transactionService);
  }
}
