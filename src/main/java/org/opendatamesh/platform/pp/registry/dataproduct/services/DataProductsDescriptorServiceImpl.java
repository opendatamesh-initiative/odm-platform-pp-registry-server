package org.opendatamesh.platform.pp.registry.dataproduct.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.services.core.DataProductsService;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.exceptions.InternalException;
import org.opendatamesh.platform.pp.registry.exceptions.NotFoundException;
import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.descriptor.GetDescriptorOptionsRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.descriptor.InitDescriptorCommandRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.descriptor.UpdateDescriptorCommandRes;
import org.opendatamesh.platform.git.exceptions.GitOperationException;
import org.opendatamesh.platform.git.model.*;
import org.opendatamesh.platform.git.provider.GitProvider;
import org.opendatamesh.platform.pp.registry.git.provider.GitProviderFactory;
import org.opendatamesh.platform.git.provider.GitProviderIdentifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;


@Service
public class DataProductsDescriptorServiceImpl implements DataProductsDescriptorService {

    private final DataProductsService dataProductsService;
    private final GitProviderFactory gitProviderFactory;

    private final Logger logger = LoggerFactory.getLogger(getClass());

    public DataProductsDescriptorServiceImpl(DataProductsService dataProductsService,
                                             GitProviderFactory gitProviderFactory) {
        this.dataProductsService = dataProductsService;
        this.gitProviderFactory = gitProviderFactory;
    }

    @Override
    public JsonNode getDescriptor(String dataProductUuid, GetDescriptorOptionsRes options, HttpHeaders headers) {
        GetDescriptorOptionsRes.GitReference optRef = options.getGitReference();
        GitReference referencePointer = new GitReference(optRef.tag(), optRef.branch(), optRef.commit());
        logger.info("Getting descriptor for dataProductUuid={}, referencePointer={}", dataProductUuid,
                referencePointer);
        DataProductRepo dataProductRepo = findDataProductRepo(dataProductUuid);
        logger.info(
                "Resolved data product repo: providerType={}, providerBaseUrl={}, descriptorRootPath={}, remoteUrl={}",
                dataProductRepo.getProviderType(), dataProductRepo.getProviderBaseUrl(),
                dataProductRepo.getDescriptorRootPath(), dataProductRepo.getRemoteUrlHttp());
        GitProvider provider = gitProviderFactory.buildGitProvider(
                new GitProviderIdentifier(dataProductRepo.getProviderType().name(), dataProductRepo.getProviderBaseUrl()),
                headers
        );
        Repository gitRepo = provider
                .getRepository(dataProductRepo.getExternalIdentifier(), dataProductRepo.getOwnerId())
                .orElseThrow(() -> new BadRequestException(
                        "No remote repository was found for data product with id " + dataProductRepo.getUuid()));
        RepositoryPointer repositoryPointer = buildRepositoryPointer(referencePointer, dataProductRepo.getDefaultBranch());
        logger.info("Built repository pointer for externalId={}, ownerId={}", dataProductRepo.getExternalIdentifier(),
                dataProductRepo.getOwnerId());
        AtomicReference<JsonNode> descriptor = new AtomicReference<>();
        try {
            provider.gitOperation().readRepository(gitRepo, repositoryPointer, repository -> {
                logger.info("Repository cloned/checked out at {} for dataProductUuid={}", repository.getAbsolutePath(),
                        dataProductUuid);
                Path descriptorPath = DescriptorPathResolver.resolve(repository, dataProductRepo.getDescriptorRootPath());
                if (!Files.isRegularFile(descriptorPath)) {
                    logger.info("Descriptor file does not exist at: {} for repository: {}",
                            dataProductRepo.getDescriptorRootPath(), dataProductRepo.getRemoteUrlHttp());
                    throw new NotFoundException("Descriptor file not found at path "
                            + dataProductRepo.getDescriptorRootPath() + " for data product " + dataProductUuid);
                }
                try {
                    descriptor.set(new ObjectMapper().readTree(descriptorPath.toFile()));
                    logger.info("Successfully read and parsed descriptor from {} for dataProductUuid={}",
                            dataProductRepo.getDescriptorRootPath(), dataProductUuid);
                } catch (JsonProcessingException e) {
                    logger.warn("Descriptor file is malformed at: {}, for repository: {}",
                            dataProductRepo.getDescriptorRootPath(), dataProductRepo.getRemoteUrlHttp(), e);
                    throw new ResourceConflictException("Unable to process descriptor file: " + e.getMessage(), e);
                } catch (IOException e) {
                    logger.warn("Could not access descriptor file at: {}, for repository: {}",
                            dataProductRepo.getDescriptorRootPath(), dataProductRepo.getRemoteUrlHttp(), e);
                    throw new ResourceConflictException("Unable to process descriptor file: " + e.getMessage(), e);
                }
            });
        } catch (GitOperationException e) {
            logger.warn("Failed to get repository content for data product {}: {}", dataProductUuid, e.getMessage(), e);
            throw new BadRequestException(
                    "Failed to get repository content for data product " + dataProductUuid + ": " + e.getMessage(), e);
        }
        return descriptor.get();
    }

