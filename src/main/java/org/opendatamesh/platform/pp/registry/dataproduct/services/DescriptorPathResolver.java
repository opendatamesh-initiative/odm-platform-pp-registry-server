package org.opendatamesh.platform.pp.registry.dataproduct.services;

import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/**
 * Resolves the descriptor path of a data product inside a local repository clone, making sure it
 * cannot point outside of the clone (through '..' segments, absolute paths or symbolic links).
 */
final class DescriptorPathResolver {

    private DescriptorPathResolver() {
    }

    /**
     * @param repositoryRoot     the root directory of the local clone
     * @param descriptorRootPath the descriptor path relative to the repository root (a leading '/'
     *                           means the repository root)
     * @return the normalized absolute descriptor path, guaranteed to be inside the repository
     * @throws BadRequestException if the path resolves outside of the repository
     */
    static Path resolve(File repositoryRoot, String descriptorRootPath) {
        if (descriptorRootPath == null || descriptorRootPath.indexOf('\0') >= 0) {
            throw invalidPath(descriptorRootPath);
        }
        Path root = repositoryRoot.toPath().toAbsolutePath().normalize();
        String relativePath = descriptorRootPath.replaceFirst("^/+", "");
        Path resolved = root.resolve(relativePath).normalize();
        if (!resolved.startsWith(root) || resolved.equals(root)) {
            throw invalidPath(descriptorRootPath);
        }
        try {
            Path realRoot = root.toRealPath();
            // Follow symbolic links of the deepest existing element: what does not exist yet
            // will be created as a regular directory/file below it.
            Path existing = resolved;
            while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
                existing = existing.getParent();
            }
            if (existing == null || !existing.toRealPath().startsWith(realRoot)) {
                throw invalidPath(descriptorRootPath);
            }
        } catch (IOException e) {
            // e.g. a dangling symbolic link
            throw new BadRequestException("Descriptor path cannot be resolved inside the repository: "
                    + descriptorRootPath, e);
        }
        return resolved;
    }

    private static BadRequestException invalidPath(String descriptorRootPath) {
        return new BadRequestException("Descriptor path must point to a file inside the repository: "
                + descriptorRootPath);
    }
}
