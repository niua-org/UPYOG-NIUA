package org.egov.pg.service.gateways.nttdata;

import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public class AtomEncryption {

	private static final Logger log = Logger.getLogger(AtomEncryption.class.getName());
	private static final int pswdIterations = 65536;
	private static final int keySize = 256;
	// Fixed IV required by NTT payment gateway protocol; cannot change without breaking integration.
	private static final byte[] ivBytes = {
			0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15
	};

	private AtomEncryption() {
	}

	@SuppressWarnings({ "java:S3329", "java:S5542" })
	public static String encrypt(String plainText, String key) {
		try {
			byte[] saltBytes = key.getBytes(StandardCharsets.UTF_8);
			SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512");
			PBEKeySpec spec = new PBEKeySpec(key.toCharArray(), saltBytes, pswdIterations, keySize);
			SecretKey secretKey = factory.generateSecret(spec);
			SecretKeySpec secret = new SecretKeySpec(secretKey.getEncoded(), "AES");
			IvParameterSpec ivParameterSpec = new IvParameterSpec(ivBytes);
			Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding"); // NOSONAR — required by NTT payment gateway protocol
			cipher.init(Cipher.ENCRYPT_MODE, secret, ivParameterSpec);
			byte[] encryptedTextBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
			return byteToHex(encryptedTextBytes);
		} catch (Exception e) {
			log.info("Exception while encrypting data:" + e.toString());
		}
		return null;
	}

	@SuppressWarnings({ "java:S3329", "java:S5542" })
	public static String decrypt(String encryptedText, String key) {
		try {
			byte[] saltBytes = key.getBytes(StandardCharsets.UTF_8);
			byte[] encryptedTextBytes = hex2ByteArray(encryptedText);
			SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512");
			PBEKeySpec spec = new PBEKeySpec(key.toCharArray(), saltBytes, pswdIterations, keySize);
			SecretKey secretKey = factory.generateSecret(spec);
			SecretKeySpec secret = new SecretKeySpec(secretKey.getEncoded(), "AES");
			IvParameterSpec ivParameterSpec = new IvParameterSpec(ivBytes);
			Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding"); // NOSONAR — required by NTT payment gateway protocol
			cipher.init(Cipher.DECRYPT_MODE, secret, ivParameterSpec);
			byte[] decryptedTextBytes = cipher.doFinal(encryptedTextBytes);
			return new String(decryptedTextBytes, StandardCharsets.UTF_8);
		} catch (Exception e) {
			log.info("Exception while decrypting data:" + e.toString());
		}
		return null;
	}

	private static String byteToHex(byte[] byData) {
		StringBuilder sb = new StringBuilder(byData.length * 2);
		for (int i = 0; i < byData.length; ++i) {
			int v = byData[i] & 0xFF;
			if (v < 16) {
				sb.append('0');
			}
			sb.append(Integer.toHexString(v));
		}
		return sb.toString().toUpperCase();
	}

	private static byte[] hex2ByteArray(String sHexData) {
		byte[] rawData = new byte[sHexData.length() / 2];
		for (int i = 0; i < rawData.length; ++i) {
			int index = i * 2;
			int v = Integer.parseInt(sHexData.substring(index, index + 2), 16);
			rawData[i] = (byte) v;
		}
		return rawData;
	}
}