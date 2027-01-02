package org.egov.user.web.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.user.domain.exception.MultipleUsersFoundException;
import org.egov.user.domain.model.SecureUser;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.config.OAuthTokenConstants;
import org.egov.user.domain.service.UserService;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.util.MaskUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Tag(name = "OAuth2 Authentication", description = "OAuth2 token issuance, introspection, and revocation endpoints")
@RestController
@RequestMapping("/oauth")
@Slf4j
public class CustomAuthenticationController {

    private final AuthenticationManager authenticationManager;
    private final JwtEncoder jwtEncoder;
    private final UserService userService;
    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${citizen.login.password.otp.enabled}")
    private boolean citizenLoginPasswordOtpEnabled;

    @Value("${access.token.validity.in.minutes}")
    private int accessTokenValidityInMinutes;

    @Value("${refresh.token.validity.in.minutes}")
    private int refreshTokenValidityInMinutes;

    @Value("${oauth2.token.format}")
    private String tokenFormat;

    /**
     * Constructs the custom authentication controller with required managers, services, and token stores.
     *
     * @param authenticationManager Spring authentication manager
     * @param jwtEncoder            JWT encoder for signing tokens
     * @param userService           core user service
     * @param userRepository        user persistence repository
     * @param redisTemplate         Redis template for caching OAuth tokens
     */
    @Autowired
    public CustomAuthenticationController(AuthenticationManager authenticationManager,
                                          JwtEncoder jwtEncoder,
                                          UserService userService,
                                          UserRepository userRepository,
                                          @Autowired(required = false) RedisTemplate<String, Object> redisTemplate) {
        this.authenticationManager = authenticationManager;
        this.jwtEncoder = jwtEncoder;
        this.userService = userService;
        this.userRepository = userRepository;
        this.redisTemplate = redisTemplate;
    }

