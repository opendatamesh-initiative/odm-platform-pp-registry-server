package org.opendatamesh.platform.pp.registry.old.v1.registryservice;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.opendatamesh.dpds.exceptions.ParseException;
import org.opendatamesh.dpds.location.UriLocation;
import org.opendatamesh.dpds.model.DataProductVersionDPDS;
import org.opendatamesh.dpds.parser.DPDSParser;
import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.dpds.parser.ParseOptions;
import org.opendatamesh.dpds.parser.ParseResult;

import java.util.regex.Pattern;

/**
 * Shared access to the old DPDS 1.x parser used by the v1 backward-compatibility paths
 * (Registry V1 endpoints, Policy Service V1 validation and publication).
 * <p>
 * The old parser is used only to transform a stored descriptor into the shape produced by Registry V1,
 * never to validate it: schema validation is disabled, so parsing never fetches the JSON schema over the network.
 */
public final class RegistryV1OldDescriptorParser {

    /**
     * Parser versions that select the old 1.x parser: {@code 1}, {@code 1.0}, {@code 1.0.0}, {@code 1.x}, ...
     */
    private static final Pattern OLD_PARSER_VERSION_PATTERN = Pattern.compile("^1(\\..+){0,2}$");

    // Only used by the DPDS 1.x schema validator, which is disabled (see ParseOptions#setValidate)
    private static final String SCHEMAS_BASE_URL = "https://raw.githubusercontent.com/opendatamesh-initiative/odm-specification-dpdescriptor/main/schemas/";
    private static final String SUPPORTED_DPDS_VERSION = "1.0.0";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private RegistryV1OldDescriptorParser() {
    }

    /**
     * @return true when the configured descriptor parser version selects the old 1.x parser
     */
    public static boolean isOldParserVersion(String descriptorParserVersion) {
        return descriptorParserVersion != null && OLD_PARSER_VERSION_PATTERN.matcher(descriptorParserVersion.trim()).matches();
    }

    /**
     * Parses the descriptor with the old 1.x parser, without schema validation.
     *
     * @param descriptorJson     the stored descriptor
     * @param identifierStrategy the strategy used to rewrite ids (configured from {@code odm.organization.name})
     * @return the old parser output
     * @throws IllegalStateException when the descriptor cannot be parsed
     */
    public static DataProductVersionDPDS parse(JsonNode descriptorJson, IdentifierStrategy identifierStrategy) {
        try {
            String descriptorContent = MAPPER.writeValueAsString(descriptorJson);
            DPDSParser descriptorParser = new DPDSParser(SCHEMAS_BASE_URL, SUPPORTED_DPDS_VERSION, SUPPORTED_DPDS_VERSION);
            ParseOptions options = new ParseOptions();
            options.setValidate(false);
            options.setIdentifierStrategy(identifierStrategy);
            ParseResult result = descriptorParser.parse(new UriLocation(descriptorContent), options);
            return result.getDescriptorDocument();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to convert descriptor JSON to string", e);
        } catch (ParseException e) {
            throw new IllegalStateException("Failed to parse data product version descriptor", e);
        }
    }
}
