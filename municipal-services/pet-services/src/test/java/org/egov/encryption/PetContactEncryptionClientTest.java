package org.egov.encryption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.encryption.audit.AuditService;
import org.egov.encryption.config.DecryptionPolicyConfiguration;
import org.egov.encryption.config.EncProperties;
import org.egov.encryption.config.EncryptionPolicyConfiguration;
import org.egov.encryption.models.Attribute;
import org.egov.encryption.models.Visibility;
import org.egov.ptr.user.service.PetAdditionalInfoEncryptionService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

class PetContactEncryptionClientTest {

	@Test
	void applicationModelWorksWithEncryptionClientPolicies() throws Exception {
		ObjectMapper mapper = new ObjectMapper();
		EncryptionServiceImpl client = new EncryptionServiceImpl();
		EncryptionServiceRestConnection connection = mock(EncryptionServiceRestConnection.class);
		EncryptionPolicyConfiguration encryptionPolicy = mock(EncryptionPolicyConfiguration.class);
		DecryptionPolicyConfiguration decryptionPolicy = mock(DecryptionPolicyConfiguration.class);
		EncProperties properties = mock(EncProperties.class);
		Attribute email = Attribute.builder().jsonPath("emailId").build();
		Attribute mobile = Attribute.builder().jsonPath("alternateMobileNo").build();
		when(encryptionPolicy.getAttributeDetailsForModel(anyString())).thenReturn(List.of(email, mobile));
		when(decryptionPolicy.getRoleAttributeAccessListForModel(any(), anyString(), anyList()))
				.thenReturn(Map.of(email, Visibility.PLAIN, mobile, Visibility.PLAIN));
		when(properties.getDefaultEncryptDataType()).thenReturn("Normal");
		when(connection.callEncrypt(anyString(), anyString(), any()))
				.thenAnswer(invocation -> transform(mapper.valueToTree(invocation.getArgument(2)), true));
		when(connection.callDecrypt(any()))
				.thenAnswer(invocation -> transform(mapper.valueToTree(invocation.getArgument(0)), false));
		ReflectionTestUtils.setField(client, "objectMapper", mapper);
		ReflectionTestUtils.setField(client, "encryptionServiceRestConnection", connection);
		ReflectionTestUtils.setField(client, "encryptionPolicyConfiguration", encryptionPolicy);
		ReflectionTestUtils.setField(client, "decryptionPolicyConfiguration", decryptionPolicy);
		ReflectionTestUtils.setField(client, "encProperties", properties);
		ReflectionTestUtils.setField(client, "auditService", mock(AuditService.class));

		PetAdditionalInfoEncryptionService service = new PetAdditionalInfoEncryptionService(client, "pg", false);
		RequestInfo request = RequestInfo.builder().userInfo(User.builder().roles(List.of()).build()).build();
		Map<String, Object> encryptedEmail = service.encrypt(Map.of("emailId", "person@example.com"), "PTR-1");
		String encryptedMobile = service.encryptAlternateMobileNo("9876543210", "PTR-1");

		assertThat(encryptedEmail).containsEntry("emailId", "cipher:person@example.com");
		assertThat(encryptedMobile).isEqualTo("cipher:9876543210");
		assertThat(service.decrypt(encryptedEmail, "PTR-1", request)).containsEntry("emailId", "person@example.com");
		assertThat(service.decryptAlternateMobileNo(encryptedMobile, "PTR-1", request)).isEqualTo("9876543210");
	}

	private JsonNode transform(JsonNode node, boolean encrypt) {
		if (node instanceof ArrayNode array) {
			array.forEach(item -> transform(item, encrypt));
		} else if (node instanceof ObjectNode object) {
			object.properties().forEach(entry -> {
				JsonNode value = entry.getValue();
				if (value.isTextual()) {
					String text = value.asText();
					object.put(entry.getKey(), encrypt ? "cipher:" + text : text.substring("cipher:".length()));
				} else {
					transform(value, encrypt);
				}
			});
		}
		return node;
	}
}
