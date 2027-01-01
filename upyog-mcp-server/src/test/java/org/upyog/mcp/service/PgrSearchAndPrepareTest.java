package org.upyog.mcp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.upyog.mcp.client.RequestInfoBuilder;
import org.upyog.mcp.client.RestGatewayClient;
import org.upyog.mcp.config.McpProperties;
import org.upyog.mcp.guard.ConfirmationTokenService;
import org.upyog.mcp.guard.SingleUseStore;
import org.upyog.mcp.guard.TenantValidator;
import org.upyog.mcp.mapper.PiiMasker;
import org.upyog.mcp.mapper.ResponseProjector;
import org.upyog.mcp.mapper.SchemaValidator;
import org.upyog.mcp.registry.BodyBuilder;
import org.upyog.mcp.registry.DescriptorLoader;
import org.upyog.mcp.registry.DescriptorRegistry;
import org.upyog.mcp.web.AuthenticatedUser;
import org.upyog.mcp.web.UserContextHolder;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PgrSearchAndPrepareTest {

    private final com.github.tomakehurst.wiremock.WireMockServer server =
            new com.github.tomakehurst.wiremock.WireMockServer(wireMockConfig().dynamicPort());

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        if (server.isRunning()) {
            server.stop();
        }
    }

    @Test
    void searchSendsRequestInfoAndMasksResponse() throws Exception {
        server.start();
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", server.port());
        server.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/pgr-services/v2/request/_search"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                        {"ServiceWrappers":[{"service":{"serviceRequestId":"PGR-1","applicationStatus":"PENDINGFORASSIGNMENT","serviceCode":"Garbage","description":"overflow","tenantId":"pg.citya","citizen":{"mobileNumber":"9999999999"}}}]}
                        """)));
        McpOperations operations = operations(server.port());
        UserContextHolder.set(citizen());
        Map<String, Object> result = operations.search("pgr", new ObjectMapper().readTree("""
                {"tenantId":"pg.citya","serviceRequestId":"PGR-1"}
                """), 0, 10);
        String json = new ObjectMapper().writeValueAsString(result);
        assertTrue(json.contains("PGR-1"));
        assertFalse(json.contains("9999999999"));
        verify(postRequestedFor(urlPathEqualTo("/pgr-services/v2/request/_search"))
                .withQueryParam("tenantId", equalTo("pg.citya"))
                .withRequestBody(containing("\"authToken\":\"token-1\""))
                .withRequestBody(containing("\"correlationId\":\"corr-1\"")));
    }

    @Test
    void prepareDoesNotCallCreate() throws Exception {
        server.start();
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", server.port());
        AtomicInteger posts = new AtomicInteger();
        server.addMockServiceRequestListener((request, response) -> posts.incrementAndGet());
        McpOperations operations = operations(server.port());
        UserContextHolder.set(citizen());
        Map<String, Object> prepared = operations.prepare("pgr", "create", new ObjectMapper().readTree("""
        {
            "tenantId": "pg.citya",
            "serviceCode": "Garbage",
            "priority": "HIGH",
            "description": "lane is dirty",
            "address": {
                "city": "City A",
                "district": "District A",
                "region": "Region A",
                "state": "State",
                "locality": {
                "code": "JLC478"
                },
                "geoLocation": {}
            }
        }

                """));
        assertEquals(true, prepared.get("readyForConfirmation"));
        assertEquals(0, posts.get());
        verify(0, postRequestedFor(urlPathEqualTo("/pgr-services/v2/request/_create")));
    }

    /**
     * Verifies that {@code slot_search} sends {@code advertisementSlotSearchCriteria} in the JSON body
     * for {@code advertisement}, query parameters for {@code venue-booking}, and rejects unsupported services.
     */

    @Test
    void slotSearchSupportsRequestBodyForAdvertisementAndQueryForVenueBooking() throws Exception {
        server.start();
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", server.port());
        server.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/adv-services/booking/v1/_slot-search"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                        {"advertisementSlotAvailabiltityDetails":[{"addType":"Hoarding","location":"Market","faceArea":"20","nightLight":false,"bookingDate":"2026-12-25","tenantId":"pg.citya","slotStaus":"AVAILABLE"}]}
                        """)));
        server.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/chb-services/booking/v1/_slot-search"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                        {"hallSlotAvailabiltityDetails":[{"venueCode":"CENTRAL_PARK","code":"CP_1","bookingDate":"2026-12-25","fromTime":"06:00","toTime":"12:00","tenantId":"pg.mohali","slotStaus":"AVAILABLE"}]}
                        """)));

        McpOperations operations = operations(server.port());
        UserContextHolder.set(citizen());
        ObjectMapper mapper = new ObjectMapper();

        Map<String, Object> advResult = operations.slotSearch("advertisement", mapper.readTree("""
                {"tenantId":"pg.citya","addType":"Hoarding","location":"Market","faceArea":"20","nightLight":false,"bookingStartDate":"2026-12-25","bookingEndDate":"2026-12-26"}
                """));
        assertTrue(mapper.writeValueAsString(advResult).contains("AVAILABLE"));
        verify(postRequestedFor(urlPathEqualTo("/adv-services/booking/v1/_slot-search"))
                .withRequestBody(containing("\"advertisementSlotSearchCriteria\""))
                .withRequestBody(containing("\"addType\":\"Hoarding\"")));

        Map<String, Object> chbResult = operations.slotSearch("venue-booking", mapper.readTree("""
                {"tenantId":"pg.mohali","venueCode":"CENTRAL_PARK","unitCode":"CP_1","bookingStartDate":"2026-12-25","bookingEndDate":"2026-12-26","fromTime":"06:00","toTime":"12:00"}
                """));
        assertTrue(mapper.writeValueAsString(chbResult).contains("CENTRAL_PARK"));
        verify(postRequestedFor(urlPathEqualTo("/chb-services/booking/v1/_slot-search"))
                .withQueryParam("venueCode", equalTo("CENTRAL_PARK"))
                .withQueryParam("bookingStartDate", equalTo("2026-12-25")));

        McpException unsupported = assertThrows(McpException.class, () -> operations.slotSearch("pgr",
                mapper.readTree("{\"tenantId\":\"pg.citya\"}")));
        assertEquals("UNKNOWN_OPERATION", unsupported.getCode());
    }

    @Test
    void unknownFieldIsRejected() {
        server.start();
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", server.port());
        McpOperations operations = operations(server.port());
        UserContextHolder.set(citizen());
        McpException exception = assertThrows(McpException.class, () -> operations.search("pgr",
                new ObjectMapper().readTree("{\"tenantId\":\"pg.citya\",\"url\":\"https://evil.example\"}"), 0, 10));
        assertEquals("INVALID_INPUT", exception.getCode());
    }

        /**
     * Verifies that {@code advertisement} and {@code venue-booking} accept either {@code addressId}
     * or an {@code AddressV2} {@code address} object, populate {@code userUuid} from the authenticated
     * caller, and reject legacy address keys or payloads missing both {@code addressId} and {@code address}.
     */
    @Test
    void advertisementAndVenueBookingSupportAddressV2OrAddressId() throws Exception {
        server.start();
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", server.port());
        server.stubFor(com.github.tomakehurst.wiremock.client.WireMock.post(urlPathEqualTo("/filestore/v1/files"))
                .willReturn(aResponse().withHeader("Content-Type", "application/json")
                        .withBody("{\"files\":[{\"fileStoreId\":\"fs-1\"}]}")));

        McpOperations operations = operations(server.port());
        UserContextHolder.set(citizen());
        ObjectMapper mapper = new ObjectMapper();

        String advDocs = """
                [
                  {"documentType":"APPLICANT.ADVERTISEMENT.SAMPLE.DOC","fileName":"s.pdf","contentType":"application/pdf","contentBase64":"JVBERi0xLjQK"},
                  {"documentType":"APPLICANT.ADDRESSPROOF.ELECTRICITYBILL","fileName":"a.pdf","contentType":"application/pdf","contentBase64":"JVBERi0xLjQK"},
                  {"documentType":"APPLICANT.IDENTITYPROOF.AADHAAR","fileName":"i.pdf","contentType":"application/pdf","contentBase64":"JVBERi0xLjQK"}
                ]
                """;
        String advCart = """
                [{"addType":"DIGITAL_SCREEN","location":"JOR_BAGH","faceArea":"DECORATIVE_KIOSK","nightLight":true,"bookingDate":"2027-01-08","bookingFromTime":"06:00","bookingToTime":"05:59","status":"BOOKING_CREATED"}]
                """;

        // 1. ADV with existing addressId (no address object)
        Map<String, Object> advById = operations.prepare("advertisement", "create", mapper.readTree("""
                {"tenantId":"pg.citya","addressId":10010,"cartDetails":%s,"documents":%s}
                """.formatted(advCart, advDocs)));
        assertEquals(true, advById.get("readyForConfirmation"));
        String advByIdSummary = String.valueOf(advById.get("summary"));
        assertTrue(advByIdSummary.contains("\"addressId\":10010"));
        assertTrue(advByIdSummary.contains("\"userUuid\":\"user-1\""));

        // 2. ADV with new AddressV2 object (no addressId)
        Map<String, Object> advByAddr = operations.prepare("advertisement", "create", mapper.readTree("""
                {"tenantId":"pg.citya","cartDetails":%s,"address":{"houseNumber":"1","streetName":"Main St","address":"1, Main St","city":"1013","locality":"JLC478","pinCode":"110001","landmark":"Park","type":"OTHER"},"documents":%s}
                """.formatted(advCart, advDocs)));
        assertEquals(true, advByAddr.get("readyForConfirmation"));
        String advByAddrSummary = String.valueOf(advByAddr.get("summary"));
        assertTrue(advByAddrSummary.contains("\"houseNumber\":\"1\""));
        assertTrue(advByAddrSummary.contains("\"pinCode\":\"110001\""));

        // 3. ADV missing both addressId and address -> INVALID_INPUT
        McpException advMissing = assertThrows(McpException.class, () -> operations.prepare("advertisement", "create", mapper.readTree("""
                {"tenantId":"pg.citya","cartDetails":%s,"documents":%s}
                """.formatted(advCart, advDocs))));
        assertEquals("INVALID_INPUT", advMissing.getCode());

        // 4. ADV with legacy address keys -> INVALID_INPUT
        McpException advLegacy = assertThrows(McpException.class, () -> operations.prepare("advertisement", "create", mapper.readTree("""
                {"tenantId":"pg.citya","cartDetails":%s,"address":{"houseNo":"1","addressLine1":"Main St","city":"1013","locality":"JLC478","pincode":"110001","landmark":"Park"},"documents":%s}
                """.formatted(advCart, advDocs))));
        assertEquals("INVALID_INPUT", advLegacy.getCode());

        // 5. CHB with existing addressId (no address object)
        String chbSlots = """
                [{"bookingDate":"2026-12-15","bookingFromTime":"06:00","bookingToTime":"12:00","unitCode":"CP_1","capacity":"100","status":"BOOKING_CREATED"}]
                """;
        Map<String, Object> chbById = operations.prepare("venue-booking", "create", mapper.readTree("""
                {"tenantId":"pg.citya","addressId":10010,"venueCode":"CENTRAL_PARK","venueType":"PARKS","purpose":{"purpose":"Marriage"},"purposeDescription":"Family","specialCategory":{"category":"None"},"applicantDetail":{"accountNumber":"1234567890","ifscCode":"SBIN0000001","bankName":"State Bank of India","bankBranchName":"Main Branch","accountHolderName":"Citizen Name"},"bookingSlotDetails":%s,"documents":%s}
                """.formatted(chbSlots, advDocs)));
        assertEquals(true, chbById.get("readyForConfirmation"));
        assertTrue(String.valueOf(chbById.get("summary")).contains("\"addressId\":10010"));
        assertTrue(String.valueOf(chbById.get("summary")).contains("\"userUuid\":\"user-1\""));
    }

    private McpOperations operations(int port) {
        org.slf4j.MDC.put(RequestInfoBuilder.CORRELATION_MDC, "corr-1");
        ObjectMapper objectMapper = new ObjectMapper();
        McpProperties properties = new McpProperties();
        properties.setGatewayBaseUrl("http://localhost:" + port);
        properties.setTokenSecret("01234567890123456789012345678901");
        properties.setUiBaseUrl("http://localhost:3000");
        properties.setAllowedGatewayPrefixes(List.of("/pgr-services/", "/property-services/", "/adv-services/",
                "/chb-services/", "/billing-service/", "/egov-mdms-service/", "/filestore/", "/user/", "/access/"));
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(5));
        RestClient client = RestClient.builder().baseUrl(properties.getGatewayBaseUrl()).requestFactory(factory).build();
        RestGatewayClient gateway = new RestGatewayClient(client, client, objectMapper, CircuitBreakerRegistry.ofDefaults());
        DescriptorRegistry registry = new DescriptorRegistry();
        try {
            registry.replace(new DescriptorLoader(registry, properties).read("classpath:descriptors/*.yaml"));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
        PiiMasker masker = new PiiMasker();
        return new McpOperations(registry, gateway, new RequestInfoBuilder(objectMapper, properties),
                new BodyBuilder(objectMapper),
                new SchemaValidator(objectMapper), new ResponseProjector(objectMapper, masker, properties), masker,
                new TenantValidator(), new ConfirmationTokenService(objectMapper, properties), new MemoryStore(),
                properties, objectMapper, new RateLimitService(properties));
    }

    private static AuthenticatedUser citizen() {
        return new AuthenticatedUser("user-1", "CITIZEN", "pg", List.of("CITIZEN"), List.of("pg"), "token-1");
    }

    private static final class MemoryStore implements SingleUseStore {
        private final ConcurrentHashMap<String, String> values = new ConcurrentHashMap<>();

        @Override
        public boolean consumeOnce(String key, Duration ttl) {
            return values.putIfAbsent(key, "1") == null;
        }

        @Override
        public void saveResult(String key, String json, Duration ttl) {
            values.put(key, json);
        }

        @Override
        public Optional<String> findResult(String key) {
            return Optional.ofNullable(values.get(key));
        }

        @Override
        public boolean writesEnabled() {
            return true;
        }
    }
}
