package org.egov.nationaldashboardingest.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.producer.Producer;
import org.egov.nationaldashboardingest.repository.ElasticSearchRepository;
import org.egov.nationaldashboardingest.validators.IngestValidator;
import org.egov.nationaldashboardingest.web.models.AuditDetails;
import org.egov.nationaldashboardingest.web.models.IngestAckData;
import org.egov.nationaldashboardingest.web.models.IngestRequest;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngestService {

    private static final String MODULE_COMMON = "COMMON";

    private final CustomIndexRequestDecorator customIndexRequestDecorator;
    private final ElasticSearchRepository repository;
    private final ApplicationProperties applicationProperties;
    private final IngestValidator ingestValidator;
    private final Producer producer;

    public List<Integer> ingestData(IngestRequest ingestRequest) {

        ingestValidator.validateMaxDataListSize(ingestRequest);

        List<Integer> responseHash = new ArrayList<>();

        Map<String, List<JsonNode>> indexNameVsDocumentsToBeIndexed = new HashMap<>();

        String uuid = ingestRequest.getRequestInfo().getUserInfo().getUuid();

        Map<String, String> userUUID = applicationProperties.getNationalDashboardUser();
        log.info("Configured SUPERUUID: {}", userUUID.get("SUPERUUID"));
        log.info("Incoming UUID: {}", uuid);
        if (!userUUID.get("SUPERUUID").equalsIgnoreCase(uuid)) {
            boolean isUlbValid = ingestValidator.verifyTenant(ingestRequest.getRequestInfo(),
                    ingestRequest.getIngestData());
            if (!isUlbValid) {
                throw new CustomException("EG_DS_SAME_RECORD_ERR",
                        "State/ ULB name in request is not in sync with migrated tenant!!");
            }
        }

        Set<String> usageList = ingestValidator.verifyPropertyType(ingestRequest.getRequestInfo());
        Set<String> paymentChannelList = ingestValidator.verifyPaymentChannel(ingestRequest.getRequestInfo());

        IngestAckData dataToDb = ingestValidator.verifyIfDataAlreadyIngested(ingestRequest.getIngestData());

        ingestRequest.getIngestData().forEach(data -> {
            ingestValidator.verifyCrossStateRequest(data, ingestRequest.getRequestInfo());
            boolean isUsageCategoryInvalid = ingestValidator.verifyUsage(data, usageList);
            boolean isPaymentChannelInvalid = ingestValidator.verifyPayment(data, paymentChannelList);
            if (!isUsageCategoryInvalid) {
                throw new CustomException("EG_DS_INVALID_USAGE_ERR", "Invalid Usage Category!!");
            }
            if (!isPaymentChannelInvalid) {
                throw new CustomException("EG_DS_INVALID_PAYMENT_ERR", "Invalid Payment Channel!!");
            }

            ingestValidator.verifyDataStructure(data);

            String moduleCode = data.getModule();

            enrichAuditDetails(ingestRequest);

            List<JsonNode> flattenedIndexPayload;
            if (MODULE_COMMON.equalsIgnoreCase(data.getModule())) {
                flattenedIndexPayload = customIndexRequestDecorator.createFlattenedIndexRequestForCommon(data);
            } else {
                flattenedIndexPayload = customIndexRequestDecorator.createFlattenedIndexRequest(data);
            }
            String indexName = applicationProperties.getModuleIndexMapping().get(moduleCode);
            indexNameVsDocumentsToBeIndexed
                    .computeIfAbsent(indexName, key -> new ArrayList<>())
                    .addAll(flattenedIndexPayload);

            responseHash.add(data.hashCode());
        });

        repository.pushDataToKafkaConnector(indexNameVsDocumentsToBeIndexed);

        producer.push(applicationProperties.getKeyDataTopic(), dataToDb);

        return responseHash;
    }

    private void enrichAuditDetails(IngestRequest ingestRequest) {
        AuditDetails auditDetails = AuditDetails.builder()
                .createdBy(ingestRequest.getRequestInfo().getUserInfo().getUuid())
                .lastModifiedBy(ingestRequest.getRequestInfo().getUserInfo().getUuid())
                .lastModifiedTime(System.currentTimeMillis())
                .createdTime(System.currentTimeMillis())
                .build();
        ingestRequest.getIngestData().forEach(data -> data.setAuditDetails(auditDetails));
    }

    public void ingestMasterData(MasterDataRequest masterDataRequest) {

        ingestValidator.verifyCrossStateMasterDataRequest(masterDataRequest);

        ingestValidator.verifyMasterDataStructure(masterDataRequest.getMasterData());

        ingestValidator.verifyIfMasterDataAlreadyIngested(masterDataRequest.getMasterData());

        Map<String, List<String>> indexNameVsDocumentsToBeIndexed = new HashMap<>();

        List<String> flattenedIndexPayload = customIndexRequestDecorator
                .createFlattenedMasterDataRequest(masterDataRequest.getMasterData());

        indexNameVsDocumentsToBeIndexed.put(applicationProperties.getMasterDataIndex(), flattenedIndexPayload);
        repository.indexFlattenedDataToES(indexNameVsDocumentsToBeIndexed);
    }
}