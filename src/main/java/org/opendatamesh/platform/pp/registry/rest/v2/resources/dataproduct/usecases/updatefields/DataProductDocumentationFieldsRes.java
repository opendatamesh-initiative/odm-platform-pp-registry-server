package org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.usecases.updatefields;

import io.swagger.v3.oas.annotations.media.Schema;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductAdditionalRepoRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoRes;

import java.util.List;

@Schema(name = "DataProductFieldsRes", description = "Data product documentation fields that can be updated")
public class DataProductDocumentationFieldsRes {

    @Schema(description = "The unique identifier of the data product", required = true)
    private String uuid;

    @Schema(description = "The display name of the data product")
    private String displayName;

    @Schema(description = "The description of the data product")
    private String description;

    @Schema(description = "The data product repository. When provided, its fields replace the ones of the existing repository (the repository is created if the data product has none). When omitted, the existing repository is left unchanged.")
    private DataProductRepoRes dataProductRepo;

    @Schema(description = "Additional keyed Git remotes. When provided, replaces the whole list (empty list removes all extras). When omitted, existing extras are left unchanged.")
    private List<DataProductAdditionalRepoRes> additionalDataProductRepos;

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public DataProductRepoRes getDataProductRepo() {
        return dataProductRepo;
    }

    public void setDataProductRepo(DataProductRepoRes dataProductRepo) {
        this.dataProductRepo = dataProductRepo;
    }

    public List<DataProductAdditionalRepoRes> getAdditionalDataProductRepos() {
        return additionalDataProductRepos;
    }

    public void setAdditionalDataProductRepos(List<DataProductAdditionalRepoRes> additionalDataProductRepos) {
        this.additionalDataProductRepos = additionalDataProductRepos;
    }
}
