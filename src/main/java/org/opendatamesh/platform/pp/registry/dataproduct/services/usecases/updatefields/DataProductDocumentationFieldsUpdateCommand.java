package org.opendatamesh.platform.pp.registry.dataproduct.services.usecases.updatefields;

import com.fasterxml.jackson.databind.JsonNode;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductAdditionalRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;

import java.util.List;

/**
 * @param dataProductRepoPresent whether {@code dataProductRepo} was sent: when false the current repository is kept,
 *                               when true it is replaced ({@code null} removes it)
 * @param blueprintPresent       whether {@code blueprint} was sent: when false the current link is kept,
 *                               when true it is replaced ({@code null} removes it)
 */
public record DataProductDocumentationFieldsUpdateCommand(
        String uuid,
        String displayName,
        String description,
        DataProductRepo dataProductRepo,
        boolean dataProductRepoPresent,
        List<DataProductAdditionalRepo> additionalDataProductRepos,
        JsonNode blueprint,
        boolean blueprintPresent
) {
    public String getUuid() {
        return uuid;
    }
}
