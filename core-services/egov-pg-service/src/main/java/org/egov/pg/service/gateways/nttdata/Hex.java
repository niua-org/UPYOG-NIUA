package org.egov.pg.service.gateways.nttdata;

import java.io.UnsupportedEncodingException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class Hex {

	private static final String API_NAME = "OTS_AIPAY_";

	long systemMilliseconds = System.currentTimeMillis();
	public static final String DEFAULT_CHARSET_NAME = "UTF-8";
	private static final char[] DIGITS_LOWER = { '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd',
			'e', 'f' };

	private static final char[] DIGITS_UPPER = { '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B', 'C', 'D',
			'E', 'F' };
	private final String charsetName;

	public static byte[] decodeHex(char[] data) {
		int len = data.length;

		byte[] out = new byte[len >> 1];

		int outIndex = 0;
		for (int j = 0; j < len; j += 2) {
			int f = toDigit(data[j]) << 4;
			f |= toDigit(data[j + 1]);
			out[outIndex++] = (byte) (f & 0xFF);
		}

		return out;
	}

	public static char[] encodeHex(byte[] data) {
		return encodeHex(data, true);
	}

	public static char[] encodeHex(byte[] data, boolean toLowerCase) {
		return encodeHex(data, (toLowerCase) ? DIGITS_LOWER : DIGITS_UPPER);
	}

	protected static char[] encodeHex(byte[] data, char[] toDigits) {
		int l = data.length;
		char[] out = new char[l << 1];

		int j = 0;
		for (int i = 0; i < l; i++) {
			out[j++] = toDigits[((0xF0 & data[i]) >>> 4)];
			out[j++] = toDigits[(0xF & data[i])];
		}
		return out;
	}

	public static String encodeHexString(byte[] data) {
		return new String(encodeHex(data));
	}

	protected static int toDigit(char ch) {
		return Character.digit(ch, 16);
	}

	public Hex() {
		this.charsetName = DEFAULT_CHARSET_NAME;
	}

	public Hex(String csName) {
		this.charsetName = csName;
	}

	public byte[] decode(byte[] array) {
		byte[] str = null;
		try {
			str = decodeHex(new String(array, getCharsetName()).toCharArray());
			return str;
		} catch (UnsupportedEncodingException e) {
			log.warn("{}: EXCEPTION IN DECODING ::{}", API_NAME + this.systemMilliseconds, e.getMessage());
		}
		return str;
	}

	public Object decode(Object object) {
		char[] charArray = null;
		try {
			if (object instanceof String string) {
				charArray = string.toCharArray();
			} else {
				charArray = (char[]) object;
			}
			return decodeHex(charArray);
		} catch (ClassCastException e) {
			log.warn("{}: EXCEPTION IN DECODING ::{}", API_NAME + this.systemMilliseconds, e.getMessage());
		}
		return charArray;
	}

	public Object encode(Object object) throws UnsupportedEncodingException {
		byte[] byteArray = null;
		try {
			if (object instanceof String string) {
				byteArray = string.getBytes(getCharsetName());
			} else {
				byteArray = (byte[]) object;
			}
			return encodeHex(byteArray);
		} catch (ClassCastException e) {
			log.warn("{}: EXCEPTION IN ENCODING ::{}", API_NAME + this.systemMilliseconds, e.getMessage());
		}

		return byteArray;
	}

	public String getCharsetName() {
		return this.charsetName;
	}

	public String toString() {
		return super.toString() + "[charsetName=" + this.charsetName + "]";
	}
}