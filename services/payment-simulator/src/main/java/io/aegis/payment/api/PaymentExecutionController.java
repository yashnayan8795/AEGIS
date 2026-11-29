package io.aegis.payment.api;

import io.aegis.payment.application.PaymentExecutionService;
import io.aegis.payment.domain.Payment;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class PaymentExecutionController {
    private final PaymentExecutionService service;
    public PaymentExecutionController(PaymentExecutionService service) { this.service=service; }
    @PutMapping(value="/api/v1/payments/{paymentId}",consumes="application/json",produces="application/json")
    public ResponseEntity<Payment> charge(@PathVariable String paymentId,@RequestBody String body) {
        var request=ExecutionRequests.charge(body);
        var result=service.charge(paymentId,request.purchaseId(),request.reservationId(),request.amountMinor(),request.currency());
        return result.created()?ResponseEntity.created(URI.create("/api/v1/payments/"+result.value().paymentId())).body(result.value()):ResponseEntity.ok(result.value());
    }
    @PutMapping(value="/api/v1/payments/{paymentId}/refunds/{refundId}",consumes="application/json",produces="application/json")
    public ResponseEntity<RefundResponse> refund(@PathVariable String paymentId,@PathVariable String refundId,@RequestBody String body) {
        var request=ExecutionRequests.refund(body);
        var result=service.refund(paymentId,refundId,request.amountMinor(),request.currency(),request.reasonCode());
        var response=RefundResponse.from(result.value());
        return result.created()?ResponseEntity.created(URI.create("/api/v1/payments/"+response.paymentId()+"/refunds/"+response.refundId())).body(response):ResponseEntity.ok(response);
    }
    @GetMapping(value="/api/v1/payments/{paymentId}/refunds/{refundId}",produces="application/json")
    public RefundResponse getRefund(@PathVariable String paymentId,@PathVariable String refundId) {
        return RefundResponse.from(service.findRefund(paymentId,refundId));
    }
}
