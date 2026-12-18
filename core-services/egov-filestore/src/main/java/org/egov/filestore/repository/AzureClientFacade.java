package org.egov.filestore.repository;

import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.microsoft.azure.storage.CloudStorageAccount;
import com.microsoft.azure.storage.blob.CloudBlobClient;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
@Order(2)
public class AzureClientFacade implements ApplicationRunner {

	@Value("${azure.defaultEndpointsProtocol}")
	private String defaultEndpointsProtocol;

	@Value("${azure.accountName}")
	private String accountName;

	@Value("${azure.accountKey}")
	private String accountKey;

	@Value("${isAzureStorageEnabled}")
	private Boolean isAzureEnabled;

	private CloudBlobClient cloudBlobClient;

	@Override
	public void run(ApplicationArguments arg0) {
		if (Boolean.TRUE.equals(isAzureEnabled)) {
			initializeAzureClient();
		}
	}

	public void initializeAzureClient() {
		StringBuilder storageConnectionString = new StringBuilder();
		storageConnectionString.append("DefaultEndpointsProtocol=").append(defaultEndpointsProtocol).append(";")
				.append("AccountName=").append(accountName).append(";").append("AccountKey=").append(accountKey);
		try {
			CloudStorageAccount storageAccount = CloudStorageAccount.parse(storageConnectionString.toString());
			if (storageAccount != null) {
				cloudBlobClient = storageAccount.createCloudBlobClient();
			}
		} catch (Exception e) {
			throw new CustomException("WG_WF_CLIENT_INITIALIZE_ERROR", e.getMessage());
		}
	}

	public CloudBlobClient getAzureClient() {
		return cloudBlobClient;
	}

}