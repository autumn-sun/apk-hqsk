package com.phoenix.utils;

import java.io.ByteArrayOutputStream;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.Cipher;

/**
 * RSA加密工具类
 * 支持分段加密，可以处理超过2048字节的内容
 *
 * <p>
 * 移动端和WEB端的混合加密(RSA和AES)
 * <p>
 * 流程：
 * <p>
 * 是先由服务器创建RSA密钥对，RSA公钥保存在安卓的so文件里面，服务器保存RSA私钥。而安卓创建AES密钥(这个密钥也是在so文件里面)，
 * 并用该AES密钥加密待传送的明文数据，同时用接受的RSA公钥加密AES密钥，最后把用RSA公钥加密后的AES密钥同密文一起传输发送到服务器。
 * 当服务器收到这个被加密的AES密钥和密文后，首先调用服务器保存的RSA私钥，并用该私钥解密加密的AES密钥，得到AES密钥。
 * 最后用该AES密钥解密密文得到明文。
 */
public class RSAUtils {

    /**
     * 是否打印日志
     */
    private static final boolean LOGGABLE = false;
    /**
     * 加密算法
     */
    private static final String KEY_ALGORITHM = "RSA";
    /**
     * 加密/解密算法/工作模式/填充方式
     */
    private static final String TRANSFORMATION = "RSA/ECB/PKCS1Padding";
    /**
     * 签名算法
     */
    private static final String SIGNATURE_ALGORITHM = "MD5withRSA";
    /**
     * 获取公钥的key
     */
    private static final String PUBLIC_KEY = "RSAPublicKey";
    /**
     * 获取私钥的key
     */
    private static final String PRIVATE_KEY = "RSAPrivateKey";
    /**
     * RSA密钥长度
     * 1024位密钥长度，实际加密数据大小为1024/8-11=117字节
     */
    private static final int KEY_SIZE = 1024;
    /**
     * PKCS1填充大小
     */
    private static final int PKCS1_PADDING_SIZE = 11;
    /**
     * RSA最大加密明文大小
     */
    private static final int MAX_ENCRYPT_BLOCK = KEY_SIZE / 8 - PKCS1_PADDING_SIZE;
    /**
     * RSA最大解密密文大小
     */
    private static final int MAX_DECRYPT_BLOCK = KEY_SIZE / 8;

    public static String RSA_PUBLIC_KEY;
    public static String RSA_PRIVATE_KEY;

