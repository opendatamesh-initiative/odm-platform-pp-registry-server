package org.opendatamesh.platform.pp.registry.old.v1.registryservice;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Variable in the Registry V1 contract: serialized as {@code {"id", "name", "value"}},
 * as expected by V1 clients (e.g. DevOps V1).
 * The previous {@code variableName}/{@code variableValue} names are still accepted on input.
 */
public class RegistryV1VariableResource {
    @JsonProperty("id")
    private Long id;
    @JsonProperty("name")
    @JsonAlias("variableName")
    private String variableName;
    @JsonProperty("value")
    @JsonAlias("variableValue")
    private String variableValue;

    public RegistryV1VariableResource() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getVariableName() {
        return variableName;
    }

    public void setVariableName(String variableName) {
        this.variableName = variableName;
    }

    public String getVariableValue() {
        return variableValue;
    }

    public void setVariableValue(String variableValue) {
        this.variableValue = variableValue;
    }
}
