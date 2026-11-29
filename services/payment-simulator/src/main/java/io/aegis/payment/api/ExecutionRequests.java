package io.aegis.payment.api;

import io.aegis.payment.application.InvalidRequestException;
import java.util.Set;
import tools.jackson.databind.*;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.json.JsonMapper;

/** Exact JSON integer conversion avoids silent int64 rounding/truncation. */
final class ExecutionRequests {
    record Charge(String purchaseId,String reservationId,long amountMinor,String currency) {}
    record Refund(long amountMinor,String currency,String reasonCode) {}
    private static final ObjectMapper JSON=JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private ExecutionRequests() {}
    static Charge charge(String body) {
        var n=object(body,Set.of("purchaseId","reservationId","amountMinor","currency"));
        return new Charge(text(n,"purchaseId"),text(n,"reservationId"),amount(n),text(n,"currency"));
    }
    static Refund refund(String body) {
        var n=object(body,Set.of("amountMinor","currency","reasonCode"));
        return new Refund(amount(n),text(n,"currency"),text(n,"reasonCode"));
    }
    private static JsonNode object(String body,Set<String> names) {
        try {
            var n=JSON.readTree(body);
            if(n==null||!n.isObject()||n.size()!=names.size()) throw new InvalidRequestException();
            for(var property:n.properties()) if(!names.contains(property.getKey())) throw new InvalidRequestException();
            return n;
        } catch(Exception failure) { throw new InvalidRequestException(); }
    }
    private static String text(JsonNode n,String name) {
        if(n.get(name)==null||!n.get(name).isString()) throw new InvalidRequestException();
        return n.get(name).asText();
    }
    private static long amount(JsonNode n) {
        try {
            if(n.get("amountMinor")==null||!n.get("amountMinor").isNumber()) throw new InvalidRequestException();
            return n.get("amountMinor").decimalValue().longValueExact();
        } catch(Exception failure) { throw new InvalidRequestException(); }
    }
}
