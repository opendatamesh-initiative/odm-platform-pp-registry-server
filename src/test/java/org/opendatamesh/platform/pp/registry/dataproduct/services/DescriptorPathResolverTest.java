package org.opendatamesh.platform.pp.registry.dataproduct.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DescriptorPathResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void whenPathIsRelativeThenResolveInsideRepository() throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));

        Path resolved = DescriptorPathResolver.resolve(repo.toFile(), "descriptors/dp.json");

        assertThat(resolved).isEqualTo(repo.toAbsolutePath().resolve("descriptors/dp.json"));
    }

    @Test
    void whenPathHasLeadingSlashThenResolveFromRepositoryRoot() throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));

        Path resolved = DescriptorPathResolver.resolve(repo.toFile(), "/data-product-descriptor.json");

        assertThat(resolved).isEqualTo(repo.toAbsolutePath().resolve("data-product-descriptor.json"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"../outside.json", "a/../../outside.json", "/../outside.json", "/", ".", ""})
    void whenPathEscapesRepositoryOrIsTheRootThenThrowBadRequest(String descriptorRootPath) throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));

        assertThatThrownBy(() -> DescriptorPathResolver.resolve(repo.toFile(), descriptorRootPath))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void whenDescriptorIsSymlinkToFileOutsideRepositoryThenThrowBadRequest() throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));
        Path outside = Files.writeString(tempDir.resolve("secret.json"), "{}");
        Files.createSymbolicLink(repo.resolve("dp.json"), outside);

        assertThatThrownBy(() -> DescriptorPathResolver.resolve(repo.toFile(), "dp.json"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void whenParentDirectoryIsSymlinkOutsideRepositoryThenThrowBadRequest() throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));
        Path outsideDir = Files.createDirectory(tempDir.resolve("outside"));
        Files.createSymbolicLink(repo.resolve("descriptors"), outsideDir);

        assertThatThrownBy(() -> DescriptorPathResolver.resolve(repo.toFile(), "descriptors/new/dp.json"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void whenDescriptorIsDanglingSymlinkThenThrowBadRequest() throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));
        Files.createSymbolicLink(repo.resolve("dp.json"), tempDir.resolve("does-not-exist.json"));

        assertThatThrownBy(() -> DescriptorPathResolver.resolve(repo.toFile(), "dp.json"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void whenSymlinkPointsInsideRepositoryThenResolve() throws IOException {
        Path repo = Files.createDirectory(tempDir.resolve("repo"));
        Path realDir = Files.createDirectory(repo.resolve("real"));
        Files.createSymbolicLink(repo.resolve("descriptors"), realDir);

        Path resolved = DescriptorPathResolver.resolve(repo.toFile(), "descriptors/dp.json");

        assertThat(resolved).isEqualTo(repo.toAbsolutePath().resolve("descriptors/dp.json"));
    }
}
