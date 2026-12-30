package com.ruoyi.common.core.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class HotelSensitiveDataMaskerTest
{
    @Test
    void masksPhoneIdCardEmailAndBankCard()
    {
        String masked = HotelSensitiveDataMasker.mask(
                "phone=13812345678 email=zhangsan@example.com id=110101199001011234 card=6222021234567890123");
        assertTrue(masked.contains("138****5678"));
        assertTrue(masked.contains("z***@example.com"));
        assertTrue(masked.contains("110101********1234"));
        assertTrue(masked.contains("6222********0123"));
        assertFalse(masked.contains("13812345678"));
        assertFalse(masked.contains("zhangsan@example.com"));
    }

    @Test
    void keepsNullEmptyAndPlainText()
    {
        assertNull(HotelSensitiveDataMasker.mask(null));
        assertEquals("", HotelSensitiveDataMasker.mask(""));
        assertEquals("tenantId=1001 action=READ", HotelSensitiveDataMasker.mask("tenantId=1001 action=READ"));
    }
}
