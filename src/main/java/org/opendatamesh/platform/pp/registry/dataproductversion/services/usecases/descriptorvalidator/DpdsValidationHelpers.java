package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator;

import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.regex.Pattern;

final class DpdsValidationHelpers {

    private static final SemanticVersionValidator SEMVER = new SemanticVersionValidator();

    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final DateTimeFormatter ISO_DATE_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd")
            .withResolverStyle(ResolverStyle.STRICT);

    private DpdsValidationHelpers() {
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

    /**
     * Validates an optional ISO-8601 calendar date ({@code YYYY-MM-DD}).
     *
     * @return the parsed date, or {@code null} when the value is absent or invalid
     */
    static LocalDate validateIsoDateIfPresent(String value, String fieldPath, DpdsDescriptorValidationContext context) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        if (ISO_DATE_PATTERN.matcher(value).matches()) {
            try {
                return LocalDate.parse(value, ISO_DATE_FORMATTER);
            } catch (DateTimeParseException e) {
                // falls through to the error below
            }
        }
        context.addError(fieldPath, String.format("Date '%s' is not a valid ISO-8601 date (YYYY-MM-DD)", value));
        return null;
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