    @Override
    public void initDescriptor(String dataProductUuid, JsonNode content, InitDescriptorCommandRes options, HttpHeaders headers) {
        String branch = options.getBranch();
        String authorName = options.getAuthorName();
        String authorEmail = options.getAuthorEmail();
        logger.info("Initializing descriptor for dataProductUuid={}, branch={}, authorName={}", dataProductUuid, branch,
                authorName);
        DataProductRepo dataProductRepo = findDataProductRepo(dataProductUuid);
        logger.info(
                "Resolved data product repo: providerType={}, providerBaseUrl={}, descriptorRootPath={}, defaultBranch={}",
                dataProductRepo.getProviderType(), dataProductRepo.getProviderBaseUrl(),
                dataProductRepo.getDescriptorRootPath(), dataProductRepo.getDefaultBranch());
        GitProvider provider = gitProviderFactory.buildGitProvider(
                new GitProviderIdentifier(dataProductRepo.getProviderType().name(), dataProductRepo.getProviderBaseUrl()),
                headers
        );
        String targetBranch = StringUtils.hasText(branch) ? branch : dataProductRepo.getDefaultBranch();
        logger.info("Using target branch: {}", targetBranch);
        Repository gitRepo = provider
                .getRepository(dataProductRepo.getExternalIdentifier(), dataProductRepo.getOwnerId())
                .orElseThrow(() -> new BadRequestException(
                        "No remote repository was found for data product with id " + dataProductRepo.getUuid()));
        RepositoryPointer repositoryPointer = new RepositoryPointerBranch(targetBranch);

        try {
            provider.gitOperation().readRepository(gitRepo, repositoryPointer, repository -> {
                logger.info("Repository checked out at {} for init descriptor, dataProductUuid={}",
                        repository.getAbsolutePath(), dataProductUuid);
                writeCommitAndPushDescriptor(provider, repository, dataProductRepo, content, targetBranch,
                        new Commit("Init Commit", authorName, authorEmail));
            });
        } catch (GitOperationException e) {
            logger.warn("Failed to initialize repository for dataProductUuid={}: {}", dataProductUuid,
                    e.getMessage(), e);
            throw new BadRequestException("Failed to access repository (e.g. branch not found): " + e.getMessage(), e);
        }
    }

    @Override
    public void updateDescriptor(String dataProductUuid, JsonNode content, UpdateDescriptorCommandRes options, HttpHeaders headers) {
        String branch = options.getBranch();
        String commitMessage = options.getCommitMessage();
        String baseCommit = options.getBaseCommit();
        String authorName = options.getAuthorName();
        String authorEmail = options.getAuthorEmail();
        logger.info(
                "Updating descriptor for dataProductUuid={}, branch={}, commitMessage={}, baseCommit={}, authorName={}",
                dataProductUuid, branch, commitMessage, baseCommit, authorName);
        DataProductRepo dataProductRepo = findDataProductRepo(dataProductUuid);
        validateUpdateDescriptorOptions(branch, commitMessage, baseCommit);
        logger.info("Resolved data product repo: providerType={}, providerBaseUrl={}, descriptorRootPath={}",
                dataProductRepo.getProviderType(), dataProductRepo.getProviderBaseUrl(),
                dataProductRepo.getDescriptorRootPath());
        GitProvider provider = gitProviderFactory.buildGitProvider(
                new GitProviderIdentifier(dataProductRepo.getProviderType().name(), dataProductRepo.getProviderBaseUrl()),
                headers
        );
        Repository gitRepo = provider
                .getRepository(dataProductRepo.getExternalIdentifier(), dataProductRepo.getOwnerId())
                .orElseThrow(() -> new BadRequestException(
                        "No remote repository was found for data product with id " + dataProductRepo.getUuid()));
        RepositoryPointer repositoryPointer = new RepositoryPointerBranch(branch);

        try {
            provider.gitOperation().readRepository(gitRepo, repositoryPointer, repository -> {
                logger.info("Repository checked out at {} for update descriptor, dataProductUuid={}",
                        repository.getAbsolutePath(), dataProductUuid);
                validateBaseCommit(branch, baseCommit, repository, provider);
                logger.info("Base commit validated: {}", baseCommit);
                writeCommitAndPushDescriptor(provider, repository, dataProductRepo, content, branch,
                        new Commit(commitMessage, authorName, authorEmail));
            });
        } catch (GitOperationException e) {
            logger.warn("Failed to update repository descriptor for data product {}: {}", dataProductUuid, e.getMessage(), e);
            throw new BadRequestException("Failed to update repository descriptor: " + e.getMessage(), e);
        }
    }