    static {
        RSA_PUBLIC_KEY = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEArveZpSmfs9YXgM8NjhKjIyUFMUkKyQ/F9Ebey0p3yanD0wnmsdtxLyi8yIhXG2Yhzyt+SgoGNQQUQvPGDPhjGpIa2xbmQClr+9lpv0upzbvTMjEOGHxXbApF7ylGfy3yz6iteIFcLalcxGjYBn8v3RqULYJyyaRYW9w7O988ShZPdZfJXe+KS4rjXlU4zVHHOVlp3irog1ePmq35iOOOKSrHFfJYjOOIIRO5QGDqBTn5KFG/wXFiHNPdXkOS+BqYZyy1FoqFc0oI/c7SFtech2JlABkGHPU1W/wl1+9u91AlbQ4V/8Lq6q8EmNuIRpQ2044wyDsWVOlNlYI99YFnlQIDAQAB";
        RSA_PRIVATE_KEY = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQCu95mlKZ+z1heAzw2OEqMjJQUxSQrJD8X0Rt7LSnfJqcPTCeax23EvKLzIiFcbZiHPK35KCgY1BBRC88YM+GMakhrbFuZAKWv72Wm/S6nNu9MyMQ4YfFdsCkXvKUZ/LfLPqK14gVwtqVzEaNgGfy/dGpQtgnLJpFhb3Ds73zxKFk91l8ld74pLiuNeVTjNUcc5WWneKuiDV4+arfmI444pKscV8liM44ghE7lAYOoFOfkoUb/BcWIc091eQ5L4GphnLLUWioVzSgj9ztIW15yHYmUAGQYc9TVb/CXX7273UCVtDhX/wurqrwSY24hGlDbTjjDIOxZU6U2Vgj31gWeVAgMBAAECggEAA5GNPVnMphBXHmDFYqvCpAmHQkATy5IEyZIAd/Om3yK/7w1OpTtX4vcDvVtP24Ezw1PxxB98N5dDtTHfojgWsrNe1NpyC8ZMgNsoVacnaXN2lUQm3hz7HiWqKNHrXCtbE8fZnJGW3bTh7Xzt8FlREpi42Pdw0T1cMqjFPy1dv20NwQlJKzHVCPOAA0nDwM9y04BtQE/BmJ8q+S6hCRLEkouQC+j4WDxyjiH7Uh+eaJF13HOJiLfywwbrjmbQIqOWgAq4sYRmUslckJg6QS54S4YzZsA+KU2Ov9rKNBZYGu9Fvdx0nC0KKZOjrcj2TARK9I+KLpE00sGK9YtEQzaOaQKBgQDeW+xrULZ7sShpxZf1+YwK5z+ZRErNtOPXRqVjcBJ5kvoNzQ40wSEDDxTW2gTvzw9cCt3XRq/kaKNrYQFkPbWujr7GyBhJWaDBhXkP5D4dlfDAqGc55tVHBHu4a371TNw+l5N0dxr3sm2FhDvKDza8LfBfXqi9k0+wneKVyBvh6wKBgQDJcCpe2ng3DjdjvW0iKJPhzfdzw28f+A6spGvAq/FS5he2cvV0pGj933V6EIFp5X9PweSnL4X2r6dVAgonz4O4wlyuSurLxPEIRsVRDtZ/9zjm7/VLNo/E9UaTsAFbKRqF9mIGqeuOXI4eqgP07nlh+ADiPupvfZqPvFYmXJv8fwKBgA60aYgXSFoZtyB3jrsXi6lU7aHHIGNGKSMdauaOjMo5bAvpmZzngLVhE/G5bUYmnU9q8IzCAfPK77O0MJFee1tV2UvwA5smMDlcCEuCvpDaT5eOC3WKzGPr6fqiMT0rng0NnRTAo6npxNBllEaihu4e45yK+AHBci2t40QgfaeNAoGAUAERgvzIFC28SAvbBV8SZPN13W94ejz+Lwlalnpz7VXfgyIjZMFLxdDziph1ncZ9iwLaOqCAV1qqXfPibq9XhJEFWF/+4xGEHaJmCeyXutlIq0gQp1+zOCmmb0/PKhKoKx6RDk58dN1DwOALlEMGyKdESpdsav163q2RlcjgVycCgYEAmLkVG4A9vRU0q8HKMP3mVDcZE3rQd4Jbe49UNd9Jd6hDbf+E/3cZNXK5ZVV/gIXN+F6yyyx6gxQ+7z13douo/BzXlz2511jy7P0XWN4W5R2+0Lbt9TduaGJQrBzTCIUFMg86QC0aHKrcbafO2EiPDsdnOCv9Lzm+ElhV/k4Ltjg=";
    }

    /**
     * 用私钥对信息生成数字签名
     *
     * @param data       待签名数据
     * @param privateKey 私钥字符串
     * @return 签名结果字符串
     * @throws Throwable 签名异常
     */
    public static String sign(byte[] data, String privateKey) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(privateKey);
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        PrivateKey priKey = keyFactory.generatePrivate(keySpec);
        Signature signature = Signature.getInstance(SIGNATURE_ALGORITHM);
        signature.initSign(priKey);
        signature.update(data);
        return Base64Ext.encodeToString(signature.sign());
    }

    /**
     * 校验数字签名
     *
     * @param data      签名数据
     * @param publicKey 公钥字符串
     * @param sign      签名字符串
     * @return 验证成功返回true，失败返回false
     * @throws Throwable 验证异常
     */
    public static boolean verify(byte[] data, String publicKey, String sign) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(publicKey);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        PublicKey pubKey = keyFactory.generatePublic(keySpec);
        Signature signature = Signature.getInstance(SIGNATURE_ALGORITHM);
        signature.initVerify(pubKey);
        signature.update(data);
        return signature.verify(Base64Ext.decode(sign));
    }

    /**
     * 使用私钥解密数据
     *
     * @param encryptedData Base64编码的加密数据
     * @return 解密后的字符串，失败返回null
     * @throws Throwable 解密异常
     */
    public static byte[] decryptByPrivateKey(byte[] encryptedData, String privateKeyBase64Str) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(privateKeyBase64Str);
        PKCS8EncodedKeySpec pkcs8KeySpec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        Key privateKey = keyFactory.generatePrivate(pkcs8KeySpec);
