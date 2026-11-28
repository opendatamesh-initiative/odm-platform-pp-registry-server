package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator;

import org.opendatamesh.dpds.model.core.ComponentBase;
import org.springframework.util.StringUtils;

final class DpdsValidationHelpers {

    private static final SemanticVersionValidator SEMVER = new SemanticVersionValidator();

    private DpdsValidationHelpers() {
    }

    /**
     * Whether the entry is a DPDS Reference Object ({"$ref": ...}): its content lives in the referenced
     * document, so the required-field checks of the inline object do not apply to it.
     */
    static boolean isReferenceObject(ComponentBase component) {
        return component != null && StringUtils.hasText(component.getRef());
    }

    static void validateRequiredStringField(String value, String fieldPath, DpdsDescriptorValidationContext context) {
        if (!StringUtils.hasText(value)) {
            context.addError(fieldPath, "Required field is missing or empty");
        }
    }

    static void validateSemanticVersionIfPresent(String version, String fieldPath, DpdsDescriptorValidationContext context) {
        if (StringUtils.hasText(version) && !SEMVER.isValid(version)) {
            context.addError(fieldPath, String.format("Version '%s' does not follow semantic versioning specification (MAJOR.MINOR.PATCH[-PRERELEASE][+BUILD])", version));
        }
    }

    static String getPortEntityType(String portType) {
        if (portType == null) return null;
        return switch (portType) {
            case "inputPort" -> "inputport";
            case "outputPort" -> "outputport";
            case "discoveryPort" -> "discoveryport";
            case "observabilityPort" -> "observabilityport";
            case "controlPort" -> "controlport";
            default -> null;
        };
    }
}
