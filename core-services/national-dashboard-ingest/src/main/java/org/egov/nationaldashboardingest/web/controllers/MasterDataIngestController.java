package org.egov.nationaldashboardingest.web.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.nationaldashboardingest.service.IngestService;
import org.egov.nationaldashboardingest.utils.ResponseInfoFactory;
import org.egov.nationaldashboardingest.web.models.MasterDataRequest;
import org.egov.nationaldashboardingest.web.models.MasterDataResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/masterdata")
@RequiredArgsConstructor
public class MasterDataIngestController {

    private final IngestService ingestService;

    @PostMapping("/_ingest")
    public ResponseEntity<MasterDataResponse> create(@RequestBody @Valid MasterDataRequest masterDataRequest) {
        log.info(masterDataRequest.getMasterData().toString());
        ingestService.ingestMasterData(masterDataRequest);
        ResponseInfo responseInfo = ResponseInfoFactory.createResponseInfoFromRequestInfo(
                masterDataRequest.getRequestInfo(), true);
        MasterDataResponse response = MasterDataResponse.builder().responseInfo(responseInfo).build();
        return new ResponseEntity<>(response, HttpStatus.OK);
    }
}