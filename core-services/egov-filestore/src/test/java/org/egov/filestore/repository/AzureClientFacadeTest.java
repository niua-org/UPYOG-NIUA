package org.egov.filestore.repository;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.egov.tracer.model.CustomException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.MockedStatic;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.util.ReflectionTestUtils;

import com.microsoft.azure.storage.CloudStorageAccount;
import com.microsoft.azure.storage.blob.CloudBlobClient;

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
		Executable runWithBadCreds = () -> facade.run(new org.springframework.boot.DefaultApplicationArguments());
		assertThrows(CustomException.class, runWithBadCreds);
	}

	@Test
	void initializeAzureClient_invalidCredentialsThrowCustomException() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "defaultEndpointsProtocol", "https");
		ReflectionTestUtils.setField(facade, "accountName", "bad");
		ReflectionTestUtils.setField(facade, "accountKey", "not-a-valid-key");
		assertThrows(CustomException.class, facade::initializeAzureClient);
	}

	@Test
	void initializeAzureClient_nullAccountLeavesClientUnset() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "defaultEndpointsProtocol", "https");
		ReflectionTestUtils.setField(facade, "accountName", "acct");
		ReflectionTestUtils.setField(facade, "accountKey", "key");
		try (MockedStatic<CloudStorageAccount> mocked = mockStatic(CloudStorageAccount.class)) {
			mocked.when(() -> CloudStorageAccount.parse(org.mockito.ArgumentMatchers.anyString())).thenReturn(null);
			facade.initializeAzureClient();
		}
		assertNull(facade.getAzureClient());
	}

	@Test
	void initializeAzureClient_successSetsBlobClient() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "defaultEndpointsProtocol", "https");
		ReflectionTestUtils.setField(facade, "accountName", "acct");
		ReflectionTestUtils.setField(facade, "accountKey", "key");

		CloudStorageAccount account = mock(CloudStorageAccount.class);
		CloudBlobClient client = mock(CloudBlobClient.class);
		try (MockedStatic<CloudStorageAccount> mocked = mockStatic(CloudStorageAccount.class)) {
			mocked.when(() -> CloudStorageAccount.parse(org.mockito.ArgumentMatchers.anyString())).thenReturn(account);
			when(account.createCloudBlobClient()).thenReturn(client);
			facade.initializeAzureClient();
		}
		assertNotNull(facade.getAzureClient());
	}

	@Test
	void run_whenAzureEnabledInitializesClient() {
		AzureClientFacade facade = new AzureClientFacade();
		ReflectionTestUtils.setField(facade, "isAzureEnabled", true);
		ReflectionTestUtils.setField(facade, "defaultEndpointsProtocol", "https");
		ReflectionTestUtils.setField(facade, "accountName", "acct");
		ReflectionTestUtils.setField(facade, "accountKey", "key");

		CloudStorageAccount account = mock(CloudStorageAccount.class);
		CloudBlobClient client = mock(CloudBlobClient.class);
		try (MockedStatic<CloudStorageAccount> mocked = mockStatic(CloudStorageAccount.class)) {
			mocked.when(() -> CloudStorageAccount.parse(org.mockito.ArgumentMatchers.anyString())).thenReturn(account);
			when(account.createCloudBlobClient()).thenReturn(client);
			facade.run(new DefaultApplicationArguments());
		}
		assertNotNull(facade.getAzureClient());
	}
}