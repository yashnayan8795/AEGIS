package io.aegis.payment.api;
import io.aegis.payment.application.*;
import io.aegis.payment.domain.*;
import io.aegis.payment.infrastructure.persistence.PaymentFoundationRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(PaymentExecutionController.class)
class PaymentExecutionControllerTest {
 @Autowired MockMvc mvc;@MockitoBean PaymentExecutionService service;
 final UUID id=UUID.randomUUID(),purchase=UUID.randomUUID(),reservation=UUID.randomUUID(),refund=UUID.randomUUID();
 String path(){return "/api/v1/payments/"+id;}
 String body(){return "{\"purchaseId\":\""+purchase+"\",\"reservationId\":\""+reservation+"\",\"amountMinor\":200,\"currency\":\"INR\"}";}
 @Test void chargeCreationAndReplayHaveCorrectStatusAndLocation()throws Exception{var row=new Payment(id,purchase,reservation,200,"INR",Payment.State.SUCCEEDED,null,Instant.EPOCH,Instant.EPOCH);when(service.charge(anyString(),anyString(),anyString(),anyLong(),anyString())).thenReturn(new PaymentFoundationRepository.Admission<>(row,true),new PaymentFoundationRepository.Admission<>(row,false));mvc.perform(put(path()).contentType("application/json").content(body())).andExpect(status().isCreated()).andExpect(header().string("Location",path())).andExpect(jsonPath("$.state").value("SUCCEEDED"));mvc.perform(put(path()).contentType("application/json").content(body())).andExpect(status().isOk());}
 @Test void refundWireOmitsPrivateMetadata()throws Exception{var row=new RefundRecord(refund,id,200,"INR","RESERVATION_EXPIRED",RefundRecord.State.SUCCEEDED,SyntheticPolicy.normal(),Instant.EPOCH,Instant.EPOCH);when(service.refund(anyString(),anyString(),anyLong(),anyString(),anyString())).thenReturn(new PaymentFoundationRepository.Admission<>(row,true));mvc.perform(put(path()+"/refunds/"+refund).contentType("application/json").content("{\"amountMinor\":200,\"currency\":\"INR\",\"reasonCode\":\"RESERVATION_EXPIRED\"}")).andExpect(status().isCreated()).andExpect(header().string("Location",path()+"/refunds/"+refund)).andExpect(jsonPath("$.policy").doesNotExist()).andExpect(jsonPath("$.reasonCode").doesNotExist());}
 @ParameterizedTest @ValueSource(strings={"null","[]","{}","{","{\"purchaseId\":null,\"reservationId\":\"r\",\"amountMinor\":1,\"currency\":\"INR\"}"})
 void invalidJsonCannotCallApplication(String body)throws Exception{mvc.perform(put(path()).contentType("application/json").content(body)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));verifyNoInteractions(service);}
 @ParameterizedTest @ValueSource(strings={"0.1","1.0000000000000000001","9223372036854775808","-9223372036854775809","\"200\"","true","null"})
 void noFractionRoundingOverflowOrCoercion(String value)throws Exception{mvc.perform(put(path()).contentType("application/json").content(body().replace(":200",":"+value))).andExpect(status().isBadRequest());verifyNoInteractions(service);}
 @ParameterizedTest @ValueSource(strings={"outcome","declineCode","policy","scenario","chosenOutcome"})
 void callersCannotChooseOutcomes(String name)throws Exception{mvc.perform(put(path()).contentType("application/json").content(body().replace("}",",\""+name+"\":\"SUCCEEDED\"}"))).andExpect(status().isBadRequest());verifyNoInteractions(service);}
 @Test void maximumExactAmountAndEquivalentIntegerEncodingReachApplication()throws Exception{var row=new Payment(id,purchase,reservation,Long.MAX_VALUE,"INR",Payment.State.SUCCEEDED,null,Instant.EPOCH,Instant.EPOCH);when(service.charge(anyString(),anyString(),anyString(),eq(Long.MAX_VALUE),anyString())).thenReturn(new PaymentFoundationRepository.Admission<>(row,true));mvc.perform(put(path()).contentType("application/json").content(body().replace(":200",":9223372036854775807"))).andExpect(status().isCreated()).andExpect(jsonPath("$.amountMinor").value(Long.MAX_VALUE));assertThatIntegerAmount();}
 void assertThatIntegerAmount(){org.assertj.core.api.Assertions.assertThat(ExecutionRequests.charge(body().replace(":200",":200.0")).amountMinor()).isEqualTo(200);}
 @Test void unsupportedMediaTypeIs415()throws Exception{mvc.perform(put(path()).contentType("text/plain").content(body())).andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));}
 @Test void reliableConflictCodesAndSanitizedUnknownError()throws Exception{when(service.charge(anyString(),anyString(),anyString(),anyLong(),anyString())).thenThrow(new PaymentFoundationRepository.PayloadConflict("PAYMENT_ID_REUSED"));mvc.perform(put(path()).contentType("application/json").content(body())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_ID_REUSED"));doThrow(new IllegalStateException("SELECT password")).when(service).charge(anyString(),anyString(),anyString(),anyLong(),anyString());mvc.perform(put(path()).contentType("application/json").content(body())).andExpect(status().isInternalServerError()).andExpect(jsonPath("$.detail").value("An unexpected error occurred."));}
 @Test void duplicatePropertiesAndTrailingDocumentsAreInvalid()throws Exception{mvc.perform(put(path()).contentType("application/json").content(body().replace("}",",\"currency\":\"INR\"}"))).andExpect(status().isBadRequest());mvc.perform(put(path()).contentType("application/json").content(body()+" {}" )).andExpect(status().isBadRequest());verifyNoInteractions(service);}
}
