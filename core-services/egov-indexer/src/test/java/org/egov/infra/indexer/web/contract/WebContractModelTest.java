package org.egov.infra.indexer.web.contract;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WebContractModelTest {

    @Test
    void mapping_configKeyEnum_roundTrips() {
        assertThat(Mapping.ConfigKeyEnum.fromValue("INDEX")).isEqualTo(Mapping.ConfigKeyEnum.INDEX);
        assertThat(Mapping.ConfigKeyEnum.fromValue("legacyindex")).isEqualTo(Mapping.ConfigKeyEnum.LEGACYINDEX);
        assertThat(Mapping.ConfigKeyEnum.fromValue("missing")).isNull();
        assertThat(Mapping.ConfigKeyEnum.INDEX.toString()).isEqualTo("INDEX");
    }

    @Test
    void typeEnum_roundTrips() {
        for (TypeEnum value : TypeEnum.values()) {
            assertThat(TypeEnum.fromValue(value.toString())).isEqualTo(value);
        }
    }

    @Test
    void index_mapAndCustomJsonMapping_acceptNestedConfig() {
        Index index = new Index();
        index.setName("test-index");
        index.setType("citizen");
        index.setIsBulk(Boolean.TRUE);
        index.setId("$.id");
        index.setJsonPath("$.data");
        index.setCustomJsonMapping(CustomJsonMapping.builder().indexMapping(Map.of("k", "v")).build());
        index.setFieldsToBeMasked(List.of("$.secret"));

        assertThat(index.getName()).isEqualTo("test-index");
        @SuppressWarnings("unchecked")
        Map<String, String> mapping = (Map<String, String>) index.getCustomJsonMapping().getIndexMapping();
        assertThat(mapping).containsEntry("k", "v");
    }

    @Test
    void reindexAndLegacy_requestsExposeFields() {
        ReindexRequest reindex = ReindexRequest.builder()
                .index("idx")
                .reindexTopic("topic")
                .batchSize(10)
                .requestInfo(new RequestInfo())
                .build();
        LegacyIndexRequest legacy = LegacyIndexRequest.builder()
                .legacyIndexTopic("legacy-topic")
                .requestInfo(new RequestInfo())
                .apiDetails(APIDetails.builder().uri("/search").build())
                .build();

        assertThat(reindex.getIndex()).isEqualTo("idx");
        assertThat(legacy.getLegacyIndexTopic()).isEqualTo("legacy-topic");
    }

    @Test
    void responses_carryResponseInfo() {
        ReindexResponse reindex = ReindexResponse.builder()
                .jobId("j1")
                .responseInfo(new ResponseInfo())
                .build();
        LegacyIndexResponse legacy = LegacyIndexResponse.builder()
                .jobId("j2")
                .responseInfo(new ResponseInfo())
                .build();

        assertThat(reindex.getJobId()).isEqualTo("j1");
        assertThat(legacy.getJobId()).isEqualTo("j2");
    }

    @Test
    void serviceMaps_andUriMapping_holdNestedLists() {
        ServiceMaps maps = new ServiceMaps();
        maps.setServiceName("pt");
        maps.setMappings(List.of(new Mapping()));
        Services services = new Services();
        services.setServiceMaps(maps);
        UriMapping uri = UriMapping.builder()
                .path("/mdms")
                .moduleName("module")
                .masterName("master")
                .filterMapping(List.of(FilterMapping.builder().variable("$x").valueJsonpath("$.x").build()))
                .uriResponseMapping(List.of(FieldMapping.builder().injsonpath("$.in").outJsonPath("$.out").build()))
                .build();
        assertThat(uri.getFilterMapping()).hasSize(1);
        assertThat(maps.getMappings()).hasSize(1);
        assertThat(services.getServiceMaps().getServiceName()).isEqualTo("pt");
    }

    @Test
    void pagination_esWrapper_andTypeConfig() {
        PaginationDetails pagination = PaginationDetails.builder().offsetKey("page").sizeKey("size").build();
        ESResponseWrapper wrapper = ESResponseWrapper.builder().esResponse(Map.of("total", 1)).build();
        ESSearchCriteria criteria = ESSearchCriteria.builder().index("idx").build();
        TypeConfig typeConfig = TypeConfig.builder().timeField("ts").dayWiseIndex(true).build();

        IndexMap indexMap = new IndexMap();
        indexMap.setInJsonPath("$.tenantId");
        indexMap.setOutJsonPath("tenantId");
        indexMap.setIndexDatatype(TypeEnum.STRING);

        assertThat(pagination.getOffsetKey()).isEqualTo("page");
        assertThat(wrapper.getEsResponse()).isInstanceOf(Map.class);
        assertThat(criteria.getIndex()).isEqualTo("idx");
        assertThat(indexMap.getIndexDatatype()).isEqualTo(TypeEnum.STRING);
        assertThat(typeConfig.getTimeField()).isEqualTo("ts");
    }
}