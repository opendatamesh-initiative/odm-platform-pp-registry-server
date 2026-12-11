package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;

import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class DpdsDescriptorValidatorTest {

    private static final String MINIMAL_DESCRIPTOR_RESOURCE = "dpds-minimal-v1.0.0.json";
    private static final String TEAM_DESCRIPTOR_RESOURCE = "dpds-minimal-v1.1.0-with-team.json";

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

    // ---------- info.team (DPDS 1.1.0) ----------

    @Test
    void whenDpds110DescriptorWithTeamThenNoException() throws IOException {
        // Given
        JsonNode descriptor = loadDescriptor(TEAM_DESCRIPTOR_RESOURCE);

        // When & Then
        assertThatCode(() -> validator.validateDescriptor(descriptor)).doesNotThrowAnyException();
    }

    @Test
    void whenDpds110DescriptorWithoutTeamThenNoException() throws IOException {
        // Given - team is optional in 1.1.0
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        ((ObjectNode) descriptor.get("info")).remove("team");

        // When & Then
        assertThatCode(() -> validator.validateDescriptor(descriptor)).doesNotThrowAnyException();
    }

    @Test
    void whenDpds100DescriptorWithoutTeamThenStillValid() throws IOException {
        // Given - a 1.0.0 descriptor is still valid
        JsonNode descriptor = loadDescriptor(MINIMAL_DESCRIPTOR_RESOURCE);

        // When & Then
        assertThat(descriptor.path("dataProductDescriptor").asText()).isEqualTo("1.0.0");
        assertThat(descriptor.path("info").has("team")).isFalse();
        assertThatCode(() -> validator.validateDescriptor(descriptor)).doesNotThrowAnyException();
    }

    @Test
    void whenDpds110DescriptorWithTeamOwnerStillRequired() throws IOException {
        // Given - info.owner stays required when a team is given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        ((ObjectNode) descriptor.get("info")).remove("owner");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.owner");
    }

    @Test
    void whenTeamMemberWithoutUsernameThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 1).remove("username");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.team.members[1].username: Required field is missing or empty");
    }

    @Test
    void whenTeamMemberWithBlankUsernameThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 0).put("username", "  ");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("info.team.members[0].username: Required field is missing or empty");
    }

    @Test
    void whenTeamMemberDateInNotIsoDateThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 1).put("dateIn", "10/01/2026");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.team.members[1].dateIn: Date '10/01/2026' is not a valid ISO-8601 date (YYYY-MM-DD)");
    }

    @Test
    void whenTeamMemberDateOutNotExistingDateThenThrowBadRequestException() throws IOException {
        // Given - right format, but February 30th does not exist
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 2).put("dateOut", "2026-02-30");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("info.team.members[2].dateOut: Date '2026-02-30' is not a valid ISO-8601 date (YYYY-MM-DD)");
    }

    @Test
    void whenTeamMemberDateWithTimeThenThrowBadRequestException() throws IOException {
        // Given - a date-time is not a date
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 3).put("dateIn", "2026-07-01T00:00:00Z");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("info.team.members[3].dateIn: Date '2026-07-01T00:00:00Z' is not a valid ISO-8601 date (YYYY-MM-DD)");
    }

    @Test
    void whenTeamMemberDateInAfterDateOutThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 2).put("dateIn", "2026-07-01").put("dateOut", "2026-06-30");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DPDS descriptor validation failed:")
                .hasMessageContaining("info.team.members[2].dateOut: dateOut '2026-06-30' must be after dateIn '2026-07-01'");
    }

    @Test
    void whenTeamMemberDateInEqualsDateOutThenThrowBadRequestException() throws IOException {
        // Given: dateOut is exclusive, so the member would never be part of the team
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 2).put("dateIn", "2026-06-30").put("dateOut", "2026-06-30");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("info.team.members[2].dateOut: dateOut '2026-06-30' must be after dateIn '2026-06-30'");
    }

    @Test
    void whenTeamMemberDateOutDayAfterDateInThenNoException() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 2).put("dateIn", "2026-06-30").put("dateOut", "2026-07-01");

        // When & Then
        assertThatCode(() -> validator.validateDescriptor(descriptor)).doesNotThrowAnyException();
    }

    @Test
    void whenSeveralTeamMembersInvalidThenAllErrorsReported() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        teamMember(descriptor, 0).remove("username");
        teamMember(descriptor, 3).put("dateIn", "not-a-date");

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("info.team.members[0].username")
                .hasMessageContaining("info.team.members[3].dateIn");
    }

    @Test
    void whenTeamIsArrayThenThrowBadRequestException() throws IOException {
        // Given - old ODCS form: team as a list of members instead of a single team object
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        ObjectNode info = (ObjectNode) descriptor.get("info");
        ArrayNode members = ((ObjectNode) info.get("team")).withArray("members").deepCopy();
        info.set("team", members);

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("DPDS descriptor validation failed:\n  info.team: Invalid type: expected a single object, found an array");
    }

    @Test
    void whenTeamMembersIsObjectThenThrowBadRequestException() throws IOException {
        // Given
        ObjectNode descriptor = loadMutable(TEAM_DESCRIPTOR_RESOURCE);
        ObjectNode team = (ObjectNode) ((ObjectNode) descriptor.get("info")).get("team");
        team.set("members", objectMapper.createObjectNode().put("username", "john.doe@company.com"));

        // When & Then
        assertThatThrownBy(() -> validator.validateDescriptor(descriptor))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("DPDS descriptor validation failed:\n  info.team.members: Invalid type: expected an array, found an object");
    }

    private JsonNode loadDescriptor(String resourcePath) throws IOException {
        InputStream inputStream = getClass().getClassLoader().getResourceAsStream("test-data/" + resourcePath);
        if (inputStream == null) {
            throw new IllegalArgumentException("Resource not found: test-data/" + resourcePath);
        }
        return objectMapper.readTree(inputStream);
    }

    private ObjectNode loadMinimalDescriptorMutable() throws IOException {
        return loadMutable(MINIMAL_DESCRIPTOR_RESOURCE);
    }

    private ObjectNode loadMutable(String resourcePath) throws IOException {
        JsonNode loaded = loadDescriptor(resourcePath);
        return (ObjectNode) objectMapper.readTree(objectMapper.writeValueAsString(loaded));
    }

    private static ObjectNode teamMember(ObjectNode descriptor, int index) {
        return (ObjectNode) descriptor.get("info").get("team").get("members").get(index);
    }
}
