package org.opendatamesh.platform.pp.registry.old.v1.registryservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.opendatamesh.dpds.model.DataProductVersionDPDS;
import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.dpds.parser.IdentifierStrategyFactory;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

class RegistryV1OldDescriptorParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private JsonNode loadDescriptor(String resourcePath) throws IOException {
        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream("test-data/" + resourcePath)) {
            return objectMapper.readTree(inputStream);
        }
    }

    /*
    Scenario: every 1.x parser version selects the old parser
    */
    @ParameterizedTest
    @ValueSource(strings = {"1", "1.0", "1.0.0", "1.x", " 1 "})
    void whenParserVersionIsOneDotSomethingThenOldParserIsSelected(String version) {
        assertThat(RegistryV1OldDescriptorParser.isOldParserVersion(version)).isTrue();
    }

    /*
    Scenario: other parser versions do not select the old parser
    */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"2", "2.0.0", "10", "11", "1x", "v1"})
    void whenParserVersionIsNotOneDotSomethingThenOldParserIsNotSelected(String version) {
        assertThat(RegistryV1OldDescriptorParser.isOldParserVersion(version)).isFalse();
    }

    /*
    Scenario: the old parser generates missing fully qualified names with the configured identifier strategy (odm.organization.name)
      Given a descriptor without info.fullyQualifiedName
      When it is parsed with an identifier strategy for organization "org.example"
      Then the generated fully qualified name uses "org.example", not the hard-coded default organization
    */
    @Test
    void whenParsingThenMissingFqnIsGeneratedWithTheGivenIdentifierStrategy() throws IOException {
        ObjectNode descriptor = (ObjectNode) loadDescriptor("dpds-v1.0.0.json");
        ((ObjectNode) descriptor.get("info")).remove("fullyQualifiedName");
        IdentifierStrategy customStrategy = IdentifierStrategyFactory.getDefault("org.example");

        DataProductVersionDPDS parsed = RegistryV1OldDescriptorParser.parse(descriptor, customStrategy);

        assertThat(parsed.getInfo().getFullyQualifiedName()).startsWith("urn:org.example:").endsWith(":test1");
        assertThat(parsed.getInfo().getDataProductId()).isEqualTo(customStrategy.getId(parsed.getInfo().getFullyQualifiedName()));
    }

    /*
    Scenario: the old parser is used for transformation only, so schema validation is disabled
      Given a descriptor that does not satisfy the DPDS 1.0.0 schema (info.owner and info.domain are missing)
      When it is parsed with the old parser
      Then it is transformed anyway (no schema download, no validation error)
    */
    @Test
    void whenDescriptorDoesNotMatchTheSchemaThenItIsParsedWithoutValidation() throws IOException {
        ObjectNode descriptor = (ObjectNode) loadDescriptor("dpds-v1.0.0.json");
        ((ObjectNode) descriptor.get("info")).remove("owner");
        ((ObjectNode) descriptor.get("info")).remove("domain");

        DataProductVersionDPDS parsed = RegistryV1OldDescriptorParser.parse(descriptor, IdentifierStrategyFactory.getDefault());

        assertThat(parsed).isNotNull();
        assertThat(parsed.getInfo().getFullyQualifiedName()).isEqualTo("urn:dpds:qualityDemo:dataproducts:test1:1");
    }
}
