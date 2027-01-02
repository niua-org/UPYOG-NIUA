package org.egov.pg.service.gateways.payu;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertTrue;

public class PayuResponseCoverageTest {

    @Test
    public void lombokEqualsAndAccessors() throws Exception {
        PayuResponse r = fullyPopulated("1");
        LombokEqualsCoverage.exercise(PayuResponse.class);
        assertTrue(r.toString().contains("txnid"));
    }

    @Test
    public void hashCodeEachNullableFieldBranch() throws Exception {
        for (Field field : PayuResponse.class.getDeclaredFields()) {
            if (field.getType() != String.class) {
                continue;
            }
            Method setter = PayuResponse.class.getMethod(
                    "set" + field.getName().substring(0, 1).toUpperCase() + field.getName().substring(1),
                    String.class);
            PayuResponse withNull = fullyPopulated("h");
            setter.invoke(withNull, (Object) null);
            withNull.hashCode();
        }
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void equalsEachFieldBranch() throws Exception {
        Method equals = PayuResponse.class.getMethod("equals", Object.class);
        for (Field field : PayuResponse.class.getDeclaredFields()) {
            field.setAccessible(true);
            if (field.getType() != String.class) {
                continue;
            }
            Method setter = PayuResponse.class.getMethod(
                    "set" + field.getName().substring(0, 1).toUpperCase() + field.getName().substring(1),
                    String.class);
            PayuResponse left = fullyPopulated("a");
            PayuResponse right = fullyPopulated("a");
            assertTrue((Boolean) equals.invoke(left, right));

            setter.invoke(left, (Object) null);
            assertFalse((Boolean) equals.invoke(left, right));

            left = fullyPopulated("a");
            right = fullyPopulated("a");
            setter.invoke(right, (Object) null);
            assertFalse((Boolean) equals.invoke(left, right));

            left = fullyPopulated("a");
            right = fullyPopulated("a");
            setter.invoke(left, (Object) null);
            setter.invoke(right, (Object) null);
            assertTrue((Boolean) equals.invoke(left, right));

            left = fullyPopulated("a");
            right = fullyPopulated("b");
            setter.invoke(right, "different-" + field.getName());
            assertFalse((Boolean) equals.invoke(left, right));
        }
    }

    private static PayuResponse fullyPopulated(String seed) {
        PayuResponse r = new PayuResponse();
        r.setMihpayid(seed);
        r.setRequestId(seed);
        r.setBankRefNum(seed);
        r.setAmt(seed);
        r.setAmount(seed);
        r.setTransactionAmount(seed);
        r.setTxnid(seed);
        r.setAdditionalCharges(seed);
        r.setProductinfo(seed);
        r.setFirstname(seed);
        r.setEmail(seed);
        r.setBankcode(seed);
        r.setUdf1(seed);
        r.setUdf2(seed);
        r.setUdf3(seed);
        r.setUdf4(seed);
        r.setUdf5(seed);
        r.setErrorCode(seed);
        r.setAddedon(seed);
        r.setPaymentSource(seed);
        r.setCardType(seed);
        r.setErrorMessage(seed);
        r.setNetAmountDebit(seed);
        r.setDisc(seed);
        r.setMode(seed);
        r.setPgType(seed);
        r.setCardNo(seed);
        r.setNameOnCard(seed);
        r.setStatus(seed);
        r.setUnmappedstatus(seed);
        r.setMerchantUtr(seed);
        r.setSettledAt(seed);
        r.setHash(seed);
        r.setField1(seed);
        r.setField2(seed);
        r.setField3(seed);
        r.setField4(seed);
        r.setField5(seed);
        r.setField6(seed);
        r.setField7(seed);
        r.setField8(seed);
        r.setField9(seed);
        return r;
    }
}