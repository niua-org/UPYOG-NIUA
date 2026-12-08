package org.egov.dx.adapter.vendor.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Inbound DTO matching the Razorpay / RBI IFSC directory response payload.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
@JsonIgnoreProperties(ignoreUnknown = true)
public class VendorIfscResponse {

    /** 11-character RBI IFSC code. */
    @JsonProperty("IFSC")
    @JsonAlias({"ifsc"})
    private String ifsc;

    /** Official bank name. */
    @JsonProperty("BANK")
    @JsonAlias({"bank"})
    private String bank;

    /** 4-character bank code prefix. */
    @JsonProperty("BANKCODE")
    @JsonAlias({"bankCode", "bank_code"})
    private String bankCode;

    /** Branch name. */
    @JsonProperty("BRANCH")
    @JsonAlias({"branch"})
    private String branch;

    /** Branch postal address. */
    @JsonProperty("ADDRESS")
    @JsonAlias({"address"})
    private String address;

    /** Branch city. */
    @JsonProperty("CITY")
    @JsonAlias({"city"})
    private String city;

    /** Branch district. */
    @JsonProperty("DISTRICT")
    @JsonAlias({"district"})
    private String district;

    /** Branch state or union territory. */
    @JsonProperty("STATE")
    @JsonAlias({"state"})
    private String state;

    /** RBI clearing centre name. */
    @JsonProperty("CENTRE")
    @JsonAlias({"centre", "center"})
    private String centre;

    /** 9-digit MICR code. */
    @JsonProperty("MICR")
    @JsonAlias({"micr"})
    private String micr;

    /** Branch contact telephone number. */
    @JsonProperty("CONTACT")
    @JsonAlias({"contact"})
    private String contact;

    /** Unified Payments Interface (UPI) availability flag. */
    @JsonProperty("UPI")
    @JsonAlias({"upi"})
    private Boolean upi;

    /** Real Time Gross Settlement (RTGS) availability flag. */
    @JsonProperty("RTGS")
    @JsonAlias({"rtgs"})
    private Boolean rtgs;

    /** National Electronic Funds Transfer (NEFT) availability flag. */
    @JsonProperty("NEFT")
    @JsonAlias({"neft"})
    private Boolean neft;

    /** Immediate Payment Service (IMPS) availability flag. */
    @JsonProperty("IMPS")
    @JsonAlias({"imps"})
    private Boolean imps;

    /** SWIFT BIC code. */
    @JsonProperty("SWIFT")
    @JsonAlias({"swift"})
    private String swift;

    /** ISO 3166-2 subdivision code (e.g. {@code IN-DL}). */
    @JsonProperty("ISO3166")
    @JsonAlias({"iso3166"})
    private String iso3166;

    /** Internal error code populated when upstream reports 404 Not Found. */
    private String errorCode;

    /** Human-readable error message when IFSC is not found or vendor fails. */
    private String errorMessage;
}
