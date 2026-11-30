package cn.iocoder.yudao.module.mate.framework.crypto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PhoneCryptoServiceTest {

    @Test
    void rejectsMissingKeyInsteadOfUsingPublicDefault() {
        assertThrows(IllegalArgumentException.class, () -> new PhoneCryptoService(""));
        assertThrows(IllegalArgumentException.class, () -> new PhoneCryptoService("   "));
    }

    @Test
    void ciphertextRoundTripsAndHashIsStable() {
        PhoneCryptoService crypto = new PhoneCryptoService("test-only-secret");

        String cipher = crypto.encrypt("13800000000");

        assertEquals("13800000000", crypto.decrypt(cipher));
        assertNotEquals("13800000000", cipher);
        assertEquals(crypto.hash("13800000000"), crypto.hash("13800000000"));
        assertNotEquals(crypto.hash("13800000000"), crypto.hash("13800000001"));
    }
}
