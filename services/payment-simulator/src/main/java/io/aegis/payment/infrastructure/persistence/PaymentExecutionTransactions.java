package io.aegis.payment.infrastructure.persistence;

import io.aegis.payment.application.SyntheticExecutor;
import io.aegis.payment.domain.*;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import static io.aegis.payment.infrastructure.persistence.PaymentFoundationRepository.Admission;

@Repository
public class PaymentExecutionTransactions {
    private static final Logger LOG=LoggerFactory.getLogger(PaymentExecutionTransactions.class);
    private final PaymentFoundationRepository store;
    private final PaymentRepository payments;
    private final JdbcClient jdbc;
    private final SyntheticExecutor executor;
    public PaymentExecutionTransactions(PaymentFoundationRepository store,PaymentRepository payments,JdbcClient jdbc,SyntheticExecutor executor) {
        this.store=store;this.payments=payments;this.jdbc=jdbc;this.executor=executor;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Admission<Payment> charge(UUID id,UUID purchase,UUID reservation,long amount,String currency) {
        var admitted=store.chargeAdmission(id,purchase,reservation,amount,currency,executor::newChargePolicy);
        var row=admitted.value();
        if(row.state()!=Payment.State.PENDING) return admitted;
        try {
            var retained=store.policy(id).orElseThrow(SyntheticExecutor.UnsupportedPolicyException::new);
            var outcome=executor.chargeOutcome(retained);
            if(outcome!=Payment.State.SUCCEEDED&&outcome!=Payment.State.DECLINED) throw new SyntheticExecutor.UnsupportedPolicyException();
            int changed=jdbc.sql("""
                UPDATE payment SET state=:state,decline_code=:decline,
                    updated_at=GREATEST(created_at,updated_at,clock_timestamp())
                WHERE payment_id=:id AND state='PENDING'
                """).param("id",id).param("state",outcome.name()).param("decline",outcome==Payment.State.DECLINED?"SIMULATED_DECLINE":null).update();
            if(changed!=1) throw new IllegalStateException("Lost locked charge transition");
        } catch(SyntheticExecutor.UnsupportedPolicyException failure) {
            LOG.error("CHARGE_POLICY_UNRESOLVED operationId={}; pending result retained",id);throw failure;
        }
        return new Admission<>(payments.findById(id).orElseThrow(),admitted.created());
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Admission<RefundRecord> refund(UUID id,UUID payment,long amount,String currency,String reason) {
        var admitted=store.refundAdmission(id,payment,amount,currency,reason,executor::newRefundPolicy);
        if(admitted.value().state()!=RefundRecord.State.PENDING) return admitted;
        try {
            var outcome=executor.refundOutcome(admitted.value().policy());
            if(outcome!=RefundRecord.State.SUCCEEDED&&outcome!=RefundRecord.State.FAILED) throw new SyntheticExecutor.UnsupportedPolicyException();
            int changed=jdbc.sql("""
                UPDATE refund SET state=:state,updated_at=GREATEST(created_at,updated_at,clock_timestamp())
                WHERE refund_id=:id AND state='PENDING'
                """).param("id",id).param("state",outcome.name()).update();
            if(changed!=1) throw new IllegalStateException("Lost locked refund transition");
        } catch(SyntheticExecutor.UnsupportedPolicyException failure) {
            LOG.error("REFUND_POLICY_UNRESOLVED operationId={}; pending result retained",id);throw failure;
        }
        return new Admission<>(store.refund(id).orElseThrow(),admitted.created());
    }
}
