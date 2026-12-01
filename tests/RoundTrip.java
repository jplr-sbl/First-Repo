package dev.folderseal;
import java.io.*;
import java.util.*;
public class RoundTrip {
    static byte[] seal(byte[] key,byte[] plain) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Seal.encrypt(key,"旅行.jpg",new ByteArrayInputStream(plain),out);
        return out.toByteArray();
    }
    static void reject(byte[] key,byte[] data) throws Exception {
        try { Seal.decrypt(key,new ByteArrayInputStream(data),new ByteArrayOutputStream()); }
        catch (IOException expected) { return; }
        throw new AssertionError("Invalid file accepted");
    }
    public static void main(String[] args) throws Exception {
        byte[] key = Seal.key();
        for (int length : new int[]{0,1,65535,65536,65537,4000000}) {
            byte[] plain = new byte[length];
            new Random(123).nextBytes(plain);
            byte[] data = seal(key,plain);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            String name = Seal.decrypt(key,new ByteArrayInputStream(data),out);
            if (!name.equals("旅行.jpg") || !Arrays.equals(plain,out.toByteArray())) throw new AssertionError();
            if (Arrays.equals(data,seal(key,plain))) throw new AssertionError("Repeated ciphertext");
            reject(Seal.key(),data);
            reject(key,Arrays.copyOf(data,data.length-1));
            reject(key,Arrays.copyOf(data,data.length+1));
            data[data.length/2] ^= 1; reject(key,data);
        }
        System.out.println("Round-trip and tamper tests passed.");
    }
}
