package org.egov.infra.mdms.repository.rowmapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.egov.common.contract.models.AuditDetails;
import org.egov.infra.mdms.model.SchemaDefinition;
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
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class SchemaDefinitionRowMapper implements ResultSetExtractor<List<SchemaDefinition>> {

    private final ObjectMapper objectMapper;

    @Override
    @Nullable
    public List<SchemaDefinition> extractData(@NonNull ResultSet resultSet) throws SQLException, DataAccessException {
        List<SchemaDefinition> schemaDefinitions = new ArrayList<>();
        while(resultSet.next()){

            AuditDetails auditDetails = AuditDetails.builder().createdBy(resultSet.getString("createdby")).
                    createdTime(resultSet.getLong("createdtime")).
                    lastModifiedBy(resultSet.getString("lastmodifiedby")).
                    lastModifiedTime(resultSet.getLong("lastmodifiedtime")).build();

            SchemaDefinition schemaDefinition = SchemaDefinition.builder()
                    .id(resultSet.getString("id"))
                    .tenantId(resultSet.getString("tenantid"))
                    .code(resultSet.getString("code"))
                    .description(resultSet.getString("description"))
                    .isActive(resultSet.getBoolean("isactive"))
                    .auditDetails(auditDetails).build();

            if(!Objects.isNull(resultSet.getObject("definition"))){
                String definitionString = ((PGobject) resultSet.getObject("definition")).getValue();
                try {
                    JsonNode definition = objectMapper.readTree(definitionString);
                    schemaDefinition.setDefinition(definition);
                } catch (IOException e) {
                    throw new CustomException("INVALID_JSON", "Failed to deserialize json");
                }
            }
            schemaDefinitions.add(schemaDefinition);
        }
        return schemaDefinitions;
    }
}