//        Cipher cipher = Cipher.getInstance(keyFactory.getAlgorithm());
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, privateKey);
        int inputLen = encryptedData.length;
        // 使用密钥的模数长度作为块大小
        int blockSize = cipher.getBlockSize();
        if (blockSize == 0) {
            blockSize = ((RSAPrivateKey) privateKey).getModulus().bitLength() / 8;
        }
        if (LOGGABLE) {
            System.out.println("[phoenix-RSA] decryptByPrivateKey(): inputLen: " + inputLen + ", blockSize: " + blockSize);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int offSet = 0;
        byte[] cache;
        int i = 0;
        // 对数据分段解密
        while (inputLen - offSet > 0) {
            if (inputLen - offSet > blockSize) {
                cache = cipher.doFinal(encryptedData, offSet, blockSize);
            } else {
                cache = cipher.doFinal(encryptedData, offSet, inputLen - offSet);
            }
            out.write(cache, 0, cache.length);
            i++;
            offSet = i * blockSize;
        }
        byte[] decryptedData = out.toByteArray();
        out.close();
        return decryptedData;
    }

    public static byte[] decryptByPrivateKey(byte[] encryptedData) throws Throwable {
        return decryptByPrivateKey(encryptedData, RSA_PRIVATE_KEY);
    }

    /**
     * 使用公钥解密数据
     *
     * @param encryptedData Base64编码的加密数据
     * @return 解密后的字符串，失败返回null
     * @throws Throwable 解密异常
     */
    public static byte[] decryptByPublicKey(byte[] encryptedData, String publicKeyBase64Str) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(publicKeyBase64Str);
        X509EncodedKeySpec x509KeySpec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        Key publicKey = keyFactory.generatePublic(x509KeySpec);
//        Cipher cipher = Cipher.getInstance(keyFactory.getAlgorithm());
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, publicKey);
        int inputLen = encryptedData.length;
        // 使用密钥的模数长度作为块大小
        int blockSize = cipher.getBlockSize();
        if (blockSize == 0) {
            blockSize = ((RSAPublicKey) publicKey).getModulus().bitLength() / 8;
        }
        if (LOGGABLE) {
            System.out.println("[phoenix-RSA] decryptByPublicKey(): inputLen: " + inputLen + ", blockSize: " + blockSize);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int offSet = 0;
        byte[] cache;
        int i = 0;
        // 对数据分段解密
        while (inputLen - offSet > 0) {
            if (inputLen - offSet > blockSize) {
                cache = cipher.doFinal(encryptedData, offSet, blockSize);
            } else {
                cache = cipher.doFinal(encryptedData, offSet, inputLen - offSet);
            }
            out.write(cache, 0, cache.length);
            i++;
            offSet = i * blockSize;
        }
        byte[] decryptedData = out.toByteArray();
        out.close();
        return decryptedData;
    }

    public static byte[] decryptByPublicKey(byte[] encryptedData) throws Throwable {
        return decryptByPublicKey(encryptedData, RSA_PUBLIC_KEY);
    }

    /**
     * 使用公钥加密数据
     *
     * @param data 源数据
     * @return 加密后的Base64字符串，失败返回null
     * @throws Throwable 加密异常
     */
    public static byte[] encryptByPublicKey(byte[] data, String publicKeyBase64Str) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(publicKeyBase64Str);
        X509EncodedKeySpec x509KeySpec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        Key publicKey = keyFactory.generatePublic(x509KeySpec);
        // 对数据加密
//        Cipher cipher = Cipher.getInstance(keyFactory.getAlgorithm());
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        int blockSize = cipher.getBlockSize();
        if (blockSize == 0) {
            blockSize = ((RSAPublicKey) publicKey).getModulus().bitLength() / 8;
        }
        int maxBlockSize = blockSize < MAX_ENCRYPT_BLOCK ? MAX_ENCRYPT_BLOCK : blockSize - PKCS1_PADDING_SIZE;
        int inputLen = data.length;
        if (LOGGABLE) {
            System.out.println("[phoenix-RSA] encryptByPublicKey(): inputLen: " + inputLen + ", blockSize: " + blockSize + ", maxBlockSize: " + maxBlockSize);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int offSet = 0;
        byte[] cache;
        int i = 0;
        // 对数据分段加密
        while (inputLen - offSet > 0) {
            if (inputLen - offSet > maxBlockSize) {
                cache = cipher.doFinal(data, offSet, maxBlockSize);
            } else {
                cache = cipher.doFinal(data, offSet, inputLen - offSet);
            }
            out.write(cache, 0, cache.length);
            i++;
            offSet = i * maxBlockSize;
        }
        byte[] encryptedData = out.toByteArray();
        out.close();
        return encryptedData;
    }

    public static byte[] encryptByPublicKey(byte[] data) throws Throwable {
        return encryptByPublicKey(data, RSA_PUBLIC_KEY);
    }

    /**
     * 使用私钥加密数据
     *
     * @param data 源数据
     * @return 加密后的Base64字符串，失败返回null
     * @throws Throwable 加密异常
     */
    public static byte[] encryptByPrivateKey(byte[] data, String privateKeyBase64Str) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(privateKeyBase64Str);
        PKCS8EncodedKeySpec pkcs8KeySpec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        Key privateKey = keyFactory.generatePrivate(pkcs8KeySpec);
