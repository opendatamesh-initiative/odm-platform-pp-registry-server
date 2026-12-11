package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.publish;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import org.opendatamesh.dpds.model.DataProductVersion;
import org.opendatamesh.dpds.parser.Parser;
import org.opendatamesh.dpds.parser.ParserFactory;
import org.opendatamesh.platform.pp.registry.dataproductversion.entities.DescriptorSpec;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator.DescriptorValidator;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator.DescriptorValidatorFactory;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator.DpdsDescriptorParsingErrors;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.springframework.util.StringUtils;

import java.io.IOException;

class DataProductVersionPublisherDpdsDescriptorOutboundPort implements DataProductVersionPublisherDescriptorOutboundPort {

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

        DataProductVersion dataProductVersion = deserialize(descriptorContent);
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

        try {
            return parser.serialize(dataProductVersion);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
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

        DataProductVersion dataProductVersion = deserialize(descriptorContent);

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
        DataProductVersion dataProductVersion = deserialize(descriptorContent);

        if (dataProductVersion == null || dataProductVersion.getInfo() == null) {
            throw new BadRequestException("DPDS descriptor is missing the 'info' section");
        }

        String fullyQualifiedName = dataProductVersion.getInfo().getFullyQualifiedName();
        if (fullyQualifiedName == null || fullyQualifiedName.isEmpty()) {
            throw new BadRequestException("DPDS descriptor is missing the fullyQualifiedName in the 'info' section");
        }

        return fullyQualifiedName;
    }

    private DataProductVersion deserialize(JsonNode descriptorContent) {
        try {
            return parser.deserialize(descriptorContent);
        } catch (MismatchedInputException e) {
            // e.g. info.team given as an array (old ODCS form) instead of a single object
            throw new BadRequestException("Failed to parse DPDS descriptor: " + DpdsDescriptorParsingErrors.format(e), e);
        } catch (IOException e) {
            throw new BadRequestException("Failed to parse DPDS descriptor: " + e.getMessage(), e);
        }
    }
}
