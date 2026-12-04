package org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "DataProductBlueprintRes", description = "Link between a data product and the blueprint it comes from or is associated with. " +
        "Same shape as the `blueprint` block of the data product descriptor.")
public class DataProductBlueprintRes {

    @Schema(description = "Version of the block schema. Defaults to \"1\" when omitted", example = "1")
    private String schemaVersion;

    @Schema(description = "The unique identifier of the blueprint", requiredMode = Schema.RequiredMode.REQUIRED)
    private String blueprintUuid;

    @Schema(description = "The name (immutable identifier) of the blueprint", requiredMode = Schema.RequiredMode.REQUIRED)
    private String blueprintName;

    @Schema(description = "The display name of the blueprint when the link was written")
    private String blueprintDisplayName;

    @Schema(description = "The unique identifier of the blueprint version, if any")
    private String blueprintVersionUuid;

    @Schema(description = "The version number of the blueprint version, if any")
    private String blueprintVersionNumber;

    @Schema(description = "The Git tag of the blueprint version, if any")
    private String blueprintVersionTag;

    @Schema(description = "The resolved instantiation parameters, if the data product was instantiated from the blueprint")
    private JsonNode parameters;

    public String getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(String schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public String getBlueprintUuid() {
        return blueprintUuid;
    }

    public void setBlueprintUuid(String blueprintUuid) {
        this.blueprintUuid = blueprintUuid;
    }

    public String getBlueprintName() {
        return blueprintName;
    }

    public void setBlueprintName(String blueprintName) {
        this.blueprintName = blueprintName;
    }

    public String getBlueprintDisplayName() {
        return blueprintDisplayName;
    }

    public void setBlueprintDisplayName(String blueprintDisplayName) {
        this.blueprintDisplayName = blueprintDisplayName;
    }

    public String getBlueprintVersionUuid() {
        return blueprintVersionUuid;
    }

    public void setBlueprintVersionUuid(String blueprintVersionUuid) {
        this.blueprintVersionUuid = blueprintVersionUuid;
    }

    public String getBlueprintVersionNumber() {
        return blueprintVersionNumber;
    }

    public void setBlueprintVersionNumber(String blueprintVersionNumber) {
        this.blueprintVersionNumber = blueprintVersionNumber;
    }

    public String getBlueprintVersionTag() {
        return blueprintVersionTag;
    }

    public void setBlueprintVersionTag(String blueprintVersionTag) {
        this.blueprintVersionTag = blueprintVersionTag;
    }

    public JsonNode getParameters() {
        return parameters;
    }

    public void setParameters(JsonNode parameters) {
        this.parameters = parameters;
    }
}
