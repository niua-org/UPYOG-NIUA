package org.upyog.family.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AadhaarNumberUtilsTest {

  @Test
  void normalizeToTwelveDigits_handlesMaskedBlankAndInvalidChecksum() {
    assertNull(AadhaarNumberUtils.normalizeToTwelveDigits(null));
    assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("   "));
    assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("XXXXXXXX1234"));
    assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("123456789012"));
    assertEquals("955132249459", AadhaarNumberUtils.normalizeToTwelveDigits("9551 3224 9459"));
    assertTrue(AadhaarNumberUtils.isValidUidaiAadhaar("9551-3224-9459"));
    assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("034567890124"));
  }

  @Test
  void isValidVerhoeff_rejectsNonDigits() {
    assertFalse(AadhaarNumberUtils.isValidVerhoeff(""));
    assertFalse(AadhaarNumberUtils.isValidVerhoeff("12a4"));
    assertTrue(AadhaarNumberUtils.isValidVerhoeff("955132249459"));
  }
}