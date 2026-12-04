package org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.usecases.updatefields;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductAdditionalRepoRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductBlueprintRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoRes;

import java.util.List;

/**
 * Request body of {@code update-documentation-fields}.
 * <p>
 * {@code dataProductRepo} and {@code blueprint} follow merge-patch semantics: an omitted key keeps the stored value,
 * an explicit {@code null} clears it. Java clients serializing this class must therefore not send unset
 * {@code dataProductRepo} / {@code blueprint} as {@code null} (Jackson's default), or the stored values are removed:
 * send only the keys they mean to change (e.g. build the body as a map). {@code @JsonInclude(NON_NULL)} is deliberately
 * not used, because it would make an explicit {@code null} impossible to send.
 */
@Schema(name = "DataProductFieldsRes", description = "Data product documentation fields that can be updated")
public class DataProductDocumentationFieldsRes {

    @Schema(description = "The unique identifier of the data product", required = true)
    private String uuid;

    @Schema(description = "The display name of the data product")
    private String displayName;

    @Schema(description = "The description of the data product")
    private String description;

    @Schema(description = "The data product repository. Merge-patch semantics: when the key is omitted the current repository is kept; " +
            "when it is an object the whole repository is replaced; when it is explicitly `null` the repository is removed.", nullable = true)
    private DataProductRepoRes dataProductRepo;

    private boolean dataProductRepoPresent;

    @Schema(description = "Additional keyed Git remotes. When provided, replaces the whole list (empty list removes all extras). When omitted, existing extras are left unchanged.")
    private List<DataProductAdditionalRepoRes> additionalDataProductRepos;

    @Schema(description = "Link to a blueprint (same shape as the descriptor `blueprint` block; `blueprintUuid` and `blueprintName` are required, " +
            "`schemaVersion` defaults to \"1\"). Merge-patch semantics: when the key is omitted the current link is kept; " +
            "when it is an object the link is set or replaced; when it is explicitly `null` the link is removed.", nullable = true)
    private DataProductBlueprintRes blueprint;

    private boolean blueprintPresent;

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
        this.dataProductRepoPresent = true;
    }

    /**
     * True when the {@code dataProductRepo} key was sent (even as {@code null}); false when it was omitted.
     */
    @JsonIgnore
    public boolean isDataProductRepoPresent() {
        return dataProductRepoPresent;
    }

    public List<DataProductAdditionalRepoRes> getAdditionalDataProductRepos() {
        return additionalDataProductRepos;
    }

    public void setAdditionalDataProductRepos(List<DataProductAdditionalRepoRes> additionalDataProductRepos) {
        this.additionalDataProductRepos = additionalDataProductRepos;
    }

    public DataProductBlueprintRes getBlueprint() {
        return blueprint;
    }

    public void setBlueprint(DataProductBlueprintRes blueprint) {
        this.blueprint = blueprint;
        this.blueprintPresent = true;
    }

    /**
     * True when the {@code blueprint} key was sent (even as {@code null}); false when it was omitted.
     */
    @JsonIgnore
    public boolean isBlueprintPresent() {
        return blueprintPresent;
    }
}
