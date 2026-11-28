package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class DpdsDescriptorValidatorTest {

    private static final String MINIMAL_DESCRIPTOR_RESOURCE = "dpds-minimal-v1.0.0.json";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DpdsDescriptorValidator validator = new DpdsDescriptorValidator();

    @Test
    void whenValidDescriptorThenNoException() throws IOException {
        // Given
        JsonNode descriptor = loadDescriptor(MINIMAL_DESCRIPTOR_RESOURCE);

        // When & Then
        validator.validateDescriptor(descriptor);
    }

    @Test
    void whenDescriptorIsNullJsonThenThrowBadRequestException() throws IOException {
        // Given
        JsonNode descriptor = objectMapper.readTree("null");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Descriptor root is null");
    }

    @Test
    void whenDataProductDescriptorMissingThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        descriptor.remove("dataProductDescriptor");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("dataProductDescriptor");
    }

    @Test
    void whenDataProductDescriptorEmptyThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        descriptor.put("dataProductDescriptor", "");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("dataProductDescriptor");
    }

    @Test
    void whenDataProductDescriptorInvalidSemverThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        descriptor.put("dataProductDescriptor", "not-a-version");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("dataProductDescriptor")
                .hasMessageContaining("semantic versioning");
    }

    @Test
    void whenInfoMissingThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        descriptor.remove("info");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info");
    }

    @Test
    void whenInterfaceComponentsMissingThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        descriptor.remove("interfaceComponents");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("interfaceComponents");
    }

    @Test
    void whenInfoFullyQualifiedNameMissingThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        ObjectNode info = (ObjectNode) descriptor.get("info");
        if (info != null) {
            info.remove("fullyQualifiedName");
        }

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.fullyQualifiedName");
    }

    @Test
    void whenInfoNameMissingThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        ObjectNode info = (ObjectNode) descriptor.get("info");
        if (info != null) {
            info.remove("name");
        }

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.name");
    }

    @Test
    void whenInfoOwnerMissingThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        ObjectNode info = (ObjectNode) descriptor.get("info");
        if (info != null) {
            info.remove("owner");
        }

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.owner");
    }

    @Test
    void whenDescriptorHasWrongTypeForDataProductDescriptorThenThrowBadRequestException() throws IOException {
        // Given - number instead of string can cause parse or validation issues
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        descriptor.put("dataProductDescriptor", 123);

        // When & Then - parser may throw or validation may fail
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void whenPortsAndComponentsAreReferenceObjectsThenNoException() throws IOException {
        // Given - DPDS Reference Objects carry only "$ref": name/version live in the referenced document
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        ObjectNode interfaceComponents = (ObjectNode) descriptor.get("interfaceComponents");
        interfaceComponents.putArray("outputPorts").addObject().put("$ref", "ports/output-port.json");
        interfaceComponents.putArray("inputPorts").addObject().put("$ref", "ports/input-port.json");
        ObjectNode internalComponents = descriptor.putObject("internalComponents");
        internalComponents.putArray("applicationComponents").addObject().put("$ref", "components/app.json");
        internalComponents.putArray("infrastructuralComponents").addObject().put("$ref", "components/infra.json");

        // When & Then
        validator.validateDescriptor(descriptor);
    }

    @Test
    void whenPromisesApiIsReferenceObjectThenNoException() throws IOException {
        // Given
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        ObjectNode port = ((ObjectNode) descriptor.get("interfaceComponents")).putArray("outputPorts").addObject();
        port.put("name", "orders");
        port.put("version", "1.0.0");
        port.putObject("promises").putObject("api").put("$ref", "apis/orders-api.json");

        // When & Then
        validator.validateDescriptor(descriptor);
    }

    @Test
    void whenInlinePortMissesNameAndVersionThenThrowBadRequestException() throws IOException {
        // Given - an inline port (no "$ref") is still validated
        ObjectNode descriptor = loadMinimalDescriptorMutable();
        ((ObjectNode) descriptor.get("interfaceComponents")).putArray("outputPorts").addObject().put("description", "no name");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("name")
                .hasMessageContaining("version");
    }

    private JsonNode loadDescriptor(String resourcePath) throws IOException {
        InputStream inputStream = getClass().getClassLoader().getResourceAsStream("test-data/" + resourcePath);
        if (inputStream == null) {
            throw new IllegalArgumentException("Resource not found: test-data/" + resourcePath);
        }
        return objectMapper.readTree(inputStream);
    }

    private ObjectNode loadMinimalDescriptorMutable() throws IOException {
        JsonNode loaded = loadDescriptor(MINIMAL_DESCRIPTOR_RESOURCE);
        return (ObjectNode) objectMapper.readTree(objectMapper.writeValueAsString(loaded));
    }
}
