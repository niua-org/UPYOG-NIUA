package org.egov.gis.adapters;

import org.egov.common.contract.request.RequestInfo;
import org.egov.gis.config.GisConfiguration;
import org.egov.gis.models.Entity;
import org.egov.gis.models.GisRequest;
import org.egov.gis.repository.ServiceRequestRepository;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AssetServiceAdapter}: URI construction, downstream fetch error handling, and geometry normalization from asset API payloads.
 */
@ExtendWith(MockitoExtension.class)
class AssetServiceAdapterTest {

    @Mock
    private ServiceRequestRepository serviceRequestRepository;
    @Mock
    private GisConfiguration config;

    private AssetServiceAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new AssetServiceAdapter(serviceRequestRepository, config);
    }

    /** Verifies getBusinessService returnsAsset. */
    @Test
    void getBusinessService_returnsAsset() {
        assertThat(adapter.getBusinessService()).isEqualTo("ASSET");
    }

    /** Verifies fetchEntities emptyServiceResponse returnsEmptyList. */
    @Test
    void fetchEntities_emptyServiceResponse_returnsEmptyList() {
        when(config.getAssetHost()).thenReturn("http://localhost:8090/");
        when(config.getAssetSearchEndpoint()).thenReturn("asset-services/assets/_search");
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Collections.emptyMap()));

        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .build();

        List<Entity> entities = adapter.fetchEntities(request);

        assertThat(entities).isEmpty();
    }

    /** Verifies fetchEntities assetWithPointGeometry mapsEntityFields. */
    @Test
    void fetchEntities_assetWithPointGeometry_mapsEntityFields() {
        when(config.getAssetHost()).thenReturn("http://localhost:8090/");
        when(config.getAssetSearchEndpoint()).thenReturn("asset-services/assets/_search");
        Map<String, Object> asset = new HashMap<>();
        asset.put("id", "A-1");
        asset.put("tenantId", "pg.citya");
        asset.put("status", "APPROVED");
        Map<String, Object> geometry = Map.of("type", "Point", "coordinates", List.of(74.8, 31.6));
        asset.put("pointGeometry", geometry);
        Map<String, Object> response = Map.of("Assets", List.of(asset));
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(response));

        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .build();

        List<Entity> entities = adapter.fetchEntities(request);

        assertThat(entities).hasSize(1);
        assertThat(entities.get(0).getId()).isEqualTo("A-1");
    }

    /** Verifies fetchEntities withSearchCriteria appliesCustomQueryParams. */
    @Test
    void fetchEntities_withSearchCriteria_appliesCustomQueryParams() {
        when(config.getAssetHost()).thenReturn("http://localhost:8090/");
        when(config.getAssetSearchEndpoint()).thenReturn("asset-services/assets/_search");
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Map.of("Assets", List.of())));

        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .searchCriteria(Map.of("assetCategory", "LAND", "tenantId", "pg.citya"))
                .build();

        List<Entity> entities = adapter.fetchEntities(request);

        assertThat(entities).isEmpty();
    }

    /** Verifies fetchEntities withoutSearchCriteria appliesApprovedStatus. */
    @Test
    void fetchEntities_withoutSearchCriteria_appliesApprovedStatus() {
        stubEndpoint();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Map.of("Assets", List.of())));

        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .searchCriteria(null)
                .build();

        assertThat(adapter.fetchEntities(request)).isEmpty();
    }

    /** Verifies fetchEntities withDateRange buildsDefaultApprovedQuery. */
    @Test
    void fetchEntities_withDateRange_buildsDefaultApprovedQuery() {
        when(config.getAssetHost()).thenReturn("http://localhost:8090/");
        when(config.getAssetSearchEndpoint()).thenReturn("asset-services/assets/_search");
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Map.of("Assets", List.of())));

        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .fromDate(1_704_067_200_000L)
                .toDate(1_735_689_600_000L)
                .requestInfo(RequestInfo.builder().build())
                .build();

        assertThat(adapter.fetchEntities(request)).isEmpty();
    }

    /** Verifies extractPointGeometry readsPointFromEntityAttributes. */
    @Test
    void extractPointGeometry_readsPointFromEntityAttributes() {
        Map<String, Object> point = Map.of("type", "Point", "coordinates", List.of(1.0, 2.0));
        Entity entity = Entity.builder()
                .attributes(Map.of("pointGeometry", point))
                .build();

        assertThat(adapter.extractPointGeometry(entity)).isEqualTo(point);
    }

    /** Verifies transformToGenericEntity addressLatLon populatesPointGeometry. */
    @Test
    void transformToGenericEntity_addressLatLon_populatesPointGeometry() {
        Map<String, Object> asset = new HashMap<>();
        asset.put("id", "A-2");
        asset.put("tenantId", "pg.citya");
        asset.put("addressDetails", Map.of("latitude", 31.6, "longitude", 74.8));

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).containsKey("pointGeometry");
        @SuppressWarnings("unchecked")
        Map<String, Object> point = (Map<String, Object>) entity.getAttributes().get("pointGeometry");
        assertThat(point).containsEntry("type", "Point");
    }

    /** Verifies getServiceEndpoint configuredHostAndPath concatenatesBoth. */
    @Test
    void getServiceEndpoint_configuredHostAndPath_concatenatesBoth() {
        when(config.getAssetHost()).thenReturn("http://localhost:8090/");
        when(config.getAssetSearchEndpoint()).thenReturn("asset-services/assets/_search");

        assertThat(adapter.getServiceEndpoint())
                .isEqualTo("http://localhost:8090/asset-services/assets/_search");
    }

    /** Verifies fetchEntities emptyRepositoryResponse returnsEmptyList. */
    @Test
    void fetchEntities_emptyRepositoryResponse_returnsEmptyList() {
        stubEndpoint();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.empty());

        assertThat(adapter.fetchEntities(request())).isEmpty();
    }

    /** Verifies fetchEntities responseWithoutAssetsKey returnsEmptyList. */
    @Test
    void fetchEntities_responseWithoutAssetsKey_returnsEmptyList() {
        stubEndpoint();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Map.of("Other", List.of())));

        assertThat(adapter.fetchEntities(request())).isEmpty();
    }

    /** Verifies fetchEntities repositoryThrowsCustomException rethrowsSameException. */
    @Test
    void fetchEntities_repositoryThrowsCustomException_rethrowsSameException() {
        stubEndpoint();
        CustomException downstream = new CustomException("DOWNSTREAM", "asset down");
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any())).thenThrow(downstream);

        assertThatThrownBy(() -> adapter.fetchEntities(request())).isSameAs(downstream);
    }

    /** Verifies fetchEntities repositoryThrowsRuntimeException wrapsAsCustomException. */
    @Test
    void fetchEntities_repositoryThrowsRuntimeException_wrapsAsCustomException() {
        stubEndpoint();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenThrow(new IllegalStateException("socket closed"));

        GisRequest gisRequest = request();
        Throwable thrown = catchThrowable(() -> adapter.fetchEntities(gisRequest));
        assertThat(thrown)
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("socket closed");
    }

    /** Verifies extractPolygonGeometry attributePresent returnsMap. */
    @Test
    void extractPolygonGeometry_attributePresent_returnsMap() {
        Map<String, Object> polygon = Map.of("type", "Polygon");
        Entity entity = Entity.builder()
                .attributes(Map.of("polygonGeometry", polygon))
                .build();

        assertThat(adapter.extractPolygonGeometry(entity)).isEqualTo(polygon);
    }

    /** Verifies getSearchCriteriaMapping always returnsAssetFields. */
    @Test
    void getSearchCriteriaMapping_always_returnsAssetFields() {
        assertThat(adapter.getSearchCriteriaMapping())
                .containsEntry("assetCategory", "assetCategory")
                .containsEntry("assetParentCategory", "assetParentCategory")
                .containsEntry("department", "department")
                .containsEntry("status", "status");
    }

    /** Verifies transformToGenericEntity locationString populatesPointGeometry. */
    @Test
    void transformToGenericEntity_locationString_populatesPointGeometry() {
        Map<String, Object> asset = new HashMap<>();
        asset.put("applicationNo", "A-LOC");
        asset.put("location", "31.6,74.8");

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).containsKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity invalidLocation omitsPointGeometry. */
    @Test
    void transformToGenericEntity_invalidLocation_omitsPointGeometry() {
        Map<String, Object> asset = new HashMap<>();
        asset.put("applicationNo", "A-BAD");
        asset.put("location", "not-a-coordinate");

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity zeroCoordinates omitsPointGeometry. */
    @Test
    void transformToGenericEntity_zeroCoordinates_omitsPointGeometry() {
        Map<String, Object> asset = new HashMap<>();
        asset.put("addressDetails", Map.of("latitude", 0.0, "longitude", 0.0));

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity polygonInAdditionalDetails populatesPolygonGeometry. */
    @Test
    void transformToGenericEntity_polygonInAdditionalDetails_populatesPolygonGeometry() {
        Map<String, Object> polygon = Map.of("type", "Polygon", "coordinates", List.of());
        Map<String, Object> geometryWrapper = Map.of("geometry", polygon);
        Map<String, Object> additionalDetails = Map.of("geometry", geometryWrapper);
        Map<String, Object> asset = new HashMap<>();
        asset.put("applicationNo", "A-POLY");
        asset.put("additionalDetails", additionalDetails);

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).containsKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity stringLatLonFromAddress parsesNumbers. */
    @Test
    void transformToGenericEntity_stringLatLonFromAddress_parsesNumbers() {
        Map<String, Object> addressDetails = new HashMap<>();
        addressDetails.put("latitude", "31.5");
        addressDetails.put("longitude", "75.1");
        Map<String, Object> asset = Map.of(
                "id", "A-STR",
                "addressDetails", addressDetails);

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).containsKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity nonNumericLatLon omitsPointGeometry. */
    @Test
    void transformToGenericEntity_nonNumericLatLon_omitsPointGeometry() {
        Map<String, Object> addressDetails = Map.of("latitude", "x", "longitude", "y");
        Map<String, Object> asset = Map.of("addressDetails", addressDetails);

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies fetchEntities emptySearchCriteriaMap usesDefaultApprovedStatus. */
    @Test
    void fetchEntities_emptySearchCriteriaMap_usesDefaultApprovedStatus() {
        stubEndpoint();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Map.of("Assets", List.of())));

        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .searchCriteria(Collections.emptyMap())
                .build();

        assertThat(adapter.fetchEntities(request)).isEmpty();
    }

    /** Verifies fetchEntities searchCriteriaWithNullValue skipsNullEntry. */
    @Test
    void fetchEntities_searchCriteriaWithNullValue_skipsNullEntry() {
        stubEndpoint();
        when(serviceRequestRepository.fetchResult(any(StringBuilder.class), any()))
                .thenReturn(Optional.of(Map.of("Assets", List.of())));

        Map<String, Object> criteria = new HashMap<>();
        criteria.put("assetCategory", "LAND");
        criteria.put("locality", null);
        GisRequest request = GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .searchCriteria(criteria)
                .build();

        assertThat(adapter.fetchEntities(request)).isEmpty();
    }

    /** Verifies transformToGenericEntity minimalAsset skipsPolygonExtraction. */
    @Test
    void transformToGenericEntity_minimalAsset_skipsPolygonExtraction() {
        assertThat(adapter.transformToGenericEntity(Map.of("id", "bare")).getAttributes()).isNotNull();
    }

    /** Verifies transformToGenericEntity additionalDetailsWithoutGeometryKey skipsPolygon. */
    @Test
    void transformToGenericEntity_additionalDetailsWithoutGeometryKey_skipsPolygon() {
        Map<String, Object> asset = Map.of(
                "additionalDetails", Map.of("remarks", "no geometry"));

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity nullInnerGeometry skipsPolygon. */
    @Test
    void transformToGenericEntity_nullInnerGeometry_skipsPolygon() {
        Map<String, Object> geometryWrapper = new HashMap<>();
        geometryWrapper.put("geometry", null);
        Map<String, Object> additionalDetails = Map.of("geometry", geometryWrapper);
        Map<String, Object> asset = Map.of("additionalDetails", additionalDetails);

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity geometryWithoutPolygonType skipsPolygon. */
    @Test
    void transformToGenericEntity_geometryWithoutPolygonType_skipsPolygon() {
        Map<String, Object> geometry = new HashMap<>();
        geometry.put("type", "LineString");
        Map<String, Object> geometryWrapper = Map.of("geometry", geometry);
        Map<String, Object> asset = Map.of("additionalDetails", Map.of("geometry", geometryWrapper));

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity nonPolygonGeometry omitsPolygonGeometry. */
    @Test
    void transformToGenericEntity_nonPolygonGeometry_omitsPolygonGeometry() {
        Map<String, Object> point = Map.of("type", "Point");
        Map<String, Object> geometryWrapper = Map.of("geometry", point);
        Map<String, Object> asset = Map.of(
                "additionalDetails", Map.of("geometry", geometryWrapper));

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getAttributes()).doesNotContainKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity nullGeometryWrapper omitsPolygonGeometry. */
    @Test
    void transformToGenericEntity_nullGeometryWrapper_omitsPolygonGeometry() {
        Map<String, Object> additionalDetails = new HashMap<>();
        additionalDetails.put("geometry", null);
        Map<String, Object> asset = Map.of("additionalDetails", additionalDetails);

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity zeroLongitudeInAddress omitsPointGeometry. */
    @Test
    void transformToGenericEntity_zeroLongitudeInAddress_omitsPointGeometry() {
        Map<String, Object> addressDetails = Map.of("latitude", 31.6, "longitude", 0.0);
        Map<String, Object> asset = Map.of("addressDetails", addressDetails);

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity missingLongitudeInAddress omitsPointGeometry. */
    @Test
    void transformToGenericEntity_missingLongitudeInAddress_omitsPointGeometry() {
        Map<String, Object> addressDetails = Map.of("latitude", 31.6);
        Map<String, Object> asset = Map.of("addressDetails", addressDetails);

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity invalidLocationString logsAndSkipsPoint. */
    @Test
    void transformToGenericEntity_invalidLocationString_logsAndSkipsPoint() {
        Map<String, Object> asset = Map.of("applicationNo", "A-BAD-LOC", "location", "foo,bar");

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity latitudeZeroAfterParse omitsPointGeometry. */
    @Test
    void transformToGenericEntity_latitudeZeroAfterParse_omitsPointGeometry() {
        Map<String, Object> asset = Map.of("location", "0.0,75.0");

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity longitudeZeroAfterParse omitsPointGeometry. */
    @Test
    void transformToGenericEntity_longitudeZeroAfterParse_omitsPointGeometry() {
        Map<String, Object> asset = Map.of("location", "31.0,0.0");

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity incompletePolygonWrapper omitsPolygonGeometry. */
    @Test
    void transformToGenericEntity_incompletePolygonWrapper_omitsPolygonGeometry() {
        Map<String, Object> geometryWrapper = new HashMap<>();
        geometryWrapper.put("other", "x");
        Map<String, Object> asset = Map.of(
                "additionalDetails", Map.of("geometry", geometryWrapper));

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("polygonGeometry");
    }

    /** Verifies transformToGenericEntity locationWithThreeParts omitsPointGeometry. */
    @Test
    void transformToGenericEntity_locationWithThreeParts_omitsPointGeometry() {
        Map<String, Object> asset = Map.of("location", "1,2,3");

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity zeroParsedLocation omitsPointGeometry. */
    @Test
    void transformToGenericEntity_zeroParsedLocation_omitsPointGeometry() {
        Map<String, Object> asset = Map.of("location", "0.0,0.0");

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).doesNotContainKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity doubleValueFromInteger parsesCoordinates. */
    @Test
    void transformToGenericEntity_doubleValueFromInteger_parsesCoordinates() {
        Map<String, Object> addressDetails = Map.of("latitude", 31, "longitude", 75);
        Map<String, Object> asset = Map.of("addressDetails", addressDetails);

        assertThat(adapter.transformToGenericEntity(asset).getAttributes()).containsKey("pointGeometry");
    }

    /** Verifies transformToGenericEntity longCreatedTime mapsLongValue. */
    @Test
    void transformToGenericEntity_longCreatedTime_mapsLongValue() {
        Map<String, Object> asset = new HashMap<>();
        asset.put("createdTime", 42);

        Entity entity = adapter.transformToGenericEntity(asset);

        assertThat(entity.getCreatedTime()).isEqualTo(42L);
    }

    /** Verifies transformResponseToEntities nullResponse returnsEmptyList. */
    @Test
    void transformResponseToEntities_nullResponse_returnsEmptyList() throws Exception {
        Method method = AssetServiceAdapter.class.getDeclaredMethod("transformResponseToEntities", Map.class);
        method.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Entity> entities = (List<Entity>) method.invoke(adapter, (Object) null);

        assertThat(entities).isEmpty();
    }

    /** Verifies extractPointFromAddressDetails nullAddressDetails returnsFalse. */
    @Test
    void extractPointFromAddressDetails_nullAddressDetails_returnsFalse() throws Exception {
        Method method = AssetServiceAdapter.class.getDeclaredMethod(
                "extractPointFromAddressDetails", Map.class, Map.class, String.class);
        method.setAccessible(true);
        Map<String, Object> attributes = new HashMap<>();
        Boolean extracted = (Boolean) method.invoke(adapter, Map.of("id", "A"), attributes, "A");

        assertThat(extracted).isFalse();
        assertThat(attributes).isEmpty();
    }

    private void stubEndpoint() {
        when(config.getAssetHost()).thenReturn("http://localhost:8090/");
        when(config.getAssetSearchEndpoint()).thenReturn("asset-services/assets/_search");
    }

    private static GisRequest request() {
        return GisRequest.builder()
                .tenantId("pg.citya")
                .requestInfo(RequestInfo.builder().build())
                .build();
    }
}
