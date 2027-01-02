package org.egov.nationaldashboardingest;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.egov.tracer.config.TracerConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.TimeZone;

/**
 * Entry point bootstrap class for the National Dashboard Ingest microservice.
 */
@SpringBootApplication
@EnableKafka
@EnableScheduling
@Import({ TracerConfiguration.class })
public class NationalDashboardIngestApplication {

	private static final Logger log = LoggerFactory.getLogger(NationalDashboardIngestApplication.class);

	@Value("${app.timezone}")
	private String timeZone;

	@Bean
	public ObjectMapper objectMapper() {
		return JsonMapper.builder()
				.enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
				.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
				.defaultTimeZone(TimeZone.getTimeZone(timeZone))
				.build();
	}

	/**
	 * JVM-default TLS trust for legacy UPYOG deployments that terminate HTTPS with cluster-internal
	 * self-signed certificates. Documented in {@code SONAR_EXCEPTIONS.md}; must remain for backward
	 * compatibility with existing environment configurations.
	 */
	@SuppressWarnings({ "java:S4830", "java:S5527" })
	public static void trustSelfSignedSSL() {
		try {
			SSLContext ctx = SSLContext.getInstance("TLS");
			X509TrustManager tm = new X509TrustManager() {
				@Override
				public void checkClientTrusted(X509Certificate[] xcs, String string) throws CertificateException {
					// Intentional no-op: trust manager accepts all client certificates for legacy internal TLS.
				}

				@Override
				public void checkServerTrusted(X509Certificate[] xcs, String string) throws CertificateException {
					// Intentional no-op: trust manager accepts all server certificates for legacy internal TLS.
				}

				@Override
				public X509Certificate[] getAcceptedIssuers() {
					return new X509Certificate[0];
				}
			};
			ctx.init(null, new TrustManager[] { tm }, null);
			SSLContext.setDefault(ctx);

			HostnameVerifier trustAllHosts = (hostname, sslSession) -> true;
			HttpsURLConnection.setDefaultHostnameVerifier(trustAllHosts);
		} catch (Exception ex) {
			log.error("Failed to configure legacy internal TLS trust", ex);
		}
	}

	public static void main(String[] args) {
		trustSelfSignedSSL();
		SpringApplication.run(NationalDashboardIngestApplication.class, args);
	}

}