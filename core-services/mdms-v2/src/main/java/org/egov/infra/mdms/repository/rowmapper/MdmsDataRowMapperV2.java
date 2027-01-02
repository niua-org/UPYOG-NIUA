package org.egov.infra.mdms.repository.rowmapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.models.AuditDetails;
import org.egov.infra.mdms.model.Mdms;
import org.egov.tracer.model.CustomException;
import org.postgresql.util.PGobject;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static java.util.Objects.isNull;
import static org.egov.infra.mdms.errors.ErrorCodes.INVALID_JSON;
import static org.egov.infra.mdms.errors.ErrorCodes.INVALID_JSON_MSG;

@Component
@Slf4j
@RequiredArgsConstructor
public class MdmsDataRowMapperV2 implements ResultSetExtractor<List<Mdms>> {

    private final ObjectMapper objectMapper;

    @Override
    @Nullable
    public List<Mdms> extractData(@NonNull ResultSet resultSet) throws SQLException, DataAccessException {

        List<Mdms> mdmsList = new ArrayList<>();

        while (resultSet.next()) {
            Mdms mdms = new Mdms();
            mdms.setId(resultSet.getString("id"));
            mdms.setTenantId(resultSet.getString("tenantid"));
            mdms.setUniqueIdentifier(resultSet.getString("uniqueidentifier"));
            mdms.setSchemaCode(resultSet.getString("schemacode"));
            mdms.setIsActive(resultSet.getBoolean("isactive"));
            if (!isNull(resultSet.getObject("data"))) {
                String dataStr = ((PGobject) resultSet.getObject("data")).getValue();
                try {
                    JsonNode data = objectMapper.readTree(dataStr);
                    mdms.setData(data);
                } catch (IOException e) {
                    throw new CustomException(INVALID_JSON, INVALID_JSON_MSG);
                }
            }
            AuditDetails auditDetails = AuditDetails.builder()
                    .createdBy(resultSet.getString("createdby"))
                    .createdTime(resultSet.getLong("createdtime"))
                    .lastModifiedBy(resultSet.getString("lastmodifiedby"))
                    .lastModifiedTime(resultSet.getLong("lastmodifiedtime"))
                    .build();
            mdms.setAuditDetails(auditDetails);
            mdmsList.add(mdms);
        }
        return mdmsList;
    }
}