package com.bi3bju.rattlegram_plus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

public class CryptoUtilsTest {
    private static final String PASSWORD = "correct horse battery staple";

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; ++i)
            sb.append(c);
        return sb.toString();
    }

    @Test
    public void everyBucketHasTheExpectedBlobLengthAndRoundTrips() {
        int[] buckets = {49, 92, 134};
        for (int padTo : buckets) {
            String plain = repeat('A', padTo);
            byte[] blob = CryptoUtils.encryptBytes(plain, PASSWORD, padTo);
            assertNotNull(blob);
            assertEquals(padTo + 36, blob.length);
            assertEquals(plain, CryptoUtils.decryptBytes(blob, PASSWORD));
        }
    }

    @Test
    public void shortMessagesArePaddedToTheBucket() {
        byte[] blob = CryptoUtils.encryptBytes("hi", PASSWORD, 49);
        assertNotNull(blob);
        assertEquals(85, blob.length);
        assertEquals("hi", CryptoUtils.decryptBytes(blob, PASSWORD));
    }

    @Test
    public void unicodeRoundTrips() {
        String plain = "Test 📍 location";
        byte[] blob = CryptoUtils.encryptBytes(plain, PASSWORD, 49);
        assertNotNull(blob);
        assertEquals(plain, CryptoUtils.decryptBytes(blob, PASSWORD));
    }

    @Test
    public void wrongPasswordAndTruncatedBlobFail() {
        byte[] blob = CryptoUtils.encryptBytes("message", PASSWORD, 49);
        assertNotNull(blob);
        assertNull(CryptoUtils.decryptBytes(blob, "wrong password"));
        assertNull(CryptoUtils.decryptBytes(new byte[84], PASSWORD));
        assertNull(CryptoUtils.decryptBytes(null, PASSWORD));
        assertNull(CryptoUtils.decryptBytes(blob, ""));
    }

    @Test
    public void plaintextLongerThanTheBucketIsRejected() {
        assertNull(CryptoUtils.encryptBytes(repeat('A', 50), PASSWORD, 49));
        assertNull(CryptoUtils.encryptBytes("text", "", 49));
    }

    @Test
    public void ciphertextDoesNotContainThePlainText() {
        String plain = "secret message";
        byte[] blob = CryptoUtils.encryptBytes(plain, PASSWORD, 49);
        assertNotNull(blob);
        byte[] needle = plain.getBytes(StandardCharsets.UTF_8);
        outer:
        for (int i = 0; i <= blob.length - needle.length; ++i) {
            for (int j = 0; j < needle.length; ++j)
                if (blob[i + j] != needle[j])
                    continue outer;
            throw new AssertionError("plaintext found in ciphertext");
        }
    }
}
