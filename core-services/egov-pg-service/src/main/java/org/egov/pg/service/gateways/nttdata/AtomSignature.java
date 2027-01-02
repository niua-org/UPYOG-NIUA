package org.egov.pg.service.gateways.nttdata;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class AtomSignature {

	private AtomSignature() {
	}

	public static String generateSignature(String hashKey, String param) {
		String resp = null;
		StringBuilder sb = new StringBuilder(param);

		try {
			log.debug("String ={}", sb);
			resp = byteToHexString(encodeWithHMACSHA2(sb.toString(), hashKey));
		} catch (Exception e) {
			log.warn("Unable to encode Atom signature (input length={})", sb.length(), e);
		}
		return resp;
	}

	private static byte[] encodeWithHMACSHA2(String text, String keyString)
			throws NoSuchAlgorithmException, InvalidKeyException {
		Key sk = new SecretKeySpec(keyString.getBytes(StandardCharsets.UTF_8), "HMACSHA512");
		Mac mac = Mac.getInstance(sk.getAlgorithm());
		mac.init(sk);
		return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
	}

	public static String byteToHexString(byte[] byData) {
		StringBuilder sb = new StringBuilder(byData.length * 2);
		for (int i = 0; i < byData.length; i++) {
			int v = byData[i] & 0xff;
			if (v < 16) {
				sb.append('0');
			}
			sb.append(Integer.toHexString(v));
		}
		return sb.toString();
	}
}