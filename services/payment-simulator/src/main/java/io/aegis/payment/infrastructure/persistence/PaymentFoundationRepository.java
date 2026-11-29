package io.aegis.payment.infrastructure.persistence;

import io.aegis.payment.application.PaymentNotFoundException;
import io.aegis.payment.domain.*;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
public class PaymentFoundationRepository {
    public record Admission<T>(T value, boolean created) {}
    /** Classified from committed identity/payload observations, never from a generic SQL error. */
    public static class AdmissionConflict extends DataIntegrityViolationException {
        private final String code;
        public AdmissionConflict(String code) { super(code); this.code=code; }
        public String code() { return code; }
    }
    public static class PayloadConflict extends RuntimeException {
        private final String code;
        public PayloadConflict(String code) { this.code=code; }
        public String code() { return code; }
    }
    private final JdbcClient jdbc;
    private final PaymentRepository payments;
    public PaymentFoundationRepository(JdbcClient jdbc,PaymentRepository payments) { this.jdbc=jdbc; this.payments=payments; }

    public Optional<SyntheticPolicy> policy(UUID id) {
        return jdbc.sql("SELECT * FROM charge_policy WHERE payment_id=:id").param("id",id)
            .query((r,n)->new SyntheticPolicy(r.getString("policy_version"),r.getString("scenario"),r.getString("chosen_outcome"))).optional();
    }
    /** Retained B storage-only primitive; execution uses the result variant inside its enclosing transaction. */
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Payment admitCharge(UUID id,UUID purchase,UUID reservation,long amount,String currency,SyntheticPolicy policy) {
        var row=chargeAdmission(id,purchase,reservation,amount,currency,()->policy).value();
        if(row.state()==Payment.State.PENDING && policy(id).isEmpty())
            throw new IllegalStateException("Unresolved legacy policy requires investigation");
        return row;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Admission<Payment> chargeAdmission(UUID id,UUID purchase,UUID reservation,long amount,String currency,Supplier<SyntheticPolicy> choose) {
        var inserted=jdbc.sql("""
            WITH moment AS MATERIALIZED (SELECT clock_timestamp() AS at)
            INSERT INTO payment(payment_id,purchase_id,reservation_id,amount_minor,currency,state,decline_code,created_at,updated_at)
            SELECT :id,:purchase,:reservation,:amount,:currency,'PENDING',NULL,at,at FROM moment
            ON CONFLICT DO NOTHING RETURNING payment_id
            """).param("id",id).param("purchase",purchase).param("reservation",reservation).param("amount",amount).param("currency",currency).query(UUID.class).optional();
        // Separate READ COMMITTED statement sees a committed winner after either unique-index wait.
        if(jdbc.sql("SELECT payment_id FROM payment WHERE payment_id=:id FOR UPDATE").param("id",id).query(UUID.class).optional().isEmpty())
            throw new AdmissionConflict("PURCHASE_PAYMENT_EXISTS");
        var row=payments.findById(id).orElseThrow();
        if(!row.purchaseId().equals(purchase)||!row.reservationId().equals(reservation)||row.amountMinor()!=amount||!row.currency().equals(currency))
            throw new PayloadConflict("PAYMENT_ID_REUSED");
        if(inserted.isPresent()) {
            var policy=choose.get(); // Pure local selection only, after immutable identity arbitration.
            jdbc.sql("INSERT INTO charge_policy(payment_id,policy_version,scenario,chosen_outcome) VALUES (:id,:version,:scenario,:outcome)")
                .param("id",id).param("version",policy.version()).param("scenario",policy.scenario()).param("outcome",policy.chosenOutcome()).update();
        }
        return new Admission<>(row,inserted.isPresent());
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public RefundRecord admitRefund(UUID id,UUID payment,long amount,String currency,String reason,SyntheticPolicy policy) {
        return refundAdmission(id,payment,amount,currency,reason,()->policy).value();
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public Admission<RefundRecord> refundAdmission(UUID id,UUID payment,long amount,String currency,String reason,Supplier<SyntheticPolicy> choose) {
        if(jdbc.sql("SELECT payment_id FROM payment WHERE payment_id=:id FOR UPDATE").param("id",payment).query(UUID.class).optional().isEmpty())
            throw new PaymentNotFoundException();
        // Parent before refund. Never lock another parent's refund on a global-ID conflict.
        var existing=refund(id);
        if(existing.isPresent()) return existingRefund(existing.get(),payment,amount,currency,reason);
        if(jdbc.sql("SELECT refund_id FROM refund WHERE payment_id=:id").param("id",payment).query(UUID.class).optional().isPresent())
            throw new AdmissionConflict("PAYMENT_REFUND_EXISTS");
        var parent=payments.findById(payment).orElseThrow();
        if(parent.state()!=Payment.State.SUCCEEDED) throw new AdmissionConflict("PAYMENT_NOT_SUCCEEDED");
        if(parent.amountMinor()!=amount||!parent.currency().equals(currency)) throw new AdmissionConflict("REFUND_AMOUNT_MISMATCH");
        var policy=choose.get();
        var inserted=jdbc.sql("""
            WITH moment AS MATERIALIZED (SELECT clock_timestamp() AS at)
            INSERT INTO refund(refund_id,payment_id,amount_minor,currency,reason_code,state,policy_version,scenario,chosen_outcome,created_at,updated_at)
            SELECT :id,:payment,:amount,:currency,:reason,'PENDING',:version,:scenario,:outcome,at,at FROM moment
            ON CONFLICT DO NOTHING RETURNING refund_id
            """).param("id",id).param("payment",payment).param("amount",amount).param("currency",currency).param("reason",reason)
            .param("version",policy.version()).param("scenario",policy.scenario()).param("outcome",policy.chosenOutcome()).query(UUID.class).optional();
        if(inserted.isEmpty()) return existingRefund(refund(id).orElseThrow(),payment,amount,currency,reason);
        return new Admission<>(refund(id).orElseThrow(),true);
    }
    private Admission<RefundRecord> existingRefund(RefundRecord row,UUID payment,long amount,String currency,String reason) {
        if(!row.paymentId().equals(payment)||row.amountMinor()!=amount||!row.currency().equals(currency)||!row.reasonCode().equals(reason))
            throw new PayloadConflict("REFUND_ID_REUSED");
        // Parent lock already serializes its refund; retain explicit row lock for pending resolution.
        jdbc.sql("SELECT refund_id FROM refund WHERE refund_id=:id FOR UPDATE").param("id",row.refundId()).query(UUID.class).single();
        return new Admission<>(refund(row.refundId()).orElseThrow(),false);
    }
    public Optional<RefundRecord> refund(UUID id) {
        return jdbc.sql("SELECT * FROM refund WHERE refund_id=:id").param("id",id).query((r,n)->new RefundRecord(
            r.getObject("refund_id",UUID.class),r.getObject("payment_id",UUID.class),r.getLong("amount_minor"),r.getString("currency"),r.getString("reason_code"),
            RefundRecord.State.valueOf(r.getString("state")),new SyntheticPolicy(r.getString("policy_version"),r.getString("scenario"),r.getString("chosen_outcome")),
            r.getObject("created_at",OffsetDateTime.class).toInstant(),r.getObject("updated_at",OffsetDateTime.class).toInstant())).optional();
    }
}
