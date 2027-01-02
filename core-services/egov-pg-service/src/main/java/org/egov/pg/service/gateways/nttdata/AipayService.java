package org.egov.pg.service.gateways.nttdata;

import javax.net.ssl.SSLException;

import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClient.Builder;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import lombok.extern.slf4j.Slf4j;
import reactor.netty.http.client.HttpClient;

@Slf4j
public final class AipayService {

	private static final String LOG_ENCRYPTED_TEXT = "&&&&&& Encypted text =";
	private static final String MERCH_ID_QUERY = "merchId=";
	private static final String ENC_DATA_QUERY = "&encData=";
	private static final String LOG_SERVER_RESULT = "Server result----------: ";

	private AipayService() {
	}

	public static String getAtomTokenId(String merchantId, String serverResp, String atomUrl) {
		String result = "";
		try {
			log.debug("in get atomtokenID method Merchant Id ={}{}{}", merchantId, LOG_ENCRYPTED_TEXT, serverResp);
			Builder webClientBuilder = getCertificateSkippedRestObject();
			result = webClientBuilder.build().post()
					.uri(atomUrl + MERCH_ID_QUERY + merchantId + ENC_DATA_QUERY + serverResp)
					.contentType(MediaType.APPLICATION_JSON)
					.retrieve()
					.bodyToMono(String.class)
					.block();
			log.debug("{}{}", LOG_SERVER_RESULT, result);
		} catch (Exception e) {
			log.warn("Atom token id request failed", e);
		}

		return result;
	}

	public static Builder getCertificateSkippedRestObject() throws SSLException {

		SslContext sslContext = SslContextBuilder.forClient().trustManager(InsecureTrustManagerFactory.INSTANCE)
				.build();
		HttpClient httpClient = HttpClient.create().secure(t -> t.sslContext(sslContext));

		return WebClient.builder().clientConnector(new ReactorClientHttpConnector(httpClient));
	}

	public static String getTransactionStatus(String merchantId, String serverResp, String statusUrl) {
		String result = "";
		try {
			log.debug("in fetch Status method Merchant Id ={}{}{}", merchantId, LOG_ENCRYPTED_TEXT, serverResp);
			Builder webClientBuilder = getCertificateSkippedRestObject();
			result = webClientBuilder.build().post()
					.uri(statusUrl + MERCH_ID_QUERY + merchantId + ENC_DATA_QUERY + serverResp)
					.contentType(MediaType.APPLICATION_JSON)
					.retrieve()
					.bodyToMono(String.class)
					.block();
			log.debug("{}{}", LOG_SERVER_RESULT, result);
		} catch (Exception e) {
			log.warn("Transaction status request failed", e);
		}

		return result;
	}

	public static String processRefund(String merchantId, String encryptedData, String refundUrl) {
		String result = "";
		try {
			log.debug("in refund method Merchant Id ={}{}{}", merchantId, LOG_ENCRYPTED_TEXT, encryptedData);
			Builder webClientBuilder = getCertificateSkippedRestObject();
			result = webClientBuilder.build().post()
					.uri(refundUrl + MERCH_ID_QUERY + merchantId + ENC_DATA_QUERY + encryptedData)
					.contentType(MediaType.APPLICATION_JSON)
					.retrieve()
					.bodyToMono(String.class)
					.block();
			log.debug("{}{}", LOG_SERVER_RESULT, result);
		} catch (Exception e) {
			log.warn("Refund request failed", e);
		}

		return result;
	}

}