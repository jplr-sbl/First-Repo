package dev.folderseal;

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;

final class Seal {
    private static final byte[] CONTEXT = "dev.folderseal/archive/v1".getBytes(StandardCharsets.US_ASCII);
    static byte[] key() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
    static void transfer(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[65536];
        int count;
        while ((count = in.read(buf)) != -1) out.write(buf, 0, count);
    }
    static String safeName(String name) throws IOException {
        if (name == null || name.trim().isEmpty() || name.equals(".") || name.equals("..")
            || name.contains("/") || name.contains("\\") || name.indexOf(0) >= 0)
            throw new IOException("Invalid document name");
        return name;
    }
    private static AesGcmHkdfStreaming primitive(byte[] key) throws GeneralSecurityException {
        if (key.length != 32) throw new InvalidKeyException("Expected a 256-bit key");
        return new AesGcmHkdfStreaming(key, "HmacSha256", 32, 65536, 0);
    }
    static void encrypt(byte[] key, String name, InputStream in, OutputStream out) throws Exception {
        try (DataOutputStream data = new DataOutputStream(primitive(key).newEncryptingStream(out, CONTEXT))) {
            data.writeUTF(safeName(name));
            transfer(in, data);
        }
    }
    static String decrypt(byte[] key, InputStream in, OutputStream staging) throws Exception {
        try (DataInputStream data = new DataInputStream(primitive(key).newDecryptingStream(in, CONTEXT))) {
            String name = safeName(data.readUTF());
            transfer(data, staging);
            return name;
        }
    }
}
