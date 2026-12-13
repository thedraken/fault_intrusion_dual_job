package org.uni.lu.messages;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public class DigestMessageFunction {

    private static final Logger log = LoggerFactory.getLogger(DigestMessageFunction.class);

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 is always available in the JDK", e);
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
