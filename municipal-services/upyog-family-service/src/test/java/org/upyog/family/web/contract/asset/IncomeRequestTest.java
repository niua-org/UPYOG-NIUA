package org.upyog.family.web.contract.asset;

import org.junit.jupiter.api.Test;
import org.upyog.family.domain.model.asset.UserIncome;
import org.upyog.family.web.contract.UserDocument;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IncomeRequestTest {

    @Test
    void resolveIncome_appliesSourceVerificationAndDocumentOverrides() {
        UserIncome nested = new UserIncome();
        IncomeRequest request = IncomeRequest.builder()
                .income(nested)
                .userUuid("u1")
                .incomeId("inc-1")
                .tenantId("pg.citya")
                .sourceOfIncome("SALARY")
                .hasPanCard(true)
                .annualIncome(new BigDecimal("120000"))
                .identifierType("pan")
                .identifierValue("abcde1234f")
                .isVerified(true)
                .verificationSource("OTP")
                .otpVerified(true)
                .salaryProofDocument(UserDocument.builder().id("sal").build())
                .taxProofDocument(UserDocument.builder().id("tax").build())
                .status("active")
                .additionalDetails("meta")
                .build();

        UserIncome resolved = request.resolveIncome();
        assertEquals("u1", resolved.getUserUuid());
        assertEquals("inc-1", resolved.getId());
        assertEquals("pg.citya", resolved.getTenantId());
        assertEquals("SALARY", resolved.getSourceOfIncome());
        assertEquals(Boolean.TRUE, resolved.getHasPanCard());
        assertEquals(new BigDecimal("120000"), resolved.getAnnualIncome());
        assertEquals("PAN", resolved.getIdentifierType());
        assertEquals("ABCDE1234F", resolved.getIdentifierValue());
        assertEquals(Boolean.TRUE, resolved.getIsVerified());
        assertEquals("OTP", resolved.getVerificationSource());
        assertEquals(Boolean.TRUE, resolved.getOtpVerified());
        assertEquals("sal", resolved.getSalaryProofDocument().getId());
        assertEquals("tax", resolved.getTaxProofDocument().getId());
        assertEquals("ACTIVE", resolved.getStatus());
        assertEquals("meta", resolved.getAdditionalDetails());
    }
}