//        Cipher cipher = Cipher.getInstance(keyFactory.getAlgorithm());
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        int blockSize = cipher.getBlockSize();
        if (blockSize == 0) {
            blockSize = ((RSAPrivateKey) privateKey).getModulus().bitLength() / 8;
        }
        int maxBlockSize = blockSize < MAX_ENCRYPT_BLOCK ? MAX_ENCRYPT_BLOCK : blockSize - PKCS1_PADDING_SIZE;
        int inputLen = data.length;
        if (LOGGABLE) {
            System.out.println("[phoenix-RSA] encryptByPrivateKey(): inputLen: " + inputLen + ", blockSize: " + blockSize + ", maxBlockSize: " + maxBlockSize);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int offSet = 0;
        byte[] cache;
        int i = 0;
        // 对数据分段加密
        while (inputLen - offSet > 0) {
            if (inputLen - offSet > maxBlockSize) {
                cache = cipher.doFinal(data, offSet, maxBlockSize);
            } else {
                cache = cipher.doFinal(data, offSet, inputLen - offSet);
            }
            out.write(cache, 0, cache.length);
            i++;
            offSet = i * maxBlockSize;
        }
        byte[] encryptedData = out.toByteArray();
        out.close();
        return encryptedData;
    }

    public static byte[] encryptByPrivateKey(byte[] data) throws Throwable {
        return encryptByPrivateKey(data, RSA_PRIVATE_KEY);
    }

    /**
     * 从密钥对中获取私钥字符串
     *
     * @param keyMap 密钥对Map
     * @return Base64编码的私钥字符串
     */
    public static String getPrivateKey(Map<String, Object> keyMap) {
        Key key = (Key) keyMap.get(PRIVATE_KEY);
        return Base64Ext.encodeToString(key.getEncoded());
    }

    /**
     * 从密钥对中获取公钥字符串
     *
     * @param keyMap 密钥对Map
     * @return Base64编码的公钥字符串
     */
    public static String getPublicKey(Map<String, Object> keyMap) {
        Key key = (Key) keyMap.get(PUBLIC_KEY);
        return Base64Ext.encodeToString(key.getEncoded());
    }

    /**
     * 将Base64编码的公钥字符串转换为PublicKey对象
     *
     * @param key Base64编码的公钥字符串
     * @return PublicKey对象
     * @throws Throwable 转换过程中的异常
     */
    public static PublicKey generatePublicKey(String key) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(key);
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        return keyFactory.generatePublic(keySpec);
    }

    /**
     * 将Base64编码的私钥字符串转换为PrivateKey对象
     *
     * @param key Base64编码的私钥字符串
     * @return PrivateKey对象
     * @throws Throwable 转换过程中的异常
     */
    public static PrivateKey generatePrivateKey(String key) throws Throwable {
        byte[] keyBytes = Base64Ext.decode(key);
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance(KEY_ALGORITHM);
        return keyFactory.generatePrivate(keySpec);
    }

    /**
     * 生成RSA密钥对
     *
     * @return 包含公私钥的Map，失败返回null
     * @throws Throwable 生成密钥对异常
     */
    public static Map<String, Object> generateKeyPair() throws Throwable {
        KeyPairGenerator keyPairGen = KeyPairGenerator.getInstance(KEY_ALGORITHM);
        keyPairGen.initialize(KEY_SIZE);
        KeyPair keyPair = keyPairGen.generateKeyPair();
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();
        Map<String, Object> keyMap = new HashMap<>(2);
        keyMap.put(PUBLIC_KEY, publicKey);
        keyMap.put(PRIVATE_KEY, privateKey);
        return keyMap;
    }
}