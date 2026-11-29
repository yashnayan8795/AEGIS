package io.aegis.payment.api;

import io.aegis.payment.domain.RefundRecord;
import java.time.Instant;
import java.util.UUID;

/** Deliberately excludes private policy and retained reason metadata. */
public record RefundResponse(UUID refundId,UUID paymentId,long amountMinor,String currency,RefundRecord.State state,Instant createdAt,Instant updatedAt) {
    static RefundResponse from(RefundRecord row) {
        return new RefundResponse(row.refundId(),row.paymentId(),row.amountMinor(),row.currency(),row.state(),row.createdAt(),row.updatedAt());
    }
}
