package com.bi3bju.rattlegram_plus;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Rattlegram Plus v1 cryptographic suite (see 协议.txt section 4).
 *
 * AES-256-GCM with PBKDF2-HMAC-SHA256 key derivation.
 *
 * Blob layout (binary payload for modes 17/18/19):
 *   nonce(12) || salt(8) || ciphertext(padTo) || tag(16)
 * Total length = padTo + 36.
 *
 * - Nonce: 12 random bytes per message (full 96-bit entropy).
 * - Salt:  8 random bytes per message, transmitted in the clear,
 *          also passed to GCM as AAD so it is authenticated by the tag.
 * - Key:   PBKDF2-HMAC-SHA256(password, salt, 600000, 32).
 * - Padding: plaintext UTF-8 padded with 0x20 to padTo bytes.
 *          Trailing whitespace is stripped after decryption (lossy).
 *
 * The legacy single-SHA-256 / no-salt / no-AAD implementation has been
 * removed entirely. Only the protocol-defined path remains.
 */
public class CryptoUtils {

    private static final int GCM_NONCE_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 16;
    private static final int SALT_LENGTH = 8;
    private static final int PBKDF2_ITERATIONS = 600_000;
    private static final int KEY_LENGTH_BITS = 256;

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String ALGORITHM = "AES";
    private static final String KDF_ALGORITHM = "PBKDF2WithHmacSHA256";

    /** Fixed overhead of the blob: nonce + salt + tag. */
    private static final int BLOB_OVERHEAD =
            GCM_NONCE_LENGTH + SALT_LENGTH + GCM_TAG_LENGTH; // 36

    private static final SecureRandom RNG = new SecureRandom();

    /**
     * Encrypt plaintext into a fixed-length binary blob for modes 17/18/19.
     *
     * The plaintext is padded with ASCII spaces (0x20) to padTo bytes,
     * then encrypted with AES-256-GCM under a PBKDF2-derived key.
     *
     * @param plain    plaintext (UTF-8)
     * @param password password (UTF-8), must be non-empty
     * @param padTo    plaintext bucket size (49, 92, or 134)
     * @return blob of length padTo + 36, or null on failure
     */
    public static byte[] encryptBytes(String plain, String password, int padTo) {
        if (plain == null || password == null || password.isEmpty() || padTo <= 0) {
            return null;
        }
        try {
            byte[] msg = plain.getBytes(StandardCharsets.UTF_8);
            if (msg.length > padTo) {
                return null;
            }

            // 0x20 padding to the fixed bucket size
            byte[] buf = new byte[padTo];
            System.arraycopy(msg, 0, buf, 0, msg.length);
            for (int i = msg.length; i < padTo; ++i) {
                buf[i] = (byte) 0x20;
            }

            // Per-message random salt (8 bytes) and nonce (12 bytes)
            byte[] salt = new byte[SALT_LENGTH];
            RNG.nextBytes(salt);
            byte[] nonce = new byte[GCM_NONCE_LENGTH];
            RNG.nextBytes(nonce);

            // K = PBKDF2-HMAC-SHA256(password, salt, 600000, 32)
            byte[] key = deriveKey(password, salt);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH * 8, nonce);
            SecretKeySpec secretKey = new SecretKeySpec(key, ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec);
            cipher.updateAAD(salt); // salt is authenticated by the GCM tag

            byte[] ct = cipher.doFinal(buf); // includes 16-byte tag

            // blob = nonce(12) || salt(8) || ct(padTo) || tag(16)
            ByteBuffer out = ByteBuffer.allocate(BLOB_OVERHEAD + padTo);
            out.put(nonce);
            out.put(salt);
            out.put(ct);
            return out.array();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Decrypt a blob produced by {@link #encryptBytes(String, String, int)}.
     *
     * @param blob     blob of length padTo + 36
     * @param password password (UTF-8)
     * @return plaintext with trailing whitespace stripped, or null on failure
     */
    public static String decryptBytes(byte[] blob, String password) {
        if (blob == null || password == null || password.isEmpty()) {
            return null;
        }
        if (blob.length < BLOB_OVERHEAD) {
            return null;
        }
        try {
            ByteBuffer in = ByteBuffer.wrap(blob);

            byte[] nonce = new byte[GCM_NONCE_LENGTH];
            in.get(nonce);
            byte[] salt = new byte[SALT_LENGTH];
            in.get(salt);

            int ctLen = in.remaining(); // includes tag
            byte[] ct = new byte[ctLen];
            in.get(ct);

            byte[] key = deriveKey(password, salt);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH * 8, nonce);
            SecretKeySpec secretKey = new SecretKeySpec(key, ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);
            cipher.updateAAD(salt); // must match encryption AAD

            byte[] plain = cipher.doFinal(ct); // verifies tag

            String s = new String(plain, StandardCharsets.UTF_8);
            int end = s.length();
            while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) {
                --end;
            }
            return s.substring(0, end);
        } catch (Exception e) {
            // Tag mismatch, wrong password, tampered salt, truncated blob, etc.
            return null;
        }
    }

    /** PBKDF2-HMAC-SHA256 with 600,000 iterations, 256-bit output. */
    private static byte[] deriveKey(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF_ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}