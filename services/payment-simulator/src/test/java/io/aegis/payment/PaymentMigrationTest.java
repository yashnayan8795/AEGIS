package io.aegis.payment;

import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.*;

@Testcontainers
class PaymentMigrationTest {
 @Container static final PostgreSQLContainer DB=new PostgreSQLContainer("postgres:17.11");
 Flyway version(String schema,String target){var config=Flyway.configure().dataSource(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword()).schemas(schema).defaultSchema(schema);if(target!=null)config.target(target);return config.load();}
 Connection connection(String schema)throws SQLException{var c=DriverManager.getConnection(DB.getJdbcUrl(),DB.getUsername(),DB.getPassword());try(var s=c.createStatement()){s.execute("SET search_path TO "+schema);}return c;}
 List<String> snapshots(String schema)throws Exception{var all=new ArrayList<String>();try(var c=connection(schema);var s=c.createStatement()){for(String table:List.of("payment","charge_policy","refund"))try(var r=s.executeQuery("SELECT row_to_json(t)::text FROM "+table+" t ORDER BY 1")){while(r.next())all.add(r.getString(1));}}return all;}
 @Test void v3PreservesLegacyPendingAndTerminalChargeRefundAndPolicy()throws Exception{
  String schema="d_upgrade";version(schema,"2").migrate();
  try(var c=connection(schema);var s=c.createStatement()){
   s.execute("INSERT INTO payment VALUES ('11111111-1111-4111-8111-111111111111','11111111-1111-4111-8111-111111111112','11111111-1111-4111-8111-111111111113',200,'INR','PENDING',NULL,'2026-10-24T00:00:00Z','2026-10-24T00:00:00Z'),('22222222-2222-4222-8222-222222222221','22222222-2222-4222-8222-222222222222','22222222-2222-4222-8222-222222222223',200,'INR','SUCCEEDED',NULL,'2026-10-24T00:00:00Z','2026-10-24T00:00:01Z')");
   s.execute("INSERT INTO charge_policy VALUES ('22222222-2222-4222-8222-222222222221','AEGIS_SUCCESS_V1','NORMAL_SUCCESS','SUCCEEDED')");
   s.execute("INSERT INTO refund VALUES ('33333333-3333-4333-8333-333333333331','22222222-2222-4222-8222-222222222221',200,'INR','RESERVATION_EXPIRED','SUCCEEDED','AEGIS_SUCCESS_V1','NORMAL_SUCCESS','SUCCEEDED','2026-10-24T00:00:02Z','2026-10-24T00:00:03Z')");
  }
  var before=snapshots(schema);var upgraded=version(schema,null);upgraded.migrate();upgraded.validate();assertThat(Arrays.stream(upgraded.info().applied()).filter(m->m.getVersion()!=null).count()).isEqualTo(3);assertThat(snapshots(schema)).isEqualTo(before);
  try(var c=connection(schema);var s=c.createStatement()){
   assertThatThrownBy(()->s.execute("UPDATE payment SET updated_at=updated_at+interval '1 second' WHERE state='SUCCEEDED'")).isInstanceOf(SQLException.class);
   assertThatThrownBy(()->s.execute("UPDATE refund SET updated_at=updated_at+interval '1 second'")).isInstanceOf(SQLException.class);
  }
 }
}
