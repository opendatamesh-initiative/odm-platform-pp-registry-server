package org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/**
 * Converts the data product blueprint link between its stored form (jsonb, {@link JsonNode})
 * and its API form ({@link DataProductBlueprintRes}).
 */
@Component
public class DataProductBlueprintMapper {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .setSerializationInclusion(JsonInclude.Include.NON_NULL)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public JsonNode toEntity(DataProductBlueprintRes res) {
        if (res == null) {
            return null;
        }
        return objectMapper.convertValue(res, JsonNode.class);
    }

    public DataProductBlueprintRes toRes(JsonNode entity) {
        if (entity == null || entity.isNull()) {
            return null;
        }
        return objectMapper.convertValue(entity, DataProductBlueprintRes.class);
    }
}