    /**
     * OAuth2 token endpoint handling password and client_credentials grants.
     * Authenticates credentials, validates account active status, and issues access/refresh tokens.
     *
     * @param grantType  OAuth2 grant type ("password" or OAuthTokenConstants.GRANT_TYPE_CLIENT_CREDENTIALS)
     * @param username   username or mobile number for login
     * @param password   password or OTP string
     * @param tenantId   tenant identifier
     * @param userType   user type (CITIZEN or EMPLOYEE)
     * @param scope      token scope
     * @param isInternal internal service call flag
     * @param request    HttpServletRequest containing additional parameters
     * @return response entity containing OAuth2 token payload or error description
     */
    @Operation(
            summary = "Issue OAuth2 Access Token",
            description = "Authenticates credentials using password or client_credentials grant and issues OAuth2 access and refresh tokens."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Token issued successfully"),
            @ApiResponse(responseCode = "400", description = "Unsupported grant type or invalid request parameters"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials or inactive account"),
            @ApiResponse(responseCode = "500", description = "Token generation failed")
    })
    @PostMapping("/token")
    public ResponseEntity<?> authenticate(@RequestParam("grant_type") String grantType,
                                        @RequestParam(value = "username", required = false) String username,
                                        @RequestParam(value = "password", required = false) String password,
                                        @RequestParam(value = "tenantId", required = false) String tenantId,
                                        @RequestParam(value = "userType", required = false) String userType,
                                        @RequestParam(value = "scope", required = false) String scope,
                                        @RequestParam(value = "isInternal", required = false) String isInternal,
                                        HttpServletRequest request) {

        log.info("Custom token endpoint called with grant_type: {}", grantType);

        try {
            if (OAuthTokenConstants.GRANT_TYPE_PASSWORD.equals(grantType)) {
                return handlePasswordGrant(username, password, tenantId, userType, scope, request);
            } else if (OAuthTokenConstants.GRANT_TYPE_CLIENT_CREDENTIALS.equals(grantType)) {
                return handleClientCredentialsGrant(scope);
            } else {
                return ResponseEntity.badRequest()
                    .body(createErrorResponse(OAuthTokenConstants.UNSUPPORTED_GRANT_TYPE, "Grant type not supported: " + grantType));
            }
        } catch (BadCredentialsException e) {
            log.error("Authentication failed for user: {}", MaskUtils.maskIdentifier(username), e);
            String message = (e.getMessage() != null && e.getMessage().toLowerCase().contains("inactive"))
                    ? "Citizen account is inactive. Please contact support."
                    : "Invalid username or password";
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(createErrorResponse(OAuthTokenConstants.INVALID_GRANT, message));
        } catch (Exception e) {
            log.error("Token generation failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse(OAuthTokenConstants.SERVER_ERROR, "Token generation failed: " + e.getMessage()));
        }
    }

    private ResponseEntity<?> handlePasswordGrant(String username, String password,
                                                String tenantId, String userType,
                                                String scope, HttpServletRequest request) {

        // CRITICAL FIX: Fallback to HttpServletRequest parameters if @RequestParam didn't capture them
        // This handles cases where parameters might be in different encoding or Content-Type
        // Pattern already proven working in line 114 of this same controller
        if (username == null) {
            username = request.getParameter("username");
            // Support citizen login with mobileNumber parameter (common in UPYOG frontends)
            if (username == null) {
                username = request.getParameter("mobileNumber");
                if (username != null) {
                    log.info("Using mobileNumber parameter as username for login");
                }
            }
        }
        if (password == null) {
            password = request.getParameter("password");
        }
        if (tenantId == null) {
            tenantId = request.getParameter(OAuthTokenConstants.PARAM_TENANT_ID);
        }
        if (userType == null) {
            userType = request.getParameter("userType");
        }
        if (scope == null) {
            scope = request.getParameter("scope");
        }

        log.info("Handling password grant for user: {} in tenant: {} with userType: {}", MaskUtils.maskIdentifier(username), tenantId, userType);

        if (username == null || password == null || tenantId == null || userType == null) {
            log.error("Missing required parameters after fallback - username: {}, password: {}, tenantId: {}, userType: {}",
                     username != null, password != null, tenantId, userType);
            return ResponseEntity.badRequest()
                .body(createErrorResponse(OAuthTokenConstants.INVALID_REQUEST, "Missing required parameters"));
        }

        try {
            // Create authentication token with details
            UsernamePasswordAuthenticationToken authToken = 
                new UsernamePasswordAuthenticationToken(username, password);
            
            // Set additional details for custom authentication provider
            Map<String, Object> details = new HashMap<>();
            details.put(OAuthTokenConstants.PARAM_TENANT_ID, tenantId);
            details.put(OAuthTokenConstants.PARAM_USER_TYPE, userType);

            String selectedUserUuid = request.getParameter("selectedUserUuid");
            if (selectedUserUuid == null) {
                selectedUserUuid = request.getParameter("userUuid");
            }
            if (selectedUserUuid == null) {
                selectedUserUuid = request.getParameter("uuid");
            }
            if (selectedUserUuid != null) {
                details.put("selectedUserUuid", selectedUserUuid);
            }

            // Only set isInternal if it was explicitly passed as a parameter
            // Never hardcode it to "true" for regular user login
            if (request.getParameter("isInternal") != null) {
                details.put(OAuthTokenConstants.PARAM_IS_INTERNAL, request.getParameter("isInternal"));
            }
            authToken.setDetails(details);
            
            // Authenticate using existing providers
            Authentication authentication = authenticationManager.authenticate(authToken);
            
            if (authentication.isAuthenticated() && authentication.getPrincipal() instanceof SecureUser secureUser) {
                
                // Reset failed login attempts - SecureUser.getUser() returns contract User
                if (secureUser.getUser() != null && secureUser.getUser().getUuid() != null) {
                    try {
                        // SecureUser.getUser() already returns the contract User type
                        userService.resetFailedLoginAttempts(secureUser.getUser());
                    } catch (Exception e) {
                        log.warn("Could not reset failed login attempts for user: {} - {}", MaskUtils.maskIdentifier(username), e.getMessage());
                    }
                }

                // Track last login method
                String loginMethod = "PASSWORD";
                if ("CITIZEN".equalsIgnoreCase(userType) && citizenLoginPasswordOtpEnabled) {
                    loginMethod = "MOBILE_OTP";
                }
                if (secureUser.getUser() != null && secureUser.getUser().getId() != null) {
                    try {
                        userRepository.updateLastLoginMethod(secureUser.getUser().getId(), loginMethod);
                        secureUser.getUser().setLastLoginMethod(loginMethod);
                    } catch (Exception e) {
                        log.warn("Could not update last login method for user: {} - {}", MaskUtils.maskIdentifier(username), e.getMessage());
                    }
                }
                
                // Generate tokens
                String accessToken = generateAccessToken(secureUser, scope);
                String refreshToken = generateRefreshToken(secureUser);

                Map<String, Object> response = createSuccessResponse(accessToken, refreshToken, scope, secureUser);
                
                log.info("Successfully generated tokens for user: {}", MaskUtils.maskIdentifier(username));
                return ResponseEntity.ok(response);
            } else {
                throw new BadCredentialsException("Authentication failed - invalid user type");
            }
            
        } catch (MultipleUsersFoundException e) {
            // Edge case: In India, multiple Aadhaar/citizen accounts can be linked to a single mobile number.
            // When multiple accounts match, return the account list with masked PII so the citizen can select which account to proceed with.
            log.info("Multiple user accounts found for mobile: {}. Returning account list for selection.", MaskUtils.maskMobile(e.getMobileNumber()));
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("multipleUsersFound", true);
            response.put("userAccounts", e.getUserAccounts());
            response.put(OAuthTokenConstants.RESPONSE_INFO, createResponseInfo("Multiple user accounts found. Please select an account to proceed."));
            return ResponseEntity.ok(response);
        } catch (AuthenticationException e) {
            log.warn("Authentication failed for user: {} - {}", MaskUtils.maskIdentifier(username), e.getMessage());

            if (e.getMessage() != null && e.getMessage().toLowerCase().contains("inactive")) {
                throw e;
            }

            // Handle failed login using existing service
            try {
                RequestInfo requestInfo = RequestInfo.builder()
                    .action("authenticate")
                    .ts(System.currentTimeMillis())
                    .build();
                User user = userService.getUniqueUser(username, tenantId, UserType.fromValue(userType), requestInfo);
                if (user != null) {
                    userService.handleFailedLogin(user, getClientIpAddress(request), requestInfo);
                }
            } catch (Exception ex) {
                log.warn("Could not handle failed login for user: {} - {}", MaskUtils.maskIdentifier(username), ex.getMessage());
            }
            
            throw new BadCredentialsException("Invalid username or password");
        } catch (Exception e) {
            log.error("Unexpected error during password grant", e);
            throw new RuntimeException("Authentication failed", e);
        }
    }

    private ResponseEntity<?> handleClientCredentialsGrant(String scope) {
        log.info("Handling client credentials grant");
        
        try {
            String accessToken = generateClientCredentialsToken(scope);
            
            Map<String, Object> response = new HashMap<>();
            response.put(OAuthTokenConstants.ACCESS_TOKEN, accessToken);
            response.put(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.TOKEN_TYPE_BEARER);
            response.put("expires_in", accessTokenValidityInMinutes * 60);
            response.put(OAuthTokenConstants.PARAM_SCOPE, scope != null ? scope : OAuthTokenConstants.DEFAULT_SCOPE);
            
            Map<String, Object> responseInfo = createResponseInfo(OAuthTokenConstants.CLIENT_ACCESS_TOKEN_MSG);
            response.put(OAuthTokenConstants.RESPONSE_INFO, responseInfo);
            response.put(OAuthTokenConstants.GRANT_TYPE, OAuthTokenConstants.GRANT_TYPE_CLIENT_CREDENTIALS);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error generating client credentials token", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse(OAuthTokenConstants.SERVER_ERROR, "Failed to generate client credentials token"));
        }
    }

    /**
     * Convert domain User to contract User for UserService method compatibility
     */

    private String generateAccessToken(SecureUser secureUser, String scope) {
        if (OAuthTokenConstants.FORMAT_OPAQUE.equals(tokenFormat)) {
            return generateOpaqueAccessToken(secureUser, scope);
        } else {
            return generateJwtAccessToken(secureUser, scope);
        }
    }

    private String generateOpaqueAccessToken(SecureUser secureUser, String scope) {
        // Generate UUID-based token
        String tokenValue = UUID.randomUUID().toString();

        // Store token metadata in Redis
        Map<String, Object> tokenMetadata = new HashMap<>();

        org.egov.user.web.contract.auth.User user = secureUser.getUser();
        if (user != null) {
            // CRITICAL FIX: Decrypt user data BEFORE storing in Redis
            // This ensures that subsequent token lookups (_details endpoint) have decrypted data
            // Without this, CITIZEN users get encrypted mobile numbers in token metadata
            // because ABAC policy cannot validate "Self" purpose with encrypted identifiers in RequestInfo
            org.egov.user.web.contract.auth.User userToStore = user;
            try {
                log.info("REDIS STORE: Attempting to decrypt user data before storing. User ID: {}, Type: {}",
                    user.getId(), user.getType());
                org.egov.user.domain.model.User domainUser = convertContractToDomainUser(user);
                org.egov.user.domain.model.User decryptedDomainUser = userService.decryptUserWithContext(domainUser, user);
                userToStore = convertToContractUser(decryptedDomainUser);

                // Check if mobile number was successfully decrypted
                boolean mobileDecrypted = userToStore.getMobileNumber() != null &&
                    !userToStore.getMobileNumber().contains("|");
                log.info("REDIS STORE: User data decryption completed. Mobile decrypted: {}, UserName decrypted: {}",
                    mobileDecrypted,
                    userToStore.getUserName() != null && !userToStore.getUserName().contains("|"));
            } catch (Exception e) {
                log.warn("REDIS STORE: Failed to decrypt user data, storing encrypted data. Error: {} - {}",
                    e.getClass().getSimpleName(), e.getMessage());
                // Fall back to storing encrypted data (maintains backward compatibility)
                userToStore = user;
            }

            // Log roles before storing
            log.info("REDIS STORE: User {} has {} roles", MaskUtils.maskIdentifier(userToStore.getUserName()),
                     userToStore.getRoles() != null ? userToStore.getRoles().size() : "null");

            // Store minimal user data (now decrypted if decryption succeeded)
            Map<String, Object> userInfo = new HashMap<>();
            userInfo.put("id", userToStore.getId());
            userInfo.put("uuid", userToStore.getUuid());
            userInfo.put(OAuthTokenConstants.USER_NAME, userToStore.getUserName());
            userInfo.put("name", userToStore.getName());
            userInfo.put("mobileNumber", userToStore.getMobileNumber());
            userInfo.put("emailId", userToStore.getEmailId());
            userInfo.put("locale", userToStore.getLocale());
            userInfo.put("type", userToStore.getType());
            userInfo.put(OAuthTokenConstants.PARAM_TENANT_ID, userToStore.getTenantId());
            userInfo.put(OAuthTokenConstants.ACTIVE, userToStore.isActive());
            userInfo.put("lastLoginMethod", userToStore.getLastLoginMethod());

            // CRITICAL FIX: Convert roles to serializable format for Redis
            // Redis cannot properly serialize/deserialize Set<Role> objects
            // So we convert to List<Map<String, String>> which preserves all role data
            if (userToStore.getRoles() != null && !userToStore.getRoles().isEmpty()) {
                List<Map<String, String>> rolesList = userToStore.getRoles().stream()
                    .map(role -> {
                        Map<String, String> roleMap = new HashMap<>();
                        roleMap.put("code", role.getCode());
                        roleMap.put("name", role.getName());
                        roleMap.put(OAuthTokenConstants.PARAM_TENANT_ID, role.getTenantId());
                        return roleMap;
                    })
                    .toList();
                userInfo.put("roles", rolesList);
                log.info("REDIS STORE: Converted {} roles to Map format for Redis storage", rolesList.size());
                rolesList.forEach(roleMap ->
                    log.info("  REDIS STORE: Storing role - code: {}, name: {}, tenantId: {}",
                        roleMap.get("code"), roleMap.get("name"), roleMap.get(OAuthTokenConstants.PARAM_TENANT_ID))
                );
            } else {
                userInfo.put("roles", new ArrayList<>());
                log.warn("REDIS STORE: User has null/empty roles, storing empty list");
            }

            tokenMetadata.put(OAuthTokenConstants.USER_REQUEST, userInfo);
            tokenMetadata.put("uuid", userToStore.getUuid());
            tokenMetadata.put(OAuthTokenConstants.USER_ID, userToStore.getId());
            tokenMetadata.put(OAuthTokenConstants.USER_NAME, userToStore.getUserName());
            tokenMetadata.put(OAuthTokenConstants.PARAM_USER_TYPE, userToStore.getType());
            tokenMetadata.put(OAuthTokenConstants.PARAM_TENANT_ID, userToStore.getTenantId());
        }
        
        // Add ResponseInfo
        Map<String, Object> responseInfo = createResponseInfo(OAuthTokenConstants.ACCESS_TOKEN_GENERATED_MSG);
        tokenMetadata.put(OAuthTokenConstants.RESPONSE_INFO, responseInfo);
        tokenMetadata.put(OAuthTokenConstants.PARAM_SCOPE, scope != null ? scope : OAuthTokenConstants.DEFAULT_SCOPE);
        tokenMetadata.put(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.ACCESS_TOKEN);

        // Store in Redis with expiration
        String key = OAuthTokenConstants.ACCESS_TOKEN_KEY_PREFIX + tokenValue;
        redisTemplate.opsForValue().set(key, tokenMetadata, accessTokenValidityInMinutes, TimeUnit.MINUTES);
        
        return tokenValue;
    }

    private String generateJwtAccessToken(SecureUser secureUser, String scope) {
        Instant now = Instant.now();
        Instant expiry = now.plus(accessTokenValidityInMinutes, ChronoUnit.MINUTES);
        
        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
            .issuer(OAuthTokenConstants.ISSUER)
            .subject(secureUser.getUsername())
            .audience(List.of(OAuthTokenConstants.CLIENT_ID))
            .issuedAt(now)
            .expiresAt(expiry)
            .claim(OAuthTokenConstants.PARAM_SCOPE, scope != null ? scope : OAuthTokenConstants.DEFAULT_SCOPE)
            .claim(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.ACCESS_TOKEN);

        // Add user-specific claims - SecureUser.getUser() returns contract User
        org.egov.user.web.contract.auth.User user = secureUser.getUser();
        if (user != null) {
            claimsBuilder
                .claim(OAuthTokenConstants.USER_ID, user.getId())
                .claim(OAuthTokenConstants.USER_NAME, user.getUserName())
                .claim(OAuthTokenConstants.PARAM_USER_TYPE, user.getType())
                .claim(OAuthTokenConstants.PARAM_TENANT_ID, user.getTenantId())
                .claim("lastLoginMethod", user.getLastLoginMethod())
                .claim("UserRequest", user);
        }

        // Add ResponseInfo
        Map<String, Object> responseInfo = createResponseInfo(OAuthTokenConstants.ACCESS_TOKEN_GENERATED_MSG);
        claimsBuilder.claim("ResponseInfo", responseInfo);

        JwtClaimsSet claims = claimsBuilder.build();
        return this.jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private String generateRefreshToken(SecureUser secureUser) {
        if (OAuthTokenConstants.FORMAT_OPAQUE.equals(tokenFormat)) {
            return generateOpaqueRefreshToken(secureUser);
        } else {
            return generateJwtRefreshToken(secureUser);
        }
    }

    private String generateOpaqueRefreshToken(SecureUser secureUser) {
        // Generate UUID-based refresh token
        String tokenValue = UUID.randomUUID().toString();
        
        // Store refresh token metadata in Redis
        Map<String, Object> tokenMetadata = new HashMap<>();
        tokenMetadata.put("tokenType", OAuthTokenConstants.REFRESH_TOKEN);
        tokenMetadata.put("issuedAt", Instant.now().toEpochMilli());
        
        // Store minimal data for refresh tokens
        if (secureUser != null) {
            tokenMetadata.put("subject", secureUser.getUsername());
            org.egov.user.web.contract.auth.User user = secureUser.getUser();
            if (user != null) {
                tokenMetadata.put(OAuthTokenConstants.USER_ID, user.getId());
                tokenMetadata.put(OAuthTokenConstants.PARAM_TENANT_ID, user.getTenantId());
            }
        }
        
        // Store in Redis with expiration
        String key = OAuthTokenConstants.REFRESH_TOKEN_KEY_PREFIX + tokenValue;
        redisTemplate.opsForValue().set(key, tokenMetadata, refreshTokenValidityInMinutes, TimeUnit.MINUTES);
        
        return tokenValue;
    }

    private String generateJwtRefreshToken(SecureUser secureUser) {
        Instant now = Instant.now();
        Instant expiry = now.plus(refreshTokenValidityInMinutes, ChronoUnit.MINUTES);
        
        org.egov.user.web.contract.auth.User user = secureUser.getUser();
        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
            .issuer(OAuthTokenConstants.ISSUER)
            .subject(secureUser.getUsername())
            .audience(List.of(OAuthTokenConstants.CLIENT_ID))
            .issuedAt(now)
            .expiresAt(expiry)
            .claim(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.REFRESH_TOKEN);
        
        if (user != null) {
            claimsBuilder
                .claim(OAuthTokenConstants.USER_ID, user.getId())
                .claim(OAuthTokenConstants.PARAM_TENANT_ID, user.getTenantId());
        }
        
        JwtClaimsSet claims = claimsBuilder.build();
        return this.jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private String generateClientCredentialsToken(String scope) {
        if (OAuthTokenConstants.FORMAT_OPAQUE.equals(tokenFormat)) {
            return generateOpaqueClientCredentialsToken(scope);
        } else {
            return generateJwtClientCredentialsToken(scope);
        }
    }

    private String generateOpaqueClientCredentialsToken(String scope) {
        // Generate UUID-based token for client credentials
        String tokenValue = UUID.randomUUID().toString();
        
        // Store token metadata in Redis
        Map<String, Object> tokenMetadata = new HashMap<>();
        tokenMetadata.put(OAuthTokenConstants.PARAM_SCOPE, scope != null ? scope : OAuthTokenConstants.DEFAULT_SCOPE);
        tokenMetadata.put(OAuthTokenConstants.GRANT_TYPE, OAuthTokenConstants.GRANT_TYPE_CLIENT_CREDENTIALS);
        tokenMetadata.put(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.ACCESS_TOKEN);
        tokenMetadata.put("subject", OAuthTokenConstants.CLIENT_ID);
        
        // Add ResponseInfo
        Map<String, Object> responseInfo = createResponseInfo(OAuthTokenConstants.CLIENT_ACCESS_TOKEN_MSG);
        tokenMetadata.put(OAuthTokenConstants.RESPONSE_INFO, responseInfo);

        // Store in Redis with expiration
        String key = OAuthTokenConstants.ACCESS_TOKEN_KEY_PREFIX + tokenValue;
        redisTemplate.opsForValue().set(key, tokenMetadata, accessTokenValidityInMinutes, TimeUnit.MINUTES);
        
        return tokenValue;
    }

    private String generateJwtClientCredentialsToken(String scope) {
        Instant now = Instant.now();
        Instant expiry = now.plus(accessTokenValidityInMinutes, ChronoUnit.MINUTES);
        
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(OAuthTokenConstants.ISSUER)
            .subject(OAuthTokenConstants.CLIENT_ID)
            .audience(List.of(OAuthTokenConstants.CLIENT_ID))
            .issuedAt(now)
            .expiresAt(expiry)
            .claim(OAuthTokenConstants.PARAM_SCOPE, scope != null ? scope : OAuthTokenConstants.DEFAULT_SCOPE)
            .claim(OAuthTokenConstants.GRANT_TYPE, OAuthTokenConstants.GRANT_TYPE_CLIENT_CREDENTIALS)
            .claim(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.ACCESS_TOKEN)
            .build();

        return this.jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private Map<String, Object> createSuccessResponse(String accessToken, String refreshToken,
                                                    String scope, SecureUser secureUser) {
        Map<String, Object> response = new HashMap<>();
        response.put(OAuthTokenConstants.ACCESS_TOKEN, accessToken);
        response.put(OAuthTokenConstants.REFRESH_TOKEN, refreshToken);
        response.put(OAuthTokenConstants.TOKEN_TYPE, OAuthTokenConstants.TOKEN_TYPE_BEARER);
        response.put("expires_in", accessTokenValidityInMinutes * 60);
        response.put(OAuthTokenConstants.PARAM_SCOPE, scope != null ? scope : OAuthTokenConstants.DEFAULT_SCOPE);

        Map<String, Object> responseInfo = createResponseInfo(OAuthTokenConstants.ACCESS_TOKEN_GENERATED_MSG);
        response.put(OAuthTokenConstants.RESPONSE_INFO, responseInfo);

        // UPDATED: User data is already decrypted in generateOpaqueAccessToken before storing in Redis
        // So we can use it directly without additional decryption
        // This was previously causing redundant decryption attempts
        org.egov.user.web.contract.auth.User contractUser = secureUser.getUser();
        if (contractUser != null) {
            // Check if data needs decryption (for backward compatibility or if stored before this fix)
            boolean needsDecryption = contractUser.getMobileNumber() != null &&
                contractUser.getMobileNumber().contains("|");

            if (needsDecryption) {
                log.info("Token response: User data appears encrypted, attempting decryption. User: {}",
                    contractUser.getId());
                try {
                    // Convert contract user to domain user for decryption
                    org.egov.user.domain.model.User domainUser = convertContractToDomainUser(contractUser);
                    // Decrypt user with proper authenticated context
                    org.egov.user.domain.model.User decryptedDomainUser = userService.decryptUserWithContext(domainUser, contractUser);
                    // Convert back to contract user for response
                    org.egov.user.web.contract.auth.User decryptedUser = convertToContractUser(decryptedDomainUser);
                    log.info("Token response: User data decrypted successfully");
                    response.put(OAuthTokenConstants.USER_REQUEST, decryptedUser);
                } catch (Exception e) {
                    log.error("Token response: Failed to decrypt user data: {}", e.getMessage(), e);
                    log.info("Token response: Falling back to as-is user data");
                    response.put(OAuthTokenConstants.USER_REQUEST, contractUser);
                }
            } else {
                // Data is already decrypted (new flow after this fix)
                log.info("Token response: User data already decrypted, using as-is. User: {}", contractUser.getId());
                response.put(OAuthTokenConstants.USER_REQUEST, contractUser);
            }
        }

        return response;
    }

    /**
     * Convert contract User to domain User for decryption
     */
    private org.egov.user.domain.model.User convertContractToDomainUser(org.egov.user.web.contract.auth.User contractUser) {
        if (contractUser == null) {
            return null;
        }

        return org.egov.user.domain.model.User.builder()
            .id(contractUser.getId())
            .uuid(contractUser.getUuid())
            .username(contractUser.getUserName())
            .name(contractUser.getName())
            .mobileNumber(contractUser.getMobileNumber())
            .emailId(contractUser.getEmailId())
            .locale(contractUser.getLocale())
            .active(contractUser.isActive())
            .type(contractUser.getType() != null ? UserType.fromValue(contractUser.getType()) : null)
            .tenantId(contractUser.getTenantId())
            .fatherName(contractUser.getFatherName())
            .motherName(contractUser.getMotherName())
            .spouseName(contractUser.getSpouseName())
            .isIdentityVerified(contractUser.getIsIdentityVerified())
            .identityVerifiedDate(contractUser.getIdentityVerifiedDate() != null ? new Date(contractUser.getIdentityVerifiedDate()) : null)
            .identityVerifiedSource(contractUser.getIdentityVerifiedSource())
            .lastResyncDate(contractUser.getLastResyncDate() != null ? new Date(contractUser.getLastResyncDate()) : null)
            .edittedCount(contractUser.getEdittedCount())
            .lastLoginMethod(contractUser.getLastLoginMethod())
            .roles(contractUser.getRoles() != null ?
                contractUser.getRoles().stream()
                    .map(role -> org.egov.user.domain.model.Role.builder()
                        .name(role.getName())
                        .code(role.getCode())
                        .tenantId(role.getTenantId())
                        .build())
                    .collect(Collectors.toSet()) : null)
            .build();
    }

    /**
     * Convert domain User to contract User
     */
    private org.egov.user.web.contract.auth.User convertToContractUser(org.egov.user.domain.model.User domainUser) {
        if (domainUser == null) {
            return null;
        }

        return org.egov.user.web.contract.auth.User.builder()
            .id(domainUser.getId())
            .uuid(domainUser.getUuid())
            .userName(domainUser.getUsername())
            .name(domainUser.getName())
            .mobileNumber(domainUser.getMobileNumber())
            .emailId(domainUser.getEmailId())
            .locale(domainUser.getLocale())
            .active(domainUser.getActive())
            .type(domainUser.getType() != null ? domainUser.getType().name() : null)
            .tenantId(domainUser.getTenantId())
            .fatherName(domainUser.getFatherName())
            .motherName(domainUser.getMotherName())
            .spouseName(domainUser.getSpouseName())
            .isIdentityVerified(domainUser.getIsIdentityVerified())
            .identityVerifiedDate(domainUser.getIdentityVerifiedDate() != null ? domainUser.getIdentityVerifiedDate().getTime() : null)
            .identityVerifiedSource(domainUser.getIdentityVerifiedSource())
            .lastResyncDate(domainUser.getLastResyncDate() != null ? domainUser.getLastResyncDate().getTime() : null)
            .edittedCount(domainUser.getEdittedCount())
            .lastLoginMethod(domainUser.getLastLoginMethod())
            .roles(convertRoles(domainUser.getRoles()))
            .build();
    }

    /**
     * Convert domain Roles to contract Roles
     */
    private Set<org.egov.user.web.contract.auth.Role> convertRoles(Set<org.egov.user.domain.model.Role> domainRoles) {
        if (domainRoles == null) {
            return new HashSet<>();
        }

        return domainRoles.stream()
            .map(domainRole -> new org.egov.user.web.contract.auth.Role(domainRole))
            .collect(Collectors.toSet());
    }

    private Map<String, Object> createResponseInfo(String status) {
        Map<String, Object> responseInfo = new LinkedHashMap<>();
        responseInfo.put("api_id", "");
        responseInfo.put("ver", "1.0");
        responseInfo.put("ts", System.currentTimeMillis());
        responseInfo.put("res_msg_id", "");
        responseInfo.put("msg_id", "");
        responseInfo.put("status", status);
        return responseInfo;
    }

    private Map<String, Object> createErrorResponse(String error, String description) {
        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put(OAuthTokenConstants.ERROR, error);
        errorResponse.put("error_description", description);
        return errorResponse;
    }

    private String getClientIpAddress(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }
        
        return request.getRemoteAddr();
    }

    /**
     * Token introspection endpoint for opaque tokens
     */
    @Operation(
            summary = "Introspect OAuth2 Token",
            description = "Validates an opaque access or refresh token and returns its active status and metadata."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Token introspection result returned")
    })
    @PostMapping("/introspect")
    public ResponseEntity<?> introspectToken(@RequestParam("token") String token,
                                           @RequestParam(value = "token_type_hint", required = false) String tokenTypeHint) {
        try {
            if (OAuthTokenConstants.FORMAT_OPAQUE.equals(tokenFormat)) {
                // Handle opaque token introspection
                Map<String, Object> tokenMetadata;
                
                if (OAuthTokenConstants.REFRESH_TOKEN.equals(tokenTypeHint)) {
                    String key = OAuthTokenConstants.REFRESH_TOKEN_KEY_PREFIX + token;
                    tokenMetadata = (Map<String, Object>) redisTemplate.opsForValue().get(key);
                } else {
                    // Default to access token
                    String key = OAuthTokenConstants.ACCESS_TOKEN_KEY_PREFIX + token;
                    tokenMetadata = (Map<String, Object>) redisTemplate.opsForValue().get(key);
                }
                
                if (tokenMetadata != null) {
                    Map<String, Object> response = new HashMap<>();
                    response.put(OAuthTokenConstants.ACTIVE, true);
                    response.putAll(tokenMetadata);
                    return ResponseEntity.ok(response);
                } else {
                    Map<String, Object> response = new HashMap<>();
                    response.put(OAuthTokenConstants.ACTIVE, false);
                    return ResponseEntity.ok(response);
                }
            } else {
                // For JWT tokens, return active=false as they are self-contained
                Map<String, Object> response = new HashMap<>();
                response.put(OAuthTokenConstants.ACTIVE, false);
                response.put(OAuthTokenConstants.ERROR, "JWT tokens do not require introspection");
                return ResponseEntity.ok(response);
            }
        } catch (Exception e) {
            log.error("Error during token introspection", e);
            Map<String, Object> response = new HashMap<>();
            response.put(OAuthTokenConstants.ACTIVE, false);
            response.put(OAuthTokenConstants.ERROR, "introspection_failed");
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Token revocation endpoint
     */
    @Operation(
            summary = "Revoke OAuth2 Token",
            description = "Revokes an active opaque access or refresh token from the token store."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Token revoked successfully"),
            @ApiResponse(responseCode = "500", description = "Failed to revoke token")
    })
    @PostMapping("/revoke")
    public ResponseEntity<?> revokeToken(@RequestParam("token") String token,
                                       @RequestParam(value = "token_type_hint", required = false) String tokenTypeHint) {
        try {
            if (OAuthTokenConstants.FORMAT_OPAQUE.equals(tokenFormat)) {
                if (OAuthTokenConstants.REFRESH_TOKEN.equals(tokenTypeHint)) {
                    String key = OAuthTokenConstants.REFRESH_TOKEN_KEY_PREFIX + token;
                    redisTemplate.delete(key);
                } else {
                    // Default to access token
                    String key = OAuthTokenConstants.ACCESS_TOKEN_KEY_PREFIX + token;
                    redisTemplate.delete(key);
                }
            }
            
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("Error during token revocation", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(createErrorResponse(OAuthTokenConstants.SERVER_ERROR, "Failed to revoke token"));
        }
    }
}