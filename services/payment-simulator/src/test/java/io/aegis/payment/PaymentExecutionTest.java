package io.aegis.payment;

import io.aegis.payment.application.*;
import io.aegis.payment.domain.*;
import io.aegis.payment.infrastructure.persistence.*;
import java.net.URI;
import java.net.http.*;
import java.sql.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PaymentExecutionTest {
 @Container static final PostgreSQLContainer DB=new PostgreSQLContainer("postgres:17.11").withDatabaseName("aegis_payment");
 static final SyntheticPolicy DECLINE=new SyntheticPolicy("DECLINE_V1","TEST_ONLY","DECLINED");
 static final SyntheticPolicy FAIL=new SyntheticPolicy("REFUND_FAIL_V1","TEST_ONLY","FAILED");
 /** Explicitly loaded test bean, inaccessible through production JSON, headers, profiles or environment. */
 static class TestPolicy extends SyntheticExecutor {
  final AtomicReference<SyntheticPolicy> newCharge=new AtomicReference<>(SyntheticPolicy.normal()),newRefund=new AtomicReference<>(SyntheticPolicy.normal());
  final AtomicInteger charges=new AtomicInteger(),refunds=new AtomicInteger();
  @Override public SyntheticPolicy newChargePolicy(){return newCharge.get();}
  @Override public SyntheticPolicy newRefundPolicy(){return newRefund.get();}
  @Override public Payment.State chargeOutcome(SyntheticPolicy p){charges.incrementAndGet();return p.equals(DECLINE)?Payment.State.DECLINED:super.chargeOutcome(p);}
  @Override public RefundRecord.State refundOutcome(SyntheticPolicy p){refunds.incrementAndGet();return p.equals(FAIL)?RefundRecord.State.FAILED:super.refundOutcome(p);}
  void reset(){newCharge.set(SyntheticPolicy.normal());newRefund.set(SyntheticPolicy.normal());charges.set(0);refunds.set(0);}
 }
 @TestConfiguration(proxyBeanMethods=false) static class Policies {
  @Bean @Primary TestPolicy testPolicy(){return new TestPolicy();}
 }
 ConfigurableApplicationContext first,second;
 final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
 final ObjectMapper json=JsonMapper.builder().build();
 static Connection owner()throws SQLException{return DriverManager.getConnection(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());}
 static void sql(String value)throws SQLException{try(var c=owner();var s=c.createStatement()){s.execute(value);}}
 @BeforeAll void start()throws Exception{
  Flyway.configure().dataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword()).load().migrate();
  sql("CREATE ROLE payment_writer LOGIN PASSWORD 'test-only-password'; REVOKE ALL ON DATABASE aegis_payment FROM PUBLIC; GRANT CONNECT ON DATABASE aegis_payment TO payment_writer; REVOKE ALL ON SCHEMA public FROM PUBLIC; GRANT USAGE ON SCHEMA public TO payment_writer; GRANT SELECT,INSERT ON payment,charge_policy,refund TO payment_writer; GRANT UPDATE(state,decline_code,updated_at) ON payment TO payment_writer; GRANT UPDATE(state,updated_at) ON refund TO payment_writer");
  sql("CREATE DATABASE other_service");sql("REVOKE ALL ON DATABASE other_service FROM PUBLIC");first=startInstance();second=startInstance();
 }
 ConfigurableApplicationContext startInstance(){return new SpringApplicationBuilder(PaymentApplication.class,Policies.class).run(
  "--server.port=0","--spring.main.banner-mode=off","--logging.level.root=WARN",
  "--spring.datasource.url="+DB.getJdbcUrl(),"--spring.datasource.username=payment_writer","--spring.datasource.password=test-only-password",
  "--spring.flyway.url="+DB.getJdbcUrl(),"--spring.flyway.user="+DB.getUsername(),"--spring.flyway.password="+DB.getPassword());}
 @AfterAll void close(){if(first!=null)first.close();if(second!=null)second.close();http.close();}
 TestPolicy policy(ConfigurableApplicationContext app){return app.getBean(TestPolicy.class);}
 @BeforeEach void reset()throws Exception{sql("TRUNCATE payment CASCADE");policy(first).reset();policy(second).reset();}
 String base(ConfigurableApplicationContext app){return "http://localhost:"+((WebServerApplicationContext)app).getWebServer().getPort()+"/api/v1/payments/";}
 String chargeBody(UUID purchase,UUID reservation,long amount){return "{\"purchaseId\":\""+purchase+"\",\"reservationId\":\""+reservation+"\",\"amountMinor\":"+amount+",\"currency\":\"INR\"}";}
 String refundBody(long amount){return "{\"amountMinor\":"+amount+",\"currency\":\"INR\",\"reasonCode\":\"RESERVATION_EXPIRED\"}";}
 HttpResponse<String> request(ConfigurableApplicationContext app,String path,String method,String body)throws Exception{
  var b=HttpRequest.newBuilder(URI.create(base(app)+path)).timeout(Duration.ofSeconds(20));if(body!=null)b.header("Content-Type","application/json");
  return http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 HttpResponse<String> charge(ConfigurableApplicationContext app,UUID id,UUID purchase,UUID reservation,long amount)throws Exception{return request(app,id.toString(),"PUT",chargeBody(purchase,reservation,amount));}
 HttpResponse<String> refund(ConfigurableApplicationContext app,UUID payment,UUID id,long amount)throws Exception{return request(app,payment+"/refunds/"+id,"PUT",refundBody(amount));}
 UUID successful()throws Exception{var id=UUID.randomUUID();var r=charge(first,id,UUID.randomUUID(),UUID.randomUUID(),200);assertThat(r.statusCode()).as(r.body()).isEqualTo(201);return id;}
 JsonNode node(HttpResponse<String> r){return json.readTree(r.body());}
 void error(HttpResponse<String> r,int status,String code){assertThat(r.statusCode()).as(r.body()).isEqualTo(status);assertThat(node(r).get("code").asText()).isEqualTo(code);assertThat(node(r).get("status").asInt()).isEqualTo(status);assertThat(r.body()).doesNotContain("jdbc:","password","SELECT ","PSQLException");}
 long count(String table)throws SQLException{try(var c=owner();var s=c.createStatement();var r=s.executeQuery("SELECT count(*) FROM "+table)){r.next();return r.getLong(1);}}
 Payment pending(UUID id,UUID purchase,UUID reservation,SyntheticPolicy retained){return first.getBean(PaymentFoundationRepository.class).admitCharge(id,purchase,reservation,200,"INR",retained);}
 RefundRecord pendingRefund(UUID parent,UUID id,SyntheticPolicy retained){return first.getBean(PaymentFoundationRepository.class).admitRefund(id,parent,200,"INR","RESERVATION_EXPIRED",retained);}
 void waiting(int count){await().pollInterval(Duration.ofMillis(20)).atMost(Duration.ofSeconds(10)).until(()->{try(var c=owner();var s=c.createStatement();var r=s.executeQuery("SELECT count(*) FROM pg_stat_activity WHERE usename='payment_writer' AND wait_event_type='Lock'")){r.next();return r.getInt(1)>=count;}});}
 List<HttpResponse<String>> race(String gateSql,Callable<HttpResponse<String>> a,Callable<HttpResponse<String>> b)throws Exception{
  var ready=new CountDownLatch(2);var go=new CountDownLatch(1);
  try(var gate=owner();var pool=Executors.newFixedThreadPool(2)){
   gate.setAutoCommit(false);try(var s=gate.createStatement()){s.execute(gateSql);}
   var f1=pool.submit(()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new AssertionError();return a.call();});var f2=pool.submit(()->{ready.countDown();if(!go.await(10,TimeUnit.SECONDS))throw new AssertionError();return b.call();});
   try{assertThat(ready.await(10,TimeUnit.SECONDS)).isTrue();go.countDown();waiting(2);gate.commit();return List.of(f1.get(25,TimeUnit.SECONDS),f2.get(25,TimeUnit.SECONDS));}finally{go.countDown();gate.rollback();}
  }
 }
 @Test void chargeCreationReplayConflictAndPolicyAreDurable()throws Exception{
  var id=UUID.randomUUID();var purchase=UUID.randomUUID();var reservation=UUID.randomUUID();var r=charge(first,id,purchase,reservation,200);
  assertThat(r.statusCode()).as(r.body()).isEqualTo(201);assertThat(r.headers().firstValue("Location")).contains("/api/v1/payments/"+id);assertThat(node(r).get("state").asText()).isEqualTo("SUCCEEDED");assertThat(node(r).get("declineCode").isNull()).isTrue();
  assertThat(first.getBean(PaymentFoundationRepository.class).policy(id)).contains(SyntheticPolicy.normal());
  policy(second).newCharge.set(DECLINE);var replay=charge(second,id,purchase,reservation,200);assertThat(replay.statusCode()).isEqualTo(200);assertThat(node(replay)).isEqualTo(node(r));assertThat(policy(second).charges.get()).isZero();
  error(charge(second,id,purchase,reservation,201),409,"PAYMENT_ID_REUSED");error(charge(second,UUID.randomUUID(),purchase,reservation,200),409,"PURCHASE_PAYMENT_EXISTS");assertThat(count("payment")).isEqualTo(1);assertThat(count("charge_policy")).isEqualTo(1);
 }
 @ParameterizedTest @ValueSource(booleans={false,true})
 void concurrentSamePaymentIdentity(boolean conflict)throws Exception{
  var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();var responses=race("LOCK TABLE payment IN SHARE MODE",()->charge(first,id,p,r,200),()->charge(second,id,p,r,conflict?201:200));
  assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201,conflict?409:200);assertThat(count("payment")).isEqualTo(1);assertThat(count("charge_policy")).isEqualTo(1);assertThat(policy(first).charges.get()+policy(second).charges.get()).isEqualTo(1);
  if(conflict)error(responses.stream().filter(x->x.statusCode()==409).findFirst().orElseThrow(),409,"PAYMENT_ID_REUSED");else assertThat(node(responses.get(0))).isEqualTo(node(responses.get(1)));
 }
 @Test void concurrentDifferentPaymentIdsForPurchase()throws Exception{var p=UUID.randomUUID();var r=UUID.randomUUID();var responses=race("LOCK TABLE payment IN SHARE MODE",()->charge(first,UUID.randomUUID(),p,r,200),()->charge(second,UUID.randomUUID(),p,r,200));assertThat(responses).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201,409);error(responses.stream().filter(x->x.statusCode()==409).findFirst().orElseThrow(),409,"PURCHASE_PAYMENT_EXISTS");assertThat(count("payment")).isEqualTo(1);}
 @Test void testOnlyDeclineIsBusinessOutcomeNotHttpFailure()throws Exception{policy(first).newCharge.set(DECLINE);var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();var response=charge(first,id,p,r,200);assertThat(response.statusCode()).isEqualTo(201);assertThat(node(response).get("state").asText()).isEqualTo("DECLINED");assertThat(node(response).get("declineCode").asText()).isEqualTo("SIMULATED_DECLINE");assertThat(node(charge(second,id,p,r,200))).isEqualTo(node(response));}
 @Test void pendingGetDoesNotResolveAndMatchingPutUsesRetainedPolicy()throws Exception{var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();pending(id,p,r,DECLINE);assertThat(node(request(first,id.toString(),"GET",null)).get("state").asText()).isEqualTo("PENDING");assertThat(policy(first).charges.get()).isZero();var resolved=charge(first,id,p,r,200);assertThat(resolved.statusCode()).isEqualTo(200);assertThat(node(resolved).get("state").asText()).isEqualTo("DECLINED");assertThat(policy(first).charges.get()).isEqualTo(1);}
 @Test void concurrentPendingChargeResolution()throws Exception{var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();pending(id,p,r,SyntheticPolicy.normal());var responses=race("SELECT payment_id FROM payment FOR UPDATE",()->charge(first,id,p,r,200),()->charge(second,id,p,r,200));assertThat(responses).extracting(HttpResponse::statusCode).containsOnly(200);assertThat(node(responses.get(0))).isEqualTo(node(responses.get(1)));assertThat(policy(first).charges.get()+policy(second).charges.get()).isEqualTo(1);}
 @ParameterizedTest @ValueSource(strings={"missing","unknown","inconsistent","blank"})
 void unsupportedPendingPolicyIsNeverReplaced(String kind)throws Exception{
  var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();
  if(kind.equals("missing"))sql("INSERT INTO payment VALUES ('"+id+"','"+p+"','"+r+"',200,'INR','PENDING',NULL,clock_timestamp(),clock_timestamp())");
  else pending(id,p,r,kind.equals("blank")?new SyntheticPolicy(" "," ","SUCCEEDED"):kind.equals("unknown")?new SyntheticPolicy("UNKNOWN","OTHER","SUCCEEDED"):new SyntheticPolicy("AEGIS_SUCCESS_V1","NORMAL_SUCCESS","DECLINED"));
  var before=node(request(first,id.toString(),"GET",null));error(charge(second,id,p,r,200),500,"INTERNAL_ERROR");assertThat(node(request(first,id.toString(),"GET",null))).isEqualTo(before);assertThat(count("charge_policy")).isEqualTo(kind.equals("missing")?0:1);
 }
 @Test void fullRefundCreationReplayAndOriginalChargeRemainStable()throws Exception{
  var payment=successful();var charge=node(request(first,payment.toString(),"GET",null));var id=UUID.randomUUID();var created=refund(first,payment,id,200);
  assertThat(created.statusCode()).as(created.body()).isEqualTo(201);assertThat(created.headers().firstValue("Location")).contains("/api/v1/payments/"+payment+"/refunds/"+id);assertThat(node(created).get("state").asText()).isEqualTo("SUCCEEDED");assertThat(created.body()).doesNotContain("policy","scenario","reasonCode");
  policy(second).newRefund.set(FAIL);var replay=refund(second,payment,id,200);assertThat(replay.statusCode()).isEqualTo(200);assertThat(node(replay)).isEqualTo(node(created));assertThat(policy(second).refunds.get()).isZero();assertThat(node(request(second,payment+"/refunds/"+id,"GET",null))).isEqualTo(node(created));assertThat(node(request(first,payment.toString(),"GET",null))).isEqualTo(charge);
  error(refund(second,payment,id,201),409,"REFUND_ID_REUSED");error(refund(second,payment,UUID.randomUUID(),200),409,"PAYMENT_REFUND_EXISTS");assertThat(count("refund")).isEqualTo(1);
 }
 @Test void wrongFullAmountAndUnknownParentHaveDistinctErrors()throws Exception{var p=successful();error(refund(first,p,UUID.randomUUID(),199),409,"REFUND_AMOUNT_MISMATCH");error(refund(first,UUID.randomUUID(),UUID.randomUUID(),200),404,"PAYMENT_NOT_FOUND");assertThat(count("refund")).isZero();}
 @ParameterizedTest @ValueSource(booleans={false,true})
 void pendingAndDeclinedChargesCannotRefund(boolean decline)throws Exception{var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();pending(id,p,r,decline?DECLINE:SyntheticPolicy.normal());if(decline)charge(first,id,p,r,200);error(refund(first,id,UUID.randomUUID(),200),409,"PAYMENT_NOT_SUCCEEDED");assertThat(count("refund")).isZero();}
 @Test void wrongParentCannotExposeOrRebindRefund()throws Exception{var p=successful();var other=successful();var id=UUID.randomUUID();refund(first,p,id,200);error(request(first,other+"/refunds/"+id,"GET",null),404,"REFUND_NOT_FOUND");error(request(first,UUID.randomUUID()+"/refunds/"+id,"GET",null),404,"PAYMENT_NOT_FOUND");error(refund(first,other,id,200),409,"REFUND_ID_REUSED");assertThat(count("refund")).isEqualTo(1);}
 @ParameterizedTest @ValueSource(booleans={false,true})
 void concurrentRefundsForSameParent(boolean differentIds)throws Exception{var p=successful();var id=UUID.randomUUID();var results=race("SELECT payment_id FROM payment FOR UPDATE",()->refund(first,p,id,200),()->refund(second,p,differentIds?UUID.randomUUID():id,200));assertThat(results).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201,differentIds?409:200);assertThat(count("refund")).isEqualTo(1);assertThat(policy(first).refunds.get()+policy(second).refunds.get()).isEqualTo(1);if(differentIds)error(results.stream().filter(x->x.statusCode()==409).findFirst().orElseThrow(),409,"PAYMENT_REFUND_EXISTS");}
 @Test void concurrentSameRefundIdWithConflictingPayload()throws Exception{var p=successful();var id=UUID.randomUUID();var results=race("SELECT payment_id FROM payment FOR UPDATE",()->refund(first,p,id,200),()->refund(second,p,id,201));assertThat(results.get(0).statusCode()).isEqualTo(201);assertThat(results.get(1).statusCode()).isEqualTo(409);assertThat(node(results.get(1)).get("code").asText()).isIn("REFUND_AMOUNT_MISMATCH","REFUND_ID_REUSED");assertThat(count("refund")).isEqualTo(1);}
 @Test void differentParentsCannotShareRefundIdentity()throws Exception{var a=successful();var b=successful();var id=UUID.randomUUID();var results=race("SELECT payment_id FROM payment FOR UPDATE",()->refund(first,a,id,200),()->refund(second,b,id,200));assertThat(results).extracting(HttpResponse::statusCode).containsExactlyInAnyOrder(201,409);error(results.stream().filter(x->x.statusCode()==409).findFirst().orElseThrow(),409,"REFUND_ID_REUSED");assertThat(count("refund")).isEqualTo(1);}
 @Test void terminalFailedRefundCannotRestartOrUseAnotherId()throws Exception{var p=successful();policy(first).newRefund.set(FAIL);var id=UUID.randomUUID();var failed=refund(first,p,id,200);assertThat(failed.statusCode()).isEqualTo(201);assertThat(node(failed).get("state").asText()).isEqualTo("FAILED");assertThat(node(refund(second,p,id,200))).isEqualTo(node(failed));assertThat(policy(second).refunds.get()).isZero();error(refund(second,p,UUID.randomUUID(),200),409,"PAYMENT_REFUND_EXISTS");assertThat(node(request(first,p.toString(),"GET",null)).get("state").asText()).isEqualTo("SUCCEEDED");}
 @Test void pendingRefundGetAndConcurrentResolution()throws Exception{var p=successful();var id=UUID.randomUUID();pendingRefund(p,id,FAIL);assertThat(node(request(first,p+"/refunds/"+id,"GET",null)).get("state").asText()).isEqualTo("PENDING");assertThat(policy(first).refunds.get()).isZero();var results=race("SELECT payment_id FROM payment FOR UPDATE",()->refund(first,p,id,200),()->refund(second,p,id,200));assertThat(results).extracting(HttpResponse::statusCode).containsOnly(200);assertThat(node(results.get(0))).isEqualTo(node(results.get(1)));assertThat(node(results.get(0)).get("state").asText()).isEqualTo("FAILED");assertThat(policy(first).refunds.get()+policy(second).refunds.get()).isEqualTo(1);}
 @ParameterizedTest @ValueSource(strings={"UNKNOWN"," "})
 void unsupportedRefundPolicyRemainsPending(String version)throws Exception{var p=successful();var id=UUID.randomUUID();pendingRefund(p,id,new SyntheticPolicy(version,"OTHER","FAILED"));var before=node(request(first,p+"/refunds/"+id,"GET",null));error(refund(first,p,id,200),500,"INTERNAL_ERROR");assertThat(node(request(second,p+"/refunds/"+id,"GET",null))).isEqualTo(before);}
 @Test void retainedPolicyAndResultsSurviveContextRestartAndNewChoice()throws Exception{var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();pending(id,p,r,DECLINE);var paid=successful();var refundId=UUID.randomUUID();pendingRefund(paid,refundId,FAIL);second.close();second=startInstance();policy(second).newCharge.set(new SyntheticPolicy("CHANGED_TEST_DEFAULT","OTHER","SUCCEEDED"));policy(second).newRefund.set(new SyntheticPolicy("CHANGED_TEST_DEFAULT","OTHER","SUCCEEDED"));assertThat(node(charge(second,id,p,r,200)).get("state").asText()).isEqualTo("DECLINED");assertThat(node(refund(second,paid,refundId,200)).get("state").asText()).isEqualTo("FAILED");var chargeBefore=node(request(second,id.toString(),"GET",null));var refundBefore=node(request(second,paid+"/refunds/"+refundId,"GET",null));second.close();second=startInstance();assertThat(node(request(second,id.toString(),"GET",null))).isEqualTo(chargeBefore);assertThat(node(request(second,paid+"/refunds/"+refundId,"GET",null))).isEqualTo(refundBefore);}
 @Test void maximumAmountAndBackwardsClockDoNotRegressUpdatedAt()throws Exception{var id=UUID.randomUUID();var response=charge(first,id,UUID.randomUUID(),UUID.randomUUID(),Long.MAX_VALUE);assertThat(response.statusCode()).isEqualTo(201);assertThat(node(response).get("amountMinor").asLong()).isEqualTo(Long.MAX_VALUE);assertThat(refund(first,id,UUID.randomUUID(),Long.MAX_VALUE).statusCode()).isEqualTo(201);var pendingId=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();pending(pendingId,p,r,SyntheticPolicy.normal());sql("UPDATE payment SET updated_at='9998-01-01T00:00:00Z' WHERE payment_id='"+pendingId+"'");assertThat(node(charge(first,pendingId,p,r,200)).get("updatedAt").asText()).isEqualTo("9998-01-01T00:00:00Z");var refundId=UUID.randomUUID();pendingRefund(pendingId,refundId,SyntheticPolicy.normal());sql("UPDATE refund SET updated_at='9998-01-01T00:00:00Z' WHERE refund_id='"+refundId+"'");assertThat(node(refund(first,pendingId,refundId,200)).get("updatedAt").asText()).isEqualTo("9998-01-01T00:00:00Z");}
 @ParameterizedTest @ValueSource(strings={"payment","refund"})
 void terminalMetadataCannotBeRewrittenEvenByOwner(String table)throws Exception{var p=successful();if(table.equals("refund"))refund(first,p,UUID.randomUUID(),200);assertThatThrownBy(()->sql("UPDATE "+table+" SET updated_at=updated_at+interval '1 second'" )).isInstanceOf(SQLException.class);assertThatThrownBy(()->sql("UPDATE "+table+" SET state='PENDING'" )).isInstanceOf(SQLException.class);}
 @Test void restrictedRuntimeCannotMutateIdentityPolicyOrOtherDatabase()throws Exception{try(var c=DriverManager.getConnection(DB.getJdbcUrl(),"payment_writer","test-only-password");var s=c.createStatement()){for(String q:List.of("DELETE FROM payment","TRUNCATE refund","CREATE TABLE forbidden(id int)","UPDATE payment SET amount_minor=1","UPDATE refund SET reason_code='RESERVATION_EXPIRED'","UPDATE charge_policy SET scenario='OTHER'","SELECT * FROM flyway_schema_history"))assertThatThrownBy(()->s.execute(q)).isInstanceOf(SQLException.class);}assertThatThrownBy(()->DriverManager.getConnection(DB.getJdbcUrl().replace("/aegis_payment","/other_service"),"payment_writer","test-only-password")).isInstanceOf(SQLException.class);}
 @ParameterizedTest @ValueSource(strings={"policy","charge","refund_insert","refund_resolve"})
 void sqlFailureRollsBackEntireNormalAdmission(String stage)throws Exception{
  var payment=stage.startsWith("refund")?successful():UUID.randomUUID();var refund=UUID.randomUUID();var purchase=UUID.randomUUID();var reservation=UUID.randomUUID();
  String table=stage.equals("policy")?"charge_policy":stage.startsWith("refund")?"refund":"payment";
  String event=stage.equals("policy")||stage.equals("refund_insert")?"INSERT":"UPDATE";
  sql("CREATE FUNCTION test_abort() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test-only secret SQL'; END $$; CREATE TRIGGER test_abort AFTER "+event+" ON "+table+" FOR EACH ROW EXECUTE FUNCTION test_abort()");
  try{error(stage.startsWith("refund")?refund(first,payment,refund,200):charge(first,payment,purchase,reservation,200),500,"INTERNAL_ERROR");assertThat(count("refund")).isZero();assertThat(count("payment")).isEqualTo(stage.startsWith("refund")?1:0);assertThat(count("charge_policy")).isEqualTo(stage.startsWith("refund")?1:0);}finally{sql("DROP TRIGGER test_abort ON "+table+"; DROP FUNCTION test_abort()");}
  assertThat((stage.startsWith("refund")?refund(second,payment,refund,200):charge(second,payment,purchase,reservation,200)).statusCode()).isEqualTo(201);
 }
 @ParameterizedTest @ValueSource(booleans={false,true})
 void uncommittedPendingIsNotExposedByNormalExecution(boolean isRefund)throws Exception{
  var id=UUID.randomUUID();var payment=isRefund?successful():id;var p=UUID.randomUUID();var r=UUID.randomUUID();
  String table=isRefund?"refund":"charge_policy";
  sql("CREATE FUNCTION test_gate() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN PERFORM pg_advisory_xact_lock(170013); RETURN NEW; END $$; CREATE TRIGGER test_gate AFTER INSERT ON "+table+" FOR EACH ROW EXECUTE FUNCTION test_gate()");
  try(var gate=owner();var pool=Executors.newSingleThreadExecutor()){
   try(var q=gate.createStatement()){q.execute("SELECT pg_advisory_lock(170013)");}
   var future=pool.submit(()->isRefund?refund(first,payment,id,200):charge(first,id,p,r,200));
   try{waiting(1);error(request(second,isRefund?payment+"/refunds/"+id:id.toString(),"GET",null),404,isRefund?"REFUND_NOT_FOUND":"PAYMENT_NOT_FOUND");assertThat(future.isDone()).isFalse();}
   finally{try(var q=gate.createStatement()){q.execute("SELECT pg_advisory_unlock(170013)");}}
   var result=future.get(20,TimeUnit.SECONDS);assertThat(result.statusCode()).isEqualTo(201);assertThat(node(result).get("state").asText()).isEqualTo("SUCCEEDED");
  }finally{sql("DROP TRIGGER test_gate ON "+table+"; DROP FUNCTION test_gate()");}
 }
 @ParameterizedTest @ValueSource(booleans={false,true})
 void lostAcknowledgementReplaysOriginalDurableOutcome(boolean isRefund)throws Exception{
  var id=UUID.randomUUID();var payment=isRefund?successful():id;var p=UUID.randomUUID();var r=UUID.randomUUID();var committed=new CompletableFuture<HttpResponse<String>>();
  var proxy=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("localhost",0),0);
  proxy.createContext("/execute",exchange->{try{committed.complete(isRefund?refund(first,payment,id,200):charge(first,id,p,r,200));}catch(Exception failure){committed.completeExceptionally(failure);}finally{exchange.close();}});proxy.start();
  try{assertThatThrownBy(()->http.send(HttpRequest.newBuilder(URI.create("http://localhost:"+proxy.getAddress().getPort()+"/execute")).timeout(Duration.ofSeconds(10)).PUT(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString())).isInstanceOf(java.io.IOException.class);var established=committed.get(15,TimeUnit.SECONDS);assertThat(established.statusCode()).isEqualTo(201);var replay=isRefund?refund(second,payment,id,200):charge(second,id,p,r,200);assertThat(replay.statusCode()).isEqualTo(200);assertThat(node(replay)).isEqualTo(node(established));assertThat(count(isRefund?"refund":"payment")).isEqualTo(1);}finally{proxy.stop(0);}
 }
 @Test void onlyFourApprovedPaymentRoutesAreRegistered(){
  var mapping=first.getBean(org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class).getHandlerMethods();var routes=new HashSet<String>();mapping.forEach((route,handler)->{if(handler.getBeanType().getPackageName().startsWith("io.aegis.payment"))for(var path:route.getPatternValues())for(var verb:route.getMethodsCondition().getMethods())routes.add(verb+" "+path);});
  assertThat(routes).containsExactlyInAnyOrder("GET /api/v1/payments/{paymentId}","PUT /api/v1/payments/{paymentId}","PUT /api/v1/payments/{paymentId}/refunds/{refundId}","GET /api/v1/payments/{paymentId}/refunds/{refundId}");
 }
 @Test void exportActualResponsesForSchemaValidation()throws Exception{
  var rows=new ArrayList<Map<String,Object>>();var p=successful();rows.add(Map.of("schema","Payment","body",node(request(first,p.toString(),"GET",null))));
  var refundId=UUID.randomUUID();rows.add(Map.of("schema","Refund","body",node(refund(first,p,refundId,200))));
  var id=UUID.randomUUID();var purchase=UUID.randomUUID();var reservation=UUID.randomUUID();pending(id,purchase,reservation,DECLINE);rows.add(Map.of("schema","Payment","body",node(request(first,id.toString(),"GET",null))));rows.add(Map.of("schema","Payment","body",node(charge(second,id,purchase,reservation,200))));
  var paid=successful();var failedId=UUID.randomUUID();pendingRefund(paid,failedId,FAIL);rows.add(Map.of("schema","Refund","body",node(request(first,paid+"/refunds/"+failedId,"GET",null))));rows.add(Map.of("schema","Refund","body",node(refund(second,paid,failedId,200))));
  for(var problem:List.of(refund(first,p,refundId,201),request(first,UUID.randomUUID().toString(),"GET",null),request(first,"bad","GET",null)))rows.add(Map.of("schema","Problem","body",node(problem)));
  java.nio.file.Files.writeString(java.nio.file.Path.of("target/payment-contract-samples.json"),json.writeValueAsString(rows));
 }
 @ParameterizedTest @ValueSource(strings={"USD","inr",""})
 void invalidCurrencyIs400BeforeBusinessEligibility(String currency)throws Exception{var payment=successful();error(request(first,UUID.randomUUID().toString(),"PUT",chargeBody(UUID.randomUUID(),UUID.randomUUID(),200).replace("INR",currency)),400,"INVALID_REQUEST");error(request(first,payment+"/refunds/"+UUID.randomUUID(),"PUT",refundBody(200).replace("INR",currency)),400,"INVALID_REQUEST");assertThat(count("refund")).isZero();}
 @Test void invalidIdsAmountsAndReasonAreRejectedOverHttp()throws Exception{error(request(first,"1-1-1-1-1","PUT",chargeBody(UUID.randomUUID(),UUID.randomUUID(),200)),400,"INVALID_REQUEST");error(charge(first,UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),0),400,"INVALID_REQUEST");error(charge(first,UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),-1),400,"INVALID_REQUEST");error(request(first,UUID.randomUUID()+"/refunds/bad","GET",null),400,"INVALID_REQUEST");error(request(first,UUID.randomUUID()+"/refunds/"+UUID.randomUUID(),"PUT",refundBody(200).replace("RESERVATION_EXPIRED","RESERVATION_UNCOMMITTED")),400,"INVALID_REQUEST");assertThat(count("payment")).isZero();}
 @Test void terminalReplayWithMissingPolicyRemainsReadCompatible()throws Exception{var id=UUID.randomUUID();var p=UUID.randomUUID();var r=UUID.randomUUID();sql("INSERT INTO payment VALUES ('"+id+"','"+p+"','"+r+"',200,'INR','SUCCEEDED',NULL,'2026-10-24T00:00:00Z','2026-10-24T00:00:01Z')");var before=node(request(first,id.toString(),"GET",null));var replay=charge(second,id,p,r,200);assertThat(replay.statusCode()).isEqualTo(200);assertThat(node(replay)).isEqualTo(before);assertThat(count("charge_policy")).isZero();assertThat(policy(second).charges.get()).isZero();}
}
