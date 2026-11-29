package io.aegis.payment.application;

import io.aegis.payment.domain.*;
import org.springframework.stereotype.Component;

/** Versioned pure local interpreter. Test implementations live only in test sources. */
@Component
public class SyntheticExecutor {
    public SyntheticPolicy newChargePolicy() { return SyntheticPolicy.normal(); }
    public SyntheticPolicy newRefundPolicy() { return SyntheticPolicy.normal(); }
    public Payment.State chargeOutcome(SyntheticPolicy retained) {
        requireNormal(retained); return Payment.State.SUCCEEDED;
    }
    public RefundRecord.State refundOutcome(SyntheticPolicy retained) {
        requireNormal(retained); return RefundRecord.State.SUCCEEDED;
    }
    private void requireNormal(SyntheticPolicy retained) {
        if(!SyntheticPolicy.normal().equals(retained)) throw new UnsupportedPolicyException();
    }
    public static class UnsupportedPolicyException extends RuntimeException {}
}
