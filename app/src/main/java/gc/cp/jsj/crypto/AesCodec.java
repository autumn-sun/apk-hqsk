package gc.cp.jsj.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** CryptoJS raw-key AES-CBC: base64(ciphertext) followed by a 16-letter IV. */
public final class AesCodec {
    private static final String IV_CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public AesCodec(byte[] keyBytes) {
        if (keyBytes.length != 16 && keyBytes.length != 24 && keyBytes.length != 32) {
            throw new IllegalArgumentException("Invalid AES key size");
        }
        key = new SecretKeySpec(keyBytes.clone(), "AES");
    }

    public String encode(String json) throws GeneralSecurityException {
        StringBuilder iv = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            iv.append(IV_CHARACTERS.charAt(random.nextInt(IV_CHARACTERS.length())));
        }
        Cipher cipher = cipher(Cipher.ENCRYPT_MODE, iv.toString());
        return Base64.getEncoder().encodeToString(cipher.doFinal(json.getBytes(StandardCharsets.UTF_8))) + iv;
    }

    public String decode(String encoded) throws GeneralSecurityException {
        if (encoded == null || encoded.length() <= 16) {
            throw new GeneralSecurityException("AES response is empty or missing its IV");
        }
        String iv = encoded.substring(encoded.length() - 16);
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded.substring(0, encoded.length() - 16));
            return new String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(bytes), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException error) {
            throw new GeneralSecurityException("Invalid AES response encoding", error);
        }
    }

    private Cipher cipher(int mode, String iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(mode, key, new IvParameterSpec(iv.getBytes(StandardCharsets.UTF_8)));
        return cipher;
    }
}
