package org.egov.pg.models;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum TransactionType {
    @JsonProperty("Debit")
    DEBIT,
    @JsonProperty("Credit")
    CREDIT
}