    private DataProductRepo findDataProductRepo(String dataProductUuid) {
        return Optional.ofNullable(dataProductsService.findOne(dataProductUuid).getDataProductRepo())
                .orElseThrow(() -> new BadRequestException("Data product does not have an associated repository"));
    }

    private void validateUpdateDescriptorOptions(String branch, String commitMessage, String baseCommit) {
        if (!StringUtils.hasText(branch)) {
            throw new BadRequestException("Missing required parameter: branch");
        }
        if (!StringUtils.hasText(commitMessage)) {
            throw new BadRequestException("Missing required parameter: commitMessage");
        }
        if (!StringUtils.hasText(baseCommit)) {
            throw new BadRequestException("Missing required parameter: baseCommit");
        }
    }

    /**
     * Writes the descriptor, then commits and pushes it to {@code branch}. When the content is
     * identical to the one already in the repository there is nothing to commit and the operation
     * is a no-op.
     */
    private void writeCommitAndPushDescriptor(GitProvider provider, File repository, DataProductRepo dataProductRepo,
                                              JsonNode content, String branch, Commit commit) {
        Path descriptorPath = DescriptorPathResolver.resolve(repository, dataProductRepo.getDescriptorRootPath());
        try {
            Files.createDirectories(descriptorPath.getParent());
            Files.writeString(descriptorPath, content.toPrettyString(), StandardCharsets.UTF_8);
            logger.info("Wrote descriptor content to {}", descriptorPath);
        } catch (IOException e) {
            logger.warn("I/O error while writing descriptor file {}: {}", descriptorPath, e.getMessage(), e);
            throw new InternalException("Failed to write or create descriptor file: " + e.getMessage(), e);
        }

        provider.gitOperation().addFiles(repository, List.of(descriptorPath.toFile()));
        logger.info("Staged descriptor file for commit");
        if (provider.gitOperation().isWorkingTreeClean(repository)) {
            logger.info("Descriptor content is unchanged on branch {}: nothing to commit", branch);
            return;
        }
        provider.gitOperation().commit(repository, commit);
        GitPushSupport.pushBranch(provider.gitOperation(), repository, branch);
        logger.info("Pushed descriptor commit to branch {}", branch);
    }

    private void validateBaseCommit(String branch, String baseCommit, File repository, GitProvider provider) {
        String headCommit = provider.gitOperation().getHeadSha(repository, branch);
        if (!baseCommit.equals(headCommit)) {
            throw new ResourceConflictException(
                    "Conflict detected: base commit " + baseCommit + " does not match latest commit " + headCommit
            );
        }
    }

    private RepositoryPointer buildRepositoryPointer(GitReference pointer, String defaultBranch) {
        return switch (pointer.type()) {
            case TAG -> new RepositoryPointerTag(pointer.tag());
            case BRANCH -> new RepositoryPointerBranch(pointer.branch());
            case COMMIT -> new RepositoryPointerCommit(pointer.commit());
            case DEFAULT_BRANCH -> {
                if (!StringUtils.hasText(defaultBranch)) {
                    throw new BadRequestException(
                            "No tag, branch or commit was specified and the repository has no default branch");
                }
                yield new RepositoryPointerBranch(defaultBranch);
            }
        };
    }

    private record GitReference(String tag, String branch, String commit) {
        enum VersionType {TAG, BRANCH, COMMIT, DEFAULT_BRANCH}

        VersionType type() {
            if (StringUtils.hasText(tag)) return VersionType.TAG;
            if (StringUtils.hasText(branch)) return VersionType.BRANCH;
            if (StringUtils.hasText(commit)) return VersionType.COMMIT;
            return VersionType.DEFAULT_BRANCH;
        }
    }

}
