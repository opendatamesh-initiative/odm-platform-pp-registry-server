package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

import java.util.Collection;

/**
 * Turns the Jackson type mismatches raised while parsing a DPDS descriptor
 * (for example {@code info.team} given as an array, the old ODCS form, instead of an object)
 * into a descriptor field path and a readable message.
 */
public final class DpdsDescriptorParsingErrors {

    private DpdsDescriptorParsingErrors() {
    }

    /**
     * @return the descriptor field path of the mismatch, e.g. {@code info.team} or {@code interfaceComponents.outputPorts[0]}
     */
    public static String fieldPath(JsonMappingException e) {
        StringBuilder path = new StringBuilder();
        for (JsonMappingException.Reference reference : e.getPath()) {
            if (reference.getFieldName() != null) {
                if (!path.isEmpty()) path.append('.');
                path.append(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    /**
     * @return a readable description of the mismatch, without the field path
     */
    public static String describe(MismatchedInputException e) {
        Class<?> targetType = e.getTargetType();
        boolean expectsMultipleValues = targetType != null
                && (Collection.class.isAssignableFrom(targetType) || targetType.isArray());
        JsonToken token = e.getProcessor() instanceof JsonParser parser ? parser.currentToken() : null;

        if (token == JsonToken.START_ARRAY && !expectsMultipleValues) {
            return "Invalid type: expected a single object, found an array";
        }
        if (token == JsonToken.START_OBJECT && expectsMultipleValues) {
            return "Invalid type: expected an array, found an object";
        }
        String expected = targetType != null ? targetType.getSimpleName() : "a different type";
        return String.format("Invalid type: expected %s, found %s", expected, describeToken(token));
    }

    /**
     * @return {@code <fieldPath>: <description>}, in the same format as the descriptor validation errors
     */
    public static String format(MismatchedInputException e) {
        String fieldPath = fieldPath(e);
        String description = describe(e);
        return fieldPath.isEmpty() ? description : fieldPath + ": " + description;
    }

    private static String describeToken(JsonToken token) {
        if (token == null) return "an incompatible value";
        return switch (token) {
            case START_ARRAY -> "an array";
            case START_OBJECT -> "an object";
            case VALUE_STRING -> "a string";
            case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT -> "a number";
            case VALUE_TRUE, VALUE_FALSE -> "a boolean";
            case VALUE_NULL -> "null";
            default -> "an incompatible value";
        };
    }
}
