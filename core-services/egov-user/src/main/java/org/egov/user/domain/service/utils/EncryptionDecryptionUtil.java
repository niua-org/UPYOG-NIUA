package org.egov.user.domain.service.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.encryption.EncryptionService;
import org.egov.encryption.audit.AuditService;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Utility service for encrypting and decrypting user sensitive attributes
 * (Aadhaar, mobile, PAN, addresses) via DIGIT Encryption Service with ABAC support.
 */
@Slf4j
@Component
public class EncryptionDecryptionUtil {

    private static final String MAP_KEY_PURPOSE = "purpose";
    private static final String MAP_KEY_KEY = "key";
    private static final String PURPOSE_BULK_SEARCH_RESULT = "BulkSearchResult";
    private static final String PURPOSE_ABAC_DISABLED = "AbacDisabled";
    private static final String PURPOSE_SELF = "Self";
    private static final String PURPOSE_SINGLE_SEARCH_RESULT = "SingleSearchResult";

    private final EncryptionService encryptionService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Value(("${state.level.tenant.id}"))
    private String stateLevelTenantId;

    @Value(("${decryption.abac.enabled}"))
    private boolean abacEnabled;

    @Autowired
    public EncryptionDecryptionUtil(EncryptionService encryptionService,
                                   AuditService auditService,
                                   ObjectMapper objectMapper) {
        this.encryptionService = encryptionService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    /**
     * Encrypts the provided object using the configured encryption service.
     *
     * @param objectToEncrypt payload containing plaintext sensitive attributes
     * @param key             encryption model key name
     * @param classType       target class type for conversion
     * @param <T>             target type generic parameter
     * @return encrypted representation converted to {@code classType}
     */
    public <T> T encryptObject(Object objectToEncrypt, String key, Class<T> classType) {
        if (objectToEncrypt == null) {
            return null;
        }
        try {
            Object encryptedObject = encryptionService.encryptJson(objectToEncrypt, key, stateLevelTenantId);
            return objectMapper.convertValue(encryptedObject, classType);
        } catch (Exception e) {
            log.error("Error occurred during encryption", e);
            throw new CustomException("ENCRYPTION_ERROR", "Error occurred during encryption: " + e.getMessage());
        }
    }

    private boolean isEncryptedFormat(String value) {
        if (value == null || value.trim().isEmpty()) {
            return false;
        }
        // Check if value follows the encrypted format: keyId|ciphertext
        String[] parts = value.split("\\|");
        if (parts.length != 2) {
            return false;
        }
        try {
            Integer.parseInt(parts[0].trim());
            return !parts[1].trim().isEmpty();
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isObjectEncrypted(Object obj) {
        if (obj == null) {
            return false;
        }

        if (obj instanceof List) {
            List<?> list = (List<?>) obj;
            if (list.isEmpty()) {
                return false;
            }
            // Check first user object for encryption indicators
            Object firstUser = list.get(0);
            return isUserObjectEncrypted(firstUser);
        } else {
            return isUserObjectEncrypted(obj);
        }
    }

    private boolean isUserObjectEncrypted(Object userObj) {
        if (userObj == null) {
            return false;
        }

        try {
            // Convert to JSON and check common encrypted fields
            JsonNode userNode = objectMapper.valueToTree(userObj);

            // Check commonly encrypted fields like mobileNumber, emailId, name, aadhaarNumber, and address fields
            String[] fieldsToCheck = {"mobileNumber", "emailId", "name", "aadhaarNumber", "pan", "address", "houseName", "streetName", "houseNumber", "landmark", "locality", "ward"};

            for (String field : fieldsToCheck) {
                if (userNode.has(field) && userNode.get(field) != null && !userNode.get(field).isNull()) {
                    String value = userNode.get(field).asText();
                    if (!value.isEmpty() && isEncryptedFormat(value)) {
                        log.debug("Found encrypted field '{}' with value starting with: {}", field,
                                value.length() > 10 ? value.substring(0, 10) + "..." : value);
                        return true;
                    }
                }
            }

            return false;
        } catch (Exception e) {
            log.warn("Error checking if user object is encrypted", e);
            return false;
        }
    }

    /**
     * Decrypts ciphertext fields within the provided object using ABAC policy and audit rules.
     * Preserves assigned user roles across serialization/deserialization boundaries.
     *
     * @param objectToDecrypt object or collection of objects to decrypt
     * @param key             encryption model key name
     * @param classType       target class type
     * @param requestInfo     request context containing requester information
     * @param <E>             element type
     * @param <P>             return type
     * @return decrypted object or collection
     */
    public <E, P> P decryptObject(Object objectToDecrypt, String key, Class<E> classType, RequestInfo requestInfo) {
        if (objectToDecrypt == null) {
            return null;
        }

        Map<String, Set<org.egov.user.domain.model.Role>> userRolesMap = preserveRolesBeforeDecryption(objectToDecrypt);
        if (!isObjectEncrypted(objectToDecrypt)) {
            log.info("Object does not contain encrypted data, returning as-is with role preservation");
            P result = (P) objectToDecrypt;
            restoreRolesAfterDecryption(result, userRolesMap);
            return result;
        }

        try {
            DecryptionContext context = prepareDecryptionPayload(objectToDecrypt);
            String[] keyPurpose = resolveDecryptionKeyAndPurpose(context.payload(), key, requestInfo);
            key = keyPurpose[0];
            String purpose = keyPurpose[1];
            auditDecryptionAttempt(context.payload(), key, purpose, requestInfo);
            RequestInfo safeRequestInfo = buildSafeRequestInfo(requestInfo);
            Object decryptedObject = encryptionService.decryptJson(
                    safeRequestInfo, context.payload(), key, purpose, classType);
            decryptedObject = unwrapSingleDecryptedObject(decryptedObject, context.singleObjectWrapped());
            restoreRolesAfterDecryption(decryptedObject, userRolesMap);
            return (P) decryptedObject;
        } catch (Exception e) {
            log.error("Error occurred during decryption", e);
            throw new CustomException("DECRYPTION_ERROR", "Error occurred during decryption: " + e.getMessage());
        }
    }

    private record DecryptionContext(Object payload, boolean singleObjectWrapped) {
    }

    private DecryptionContext prepareDecryptionPayload(Object objectToDecrypt) {
        if (objectToDecrypt instanceof List) {
            return new DecryptionContext(objectToDecrypt, false);
        }
        log.debug("Wrapped single object in List for encryption service");
        return new DecryptionContext(Collections.singletonList(objectToDecrypt), true);
    }

    private String[] resolveDecryptionKeyAndPurpose(Object payload, String key, RequestInfo requestInfo) {
        String purpose = null;
        if (requestInfo != null && requestInfo.getUserInfo() != null) {
            Map<String, String> keyPurposeMap = getKeyToDecrypt(payload, requestInfo.getUserInfo());
            purpose = keyPurposeMap.get(MAP_KEY_PURPOSE);
            if (key == null) {
                key = keyPurposeMap.get(MAP_KEY_KEY);
            }
        }
        if (key == null) {
            key = "User";
        }
        if (purpose == null) {
            purpose = abacEnabled ? PURPOSE_BULK_SEARCH_RESULT : PURPOSE_ABAC_DISABLED;
        }
        return new String[]{key, purpose};
    }

    private void auditDecryptionAttempt(Object payload, String key, String purpose, RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            return;
        }
        try {
            auditService.audit(objectMapper.valueToTree(payload), key, purpose, requestInfo);
        } catch (Exception auditException) {
            log.warn("Failed to audit decryption attempt", auditException);
        }
    }

    private RequestInfo buildSafeRequestInfo(RequestInfo requestInfo) {
        RequestInfo safeRequestInfo;
        if (requestInfo != null && requestInfo.getUserInfo() != null) {
            safeRequestInfo = RequestInfo.builder()
                    .apiId(requestInfo.getApiId())
                    .ver(requestInfo.getVer())
                    .ts(requestInfo.getTs())
                    .action(requestInfo.getAction())
                    .did(requestInfo.getDid())
                    .key(requestInfo.getKey())
                    .msgId(requestInfo.getMsgId())
                    .authToken(requestInfo.getAuthToken())
                    .correlationId(requestInfo.getCorrelationId())
                    .userInfo(requestInfo.getUserInfo())
                    .build();
        } else {
            User userInfo = User.builder()
                    .uuid("no uuid")
                    .type("EMPLOYEE")
                    .roles(new ArrayList<>())
                    .build();
            safeRequestInfo = RequestInfo.builder()
                    .apiId(requestInfo != null ? requestInfo.getApiId() : "user-service")
                    .ver(requestInfo != null ? requestInfo.getVer() : null)
                    .ts(requestInfo != null ? requestInfo.getTs() : null)
                    .action(requestInfo != null ? requestInfo.getAction() : null)
                    .did(requestInfo != null ? requestInfo.getDid() : null)
                    .key(requestInfo != null ? requestInfo.getKey() : null)
                    .msgId(requestInfo != null ? requestInfo.getMsgId() : null)
                    .authToken(requestInfo != null ? requestInfo.getAuthToken() : null)
                    .correlationId(requestInfo != null ? requestInfo.getCorrelationId() : null)
                    .userInfo(userInfo)
                    .build();
        }
        safeRequestInfo.setUserInfo(getEncrichedandCopiedUserInfo(safeRequestInfo.getUserInfo()));
        return safeRequestInfo;
    }

    private Object unwrapSingleDecryptedObject(Object decryptedObject, boolean singleObjectWrapped) {
        if (!singleObjectWrapped || !(decryptedObject instanceof List<?> decryptedList) || decryptedList.isEmpty()) {
            return decryptedObject;
        }
        log.debug("Unwrapped single object from List after decryption");
        return decryptedList.get(0);
    }

    /**
     * Checks if the user requesting decryption is the same user whose profile data is being decrypted.
     *
     * @param objectToDecrypt payload to decrypt (User or List of Users)
     * @param userInfo        current authenticated requester info
     * @return true if requester UUID matches target user UUID
     */
    public boolean isUserDecryptingForSelf(Object objectToDecrypt, User userInfo) {
        org.egov.user.domain.model.User userToDecrypt = null;
        if (objectToDecrypt instanceof List) {
            List<?> listToDecrypt = (List<?>) objectToDecrypt;
            if (listToDecrypt == null || listToDecrypt.isEmpty())
                return false;
            if (listToDecrypt.size() > 1)
                return false;
            userToDecrypt = (org.egov.user.domain.model.User) listToDecrypt.get(0);
        } else if (objectToDecrypt instanceof org.egov.user.domain.model.User user) {
            userToDecrypt = user;
        } else {
            // Not a User or List of Users (could be Address, etc.)
            return false;
        }

        if ((userToDecrypt != null && userToDecrypt.getUuid() != null) && userInfo != null && userToDecrypt.getUuid().equalsIgnoreCase(userInfo.getUuid()))
            return true;
        else
            return false;
    }

    private boolean isDecryptionForIndividualUser(Object objectToDecrypt) {
        if (objectToDecrypt instanceof List) {
            List<?> listToDecrypt = (List<?>) objectToDecrypt;
            if (listToDecrypt != null && listToDecrypt.size() == 1)
                return true;
        } else if (objectToDecrypt instanceof org.egov.user.domain.model.User) {
            // FIX: Single User object is also individual user decryption
            return true;
        }
        return false;
    }

    /**
     * Resolves the encryption security key and purpose string for the decryption context.
     *
     * @param objectToDecrypt payload to decrypt
     * @param userInfo        authenticated user context
     * @return map with "key" and "purpose" entries
     */
    public Map<String,String> getKeyToDecrypt(Object objectToDecrypt, User userInfo) {
        Map<String,String> keyPurposeMap = new HashMap<>();

        // FIX: Handle both single objects and Lists
        Object firstObject;
        if (objectToDecrypt instanceof List) {
            List<?> listToDecrypt = (List<?>) objectToDecrypt;
            if (listToDecrypt.isEmpty()) {
                // Default for empty list
                keyPurposeMap.put(MAP_KEY_KEY, UserConstants.USER_ENCRYPTION_KEY);
                keyPurposeMap.put(MAP_KEY_PURPOSE, PURPOSE_BULK_SEARCH_RESULT);
                return keyPurposeMap;
            }
            firstObject = listToDecrypt.get(0);
        } else {
            // Single object (not a list) - could be User or Address
            firstObject = objectToDecrypt;
        }

        if (!abacEnabled){
            keyPurposeMap.put(MAP_KEY_KEY, UserConstants.USER_SELF_ENCRYPTION_KEY);
            keyPurposeMap.put(MAP_KEY_PURPOSE, PURPOSE_ABAC_DISABLED);
        }

        // Handle Address objects
        else if (firstObject instanceof org.egov.user.domain.model.Address) {
            keyPurposeMap.put(MAP_KEY_KEY, UserConstants.USER_ADDRESS_ENCRYPTION_KEY);
            keyPurposeMap.put(MAP_KEY_PURPOSE, UserConstants.USER_ADDRESS_ENCRYPTION_KEY);
        }

        else if (isUserDecryptingForSelf(objectToDecrypt, userInfo)){
            keyPurposeMap.put(MAP_KEY_KEY, UserConstants.USER_SELF_ENCRYPTION_KEY);
            keyPurposeMap.put(MAP_KEY_PURPOSE, PURPOSE_SELF);
        }


        else if (isDecryptionForIndividualUser(objectToDecrypt)){
            keyPurposeMap.put(MAP_KEY_KEY, UserConstants.USER_ENCRYPTION_KEY);
            keyPurposeMap.put(MAP_KEY_PURPOSE, PURPOSE_SINGLE_SEARCH_RESULT);
        }

        else{
            keyPurposeMap.put(MAP_KEY_KEY, UserConstants.USER_ENCRYPTION_KEY);
            keyPurposeMap.put(MAP_KEY_PURPOSE, PURPOSE_BULK_SEARCH_RESULT);
        }

        return keyPurposeMap;
    }

    private User getEncrichedandCopiedUserInfo(User userInfo) {
        List<Role> newRoleList = new ArrayList<>();
        if (userInfo.getRoles() != null) {
            for (Role role : userInfo.getRoles()) {
                Role newRole = Role.builder().code(role.getCode()).name(role.getName()).id(role.getId()).build();
                newRoleList.add(newRole);
            }
        }

        if (newRoleList.stream().filter(role -> (role.getCode() != null) && (userInfo.getType() != null) && role.getCode().equalsIgnoreCase(userInfo.getType())).count() == 0) {
            Role roleFromtype = Role.builder().code(userInfo.getType()).name(userInfo.getType()).build();
            newRoleList.add(roleFromtype);
        }

        User newuserInfo = User.builder().id(userInfo.getId()).userName(userInfo.getUserName()).name(userInfo.getName())
                .type(userInfo.getType()).mobileNumber(userInfo.getMobileNumber()).emailId(userInfo.getEmailId())
                .roles(newRoleList).tenantId(userInfo.getTenantId()).uuid(userInfo.getUuid()).build();
        return newuserInfo;
    }

    /**
     * PERMANENT FIX: Preserve user roles before decryption to prevent role loss
     */
    private Map<String, Set<org.egov.user.domain.model.Role>> preserveRolesBeforeDecryption(Object objectToDecrypt) {
        Map<String, Set<org.egov.user.domain.model.Role>> userRolesMap = new HashMap<>();
        if (objectToDecrypt == null) {
            return userRolesMap;
        }
        try {
            if (objectToDecrypt instanceof List<?> list) {
                for (Object item : list) {
                    storePreservedRoles(userRolesMap, item);
                }
            } else {
                storePreservedRoles(userRolesMap, objectToDecrypt);
            }
        } catch (Exception e) {
            log.warn("Error preserving roles before decryption", e);
        }
        return userRolesMap;
    }

    private void storePreservedRoles(Map<String, Set<org.egov.user.domain.model.Role>> userRolesMap, Object item) {
        if (!(item instanceof org.egov.user.domain.model.User user) || user.getUuid() == null) {
            return;
        }
        Set<org.egov.user.domain.model.Role> roles = user.getRoles() != null
                ? new HashSet<>(user.getRoles())
                : new HashSet<>();
        userRolesMap.put(user.getUuid(), roles);
        log.debug("ROLE PRESERVATION - Stored {} roles for user {} before decryption", roles.size(), user.getUuid());
    }

    /**
     * PERMANENT FIX: Restore user roles after decryption to prevent role loss
     */
    private void restoreRolesAfterDecryption(Object decryptedObject, Map<String, Set<org.egov.user.domain.model.Role>> userRolesMap) {
        if (decryptedObject == null) {
            return;
        }
        try {
            if (decryptedObject instanceof List<?> list) {
                for (Object item : list) {
                    restoreRolesOnUser(item, userRolesMap);
                }
            } else {
                restoreRolesOnUser(decryptedObject, userRolesMap);
            }
        } catch (Exception e) {
            log.warn("Error restoring roles after decryption", e);
        }
    }

    private void restoreRolesOnUser(Object item, Map<String, Set<org.egov.user.domain.model.Role>> userRolesMap) {
        if (!(item instanceof org.egov.user.domain.model.User user) || user.getUuid() == null) {
            return;
        }
        if (userRolesMap.containsKey(user.getUuid())) {
            Set<org.egov.user.domain.model.Role> preservedRoles = userRolesMap.get(user.getUuid());
            user.setRoles(preservedRoles);
            log.info("ROLE RESTORATION - Restored {} roles for user {} after decryption",
                    preservedRoles.size(), user.getUuid());
            return;
        }
        if (user.getRoles() == null) {
            user.setRoles(new HashSet<>());
            log.debug("ROLE INITIALIZATION - Set empty roles for user {} (no roles to preserve)", user.getUuid());
        }
    }

}
