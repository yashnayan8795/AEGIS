package io.aegis.payment.domain;

/** Raw nonempty retained inputs matching V2; support is checked by the executor, not read mapping. */
public record SyntheticPolicy(String version,String scenario,String chosenOutcome) {
    public SyntheticPolicy { if(version==null||version.isEmpty()||scenario==null||scenario.isEmpty()||chosenOutcome==null)throw new IllegalArgumentException("policy inputs required"); }
    public static SyntheticPolicy normal() { return new SyntheticPolicy("AEGIS_SUCCESS_V1","NORMAL_SUCCESS","SUCCEEDED"); }
}
