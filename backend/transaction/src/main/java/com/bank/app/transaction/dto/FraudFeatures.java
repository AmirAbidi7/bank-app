package com.bank.app.transaction.dto;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Feature vector sent to the fraud service's {@code POST /score}.
 *
 * <p>The field names are snake_case because they cross the Java/Python
 * boundary; the fraud service's {@code ScoreRequest} expects exactly these
 * keys.</p>
 */
public record FraudFeatures(
    @JsonProperty("transfer_id") UUID transferId,
    @JsonProperty("sender_account_id") UUID senderAccountId,
    @JsonProperty("recipient_account_id") UUID recipientAccountId,
    BigDecimal amount,
    @JsonProperty("sender_balance") BigDecimal senderBalance,
    @JsonProperty("sender_account_age_days") int senderAccountAgeDays,
    @JsonProperty("hour_of_day") int hourOfDay,
    @JsonProperty("day_of_week") int dayOfWeek,
    @JsonProperty("tx_count_last_24h") int txCountLast24h,
    @JsonProperty("distinct_recipients_last_24h") int distinctRecipientsLast24h,
    @JsonProperty("avg_amount_last_30d") BigDecimal avgAmountLast30d,
    @JsonProperty("is_new_recipient") boolean isNewRecipient,
    @JsonProperty("recipient_balance") BigDecimal recipientBalance) {
}
