package io.aegis.payment.application;

import io.aegis.payment.domain.*;
import io.aegis.payment.infrastructure.persistence.*;
import org.springframework.stereotype.Service;
import static io.aegis.payment.infrastructure.persistence.PaymentFoundationRepository.Admission;

@Service
public class PaymentExecutionService {
    private final PaymentExecutionTransactions transactions;
    private final PaymentFoundationRepository store;
    private final PaymentRepository payments;
    public PaymentExecutionService(PaymentExecutionTransactions transactions,PaymentFoundationRepository store,PaymentRepository payments) {
        this.transactions=transactions;this.store=store;this.payments=payments;
    }
    public Admission<Payment> charge(String id,String purchase,String reservation,long amount,String currency) {
        var paymentId=RequestIds.parse(id);var purchaseId=RequestIds.parse(purchase);var reservationId=RequestIds.parse(reservation);
        money(amount,currency);return transactions.charge(paymentId,purchaseId,reservationId,amount,currency);
    }
    public Admission<RefundRecord> refund(String payment,String id,long amount,String currency,String reason) {
        var paymentId=RequestIds.parse(payment);var refundId=RequestIds.parse(id);money(amount,currency);
        if(!"RESERVATION_EXPIRED".equals(reason)) throw new InvalidRequestException();
        return transactions.refund(refundId,paymentId,amount,currency,reason);
    }
    public RefundRecord findRefund(String payment,String id) {
        var paymentId=RequestIds.parse(payment);var refundId=RequestIds.parse(id);
        payments.findById(paymentId).orElseThrow(PaymentNotFoundException::new);
        return store.refund(refundId).filter(row->row.paymentId().equals(paymentId)).orElseThrow(RefundNotFoundException::new);
    }
    private void money(long amount,String currency) {
        if(amount<=0||!"INR".equals(currency)) throw new InvalidRequestException();
    }
}
