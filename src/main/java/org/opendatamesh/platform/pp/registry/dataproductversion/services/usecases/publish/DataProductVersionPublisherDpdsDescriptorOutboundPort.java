package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.publish;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.opendatamesh.dpds.model.DataProductVersion;
import org.opendatamesh.dpds.parser.Parser;
import org.opendatamesh.dpds.parser.ParserFactory;
import org.opendatamesh.platform.pp.registry.dataproductversion.entities.DescriptorSpec;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator.DescriptorValidator;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator.DescriptorValidatorFactory;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.List;

class DataProductVersionPublisherDpdsDescriptorOutboundPort implements DataProductVersionPublisherDescriptorOutboundPort {

    /**
     * Fields that {@link DpdsFieldGenerationVisitor} may generate when missing.
     */
    private static final List<String> GENERATED_FIELDS = List.of("entityType", "id", "fullyQualifiedName");

    private final DescriptorValidatorFactory descriptorValidatorFactory;
    private final Parser parser = ParserFactory.getParser();

    DataProductVersionPublisherDpdsDescriptorOutboundPort(DescriptorValidatorFactory descriptorValidatorFactory) {
        this.descriptorValidatorFactory = descriptorValidatorFactory;
    }

    @Override
    public void validateDescriptor(String descriptorSpec, String descriptorSpecVersion, JsonNode descriptorContent) {
        DescriptorValidator validator = descriptorValidatorFactory.getDescriptorValidator(descriptorSpec, descriptorSpecVersion);
        validator.validateDescriptor(descriptorContent);
    }

    @Override
    public JsonNode enrichDescriptorContentIfNeeded(String descriptorSpec, String descriptorSpecVersion, JsonNode descriptorContent) {
        if (!StringUtils.hasText(descriptorSpec) || !StringUtils.hasText(descriptorSpecVersion)) {
            return descriptorContent;
        }
        if (!descriptorSpec.equalsIgnoreCase(DescriptorSpec.DPDS.name()) || !descriptorSpecVersion.matches("1\\..*")) {
            return descriptorContent;
        }

        DataProductVersion dataProductVersion;
        try {
            dataProductVersion = parser.deserialize(descriptorContent);
        } catch (IOException e) {
            throw new BadRequestException("Failed to parse DPDS descriptor: " + e.getMessage(), e);
        }
        if (dataProductVersion == null) {
            return descriptorContent;
        }

        DpdsFieldGenerationVisitor visitor = new DpdsFieldGenerationVisitor();
        if (dataProductVersion.getInfo() != null) {
            dataProductVersion.getInfo().accept(visitor);
        }
        if (dataProductVersion.getInterfaceComponents() != null) {
            dataProductVersion.getInterfaceComponents().accept(visitor);
        }
        if (dataProductVersion.getInternalComponents() != null) {
            dataProductVersion.getInternalComponents().accept(visitor);
        }
        if (dataProductVersion.getComponents() != null) {
            dataProductVersion.getComponents().accept(visitor);
        }

        JsonNode enrichedContent;
        try {
            enrichedContent = parser.serialize(dataProductVersion);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        // The parser serializes with NON_EMPTY inclusion, which would drop empty objects, arrays and strings
        // (e.g. an OpenAPI "paths": {}) from the stored descriptor: keep the original content and only add
        // the generated fields to it.
        JsonNode result = descriptorContent.deepCopy();
        mergeGeneratedFields(result, enrichedContent);
        return result;
    }

    private static void mergeGeneratedFields(JsonNode original, JsonNode enriched) {
        if (original == null || enriched == null) {
            return;
        }
        if (original.isObject() && enriched.isObject()) {
            ObjectNode originalObject = (ObjectNode) original;
            for (String generatedField : GENERATED_FIELDS) {
                JsonNode generatedValue = enriched.get(generatedField);
                if (generatedValue != null && generatedValue.isTextual() && isMissingOrBlank(originalObject.get(generatedField))) {
                    originalObject.set(generatedField, generatedValue);
                }
            }
            originalObject.fieldNames().forEachRemaining(fieldName ->
                    mergeGeneratedFields(originalObject.get(fieldName), enriched.get(fieldName)));
        } else if (original.isArray() && enriched.isArray()) {
            int size = Math.min(original.size(), enriched.size());
            for (int i = 0; i < size; i++) {
                mergeGeneratedFields(original.get(i), enriched.get(i));
            }
        }
    }

    private static boolean isMissingOrBlank(JsonNode node) {
        return node == null || node.isNull() || (node.isTextual() && !StringUtils.hasText(node.asText()));
    }

    @Override
    public String extractVersionNumber(String descriptorSpec, String descriptorSpecVersion, JsonNode descriptorContent) {
        if (!StringUtils.hasText(descriptorSpec) || !StringUtils.hasText(descriptorSpecVersion)) {
            throw new BadRequestException("Descriptor specification and version are required to extract the version number");
        }
        if (!descriptorSpec.equalsIgnoreCase(DescriptorSpec.DPDS.name()) || !descriptorSpecVersion.matches("1\\..*")) {
            throw new BadRequestException(String.format(
                    "Version extraction is not supported for descriptor specification %s version %s. Currently only DPDS 1.x is supported.",
                    descriptorSpec, descriptorSpecVersion));
        }

        DataProductVersion dataProductVersion;
        try {
            dataProductVersion = parser.deserialize(descriptorContent);
        } catch (IOException e) {
            throw new BadRequestException("Failed to parse DPDS descriptor: " + e.getMessage(), e);
        }

        if (dataProductVersion == null || dataProductVersion.getInfo() == null) {
            throw new BadRequestException("DPDS descriptor is missing the 'info' section");
        }

        String version = dataProductVersion.getInfo().getVersion();
        if (version == null || version.isEmpty()) {
            throw new BadRequestException("DPDS descriptor is missing the version number in the 'info' section");
        }

        return version;
    }

    @Override
    public String extractFullyQualifiedName(JsonNode descriptorContent) {
        DataProductVersion dataProductVersion;
        try {
            dataProductVersion = parser.deserialize(descriptorContent);
        } catch (IOException e) {
            throw new BadRequestException("Failed to parse DPDS descriptor: " + e.getMessage(), e);
        }

        if (dataProductVersion == null || dataProductVersion.getInfo() == null) {
            throw new BadRequestException("DPDS descriptor is missing the 'info' section");
        }

        String fullyQualifiedName = dataProductVersion.getInfo().getFullyQualifiedName();
        if (fullyQualifiedName == null || fullyQualifiedName.isEmpty()) {
            throw new BadRequestException("DPDS descriptor is missing the fullyQualifiedName in the 'info' section");
        }

        return fullyQualifiedName;
    }
}
