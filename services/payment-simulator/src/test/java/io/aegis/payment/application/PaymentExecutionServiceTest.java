package io.aegis.payment.application;
import io.aegis.payment.infrastructure.persistence.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class PaymentExecutionServiceTest {
 final PaymentExecutionTransactions tx=mock(PaymentExecutionTransactions.class);final PaymentFoundationRepository store=mock(PaymentFoundationRepository.class);final PaymentRepository payments=mock(PaymentRepository.class);
 final PaymentExecutionService service=new PaymentExecutionService(tx,store,payments);
 final String id=UUID.randomUUID().toString();
 @ParameterizedTest @ValueSource(strings={"bad","1-1-1-1-1","00000000-0000-0000-0000-00000000000Z"})
 void invalidIdentitiesNeverReachSql(String bad){assertThatThrownBy(()->service.charge(bad,id,id,1,"INR")).isInstanceOf(InvalidRequestException.class);assertThatThrownBy(()->service.charge(id,bad,id,1,"INR")).isInstanceOf(InvalidRequestException.class);assertThatThrownBy(()->service.charge(id,id,bad,1,"INR")).isInstanceOf(InvalidRequestException.class);assertThatThrownBy(()->service.refund(id,bad,1,"INR","RESERVATION_EXPIRED")).isInstanceOf(InvalidRequestException.class);assertThatThrownBy(()->service.findRefund(bad,id)).isInstanceOf(InvalidRequestException.class);verifyNoInteractions(tx,store,payments);}
 @ParameterizedTest @ValueSource(longs={0,-1,Long.MIN_VALUE})
 void invalidAmountsNeverReachSql(long amount){assertThatThrownBy(()->service.charge(id,id,id,amount,"INR")).isInstanceOf(InvalidRequestException.class);assertThatThrownBy(()->service.refund(id,id,amount,"INR","RESERVATION_EXPIRED")).isInstanceOf(InvalidRequestException.class);verifyNoInteractions(tx,store,payments);}
 @ParameterizedTest @ValueSource(strings={"USD","inr",""," INR"})
 void currencyIsExact(String currency){assertThatThrownBy(()->service.charge(id,id,id,1,currency)).isInstanceOf(InvalidRequestException.class);assertThatThrownBy(()->service.refund(id,id,1,currency,"RESERVATION_EXPIRED")).isInstanceOf(InvalidRequestException.class);verifyNoInteractions(tx,store,payments);}
 @Test void deferredRefundReasonCannotBeUsed(){assertThatThrownBy(()->service.refund(id,id,1,"INR","RESERVATION_UNCOMMITTED")).isInstanceOf(InvalidRequestException.class);verifyNoInteractions(tx,store,payments);}
}
