package com.github.romanqed.finance.infra;

import com.github.romanqed.finance.core.service.PasswordHasher;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

public final class Pbkdf2PasswordHasher implements PasswordHasher {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 32;

    private static final Base64.Encoder ENCODER = Base64.getEncoder();
    private static final Base64.Decoder DECODER = Base64.getDecoder();

    private final SecureRandom random = new SecureRandom();

    private static byte[] derive(String password, byte[] salt) {
        var spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, HASH_LENGTH * Byte.SIZE);
        try {
            var factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot derive password hash", e);
        } finally {
            spec.clearPassword();
        }
    }

    @Override
    public String hash(String password) {
        Objects.requireNonNull(password, "Password is null");
        var salt = new byte[SALT_LENGTH];
        this.random.nextBytes(salt);
        var hash = derive(password, salt);
        return ENCODER.encodeToString(salt) + ":" + ENCODER.encodeToString(hash);
    }

    @Override
    public boolean verify(String password, String hash) {
        if (password == null || hash == null) {
            return false;
        }
        var parts = hash.split(":", -1);
        if (parts.length != 2) {
            return false;
        }
        byte[] salt;
        byte[] expected;
        try {
            salt = DECODER.decode(parts[0]);
            expected = DECODER.decode(parts[1]);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (salt.length != SALT_LENGTH || expected.length != HASH_LENGTH) {
            return false;
        }
        var actual = derive(password, salt);
        return MessageDigest.isEqual(expected, actual);
    }
}
