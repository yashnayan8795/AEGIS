package io.aegis.payment.application;
import io.aegis.payment.domain.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.*;
class SyntheticExecutorTest {
 final SyntheticExecutor executor=new SyntheticExecutor();
 @Test void normalPolicyIsConstantAndDeterministic(){assertThat(executor.newChargePolicy()).isEqualTo(SyntheticPolicy.normal());assertThat(executor.newRefundPolicy()).isEqualTo(SyntheticPolicy.normal());assertThat(executor.chargeOutcome(SyntheticPolicy.normal())).isEqualTo(Payment.State.SUCCEEDED);assertThat(executor.refundOutcome(SyntheticPolicy.normal())).isEqualTo(RefundRecord.State.SUCCEEDED);}
 @ParameterizedTest @CsvSource({"UNKNOWN,NORMAL_SUCCESS,SUCCEEDED","AEGIS_SUCCESS_V1,UNKNOWN,SUCCEEDED","AEGIS_SUCCESS_V1,NORMAL_SUCCESS,DECLINED","AEGIS_SUCCESS_V1,NORMAL_SUCCESS,FAILED"})
 void unknownOrInconsistentInputsAreNotOutcomes(String version,String scenario,String outcome){var policy=new SyntheticPolicy(version,scenario,outcome);assertThatThrownBy(()->executor.chargeOutcome(policy)).isInstanceOf(SyntheticExecutor.UnsupportedPolicyException.class);assertThatThrownBy(()->executor.refundOutcome(policy)).isInstanceOf(SyntheticExecutor.UnsupportedPolicyException.class);}
 @Test void rawWhitespaceMetadataIsReadableButNeverSupported(){var raw=new SyntheticPolicy(" "," ","SUCCEEDED");assertThat(raw.version()).isEqualTo(" ");assertThatThrownBy(()->executor.chargeOutcome(raw)).isInstanceOf(SyntheticExecutor.UnsupportedPolicyException.class);assertThatThrownBy(()->executor.refundOutcome(raw)).isInstanceOf(SyntheticExecutor.UnsupportedPolicyException.class);}
}
