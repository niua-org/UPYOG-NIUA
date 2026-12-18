package org.egov.filestore.repository;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.egov.tracer.model.CustomException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.util.ReflectionTestUtils;

class AzureClientFacadeTest {

	@Test
	void getAzureClient_returnsNullBeforeInitialization() {
		AzureClientFacade facade = new AzureClientFacade();
		assertNull(facade.getAzureClient());
	}

	@Test
	void run_skipsInitializationWhenAzureDisabled() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "isAzureEnabled", false);
		facade.run(new DefaultApplicationArguments());
		assertNull(facade.getAzureClient());
	}

	@Test
	void run_whenAzureEnabledPropagatesInitializationFailure() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "isAzureEnabled", true);
		ReflectionTestUtils.setField(facade, "defaultEndpointsProtocol", "https");
		ReflectionTestUtils.setField(facade, "accountName", "bad");
		ReflectionTestUtils.setField(facade, "accountKey", "not-valid");
		assertThrows(CustomException.class, () -> facade.run(new org.springframework.boot.DefaultApplicationArguments()));
	}

	@Test
	void initializeAzureClient_invalidCredentialsThrowCustomException() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "defaultEndpointsProtocol", "https");
		ReflectionTestUtils.setField(facade, "accountName", "bad");
		ReflectionTestUtils.setField(facade, "accountKey", "not-a-valid-key");
		assertThrows(CustomException.class, facade::initializeAzureClient);
	}
}