package org.opendatamesh.platform.pp.registry.dataproduct.services.core;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductAdditionalRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoOwnerType;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoProviderType;
import org.opendatamesh.platform.pp.registry.dataproduct.repositories.DataProductsRepository;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductMapper;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductSearchOptions;
import org.opendatamesh.platform.pp.registry.utils.repositories.PagingAndSortingAndSpecificationExecutorRepository;
import org.opendatamesh.platform.pp.registry.utils.repositories.SpecsUtils;
import org.opendatamesh.platform.pp.registry.utils.services.GenericMappedAndFilteredCrudServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


@Service
public class DataProductsServiceImpl extends GenericMappedAndFilteredCrudServiceImpl<DataProductSearchOptions, DataProductRes, DataProduct, String> implements DataProductsService {

    private static final String BLUEPRINT_UUID_FIELD = "blueprintUuid";
    private static final String BLUEPRINT_NAME_FIELD = "blueprintName";
    private static final String BLUEPRINT_SCHEMA_VERSION_FIELD = "schemaVersion";
    private static final String DEFAULT_BLUEPRINT_SCHEMA_VERSION = "1";

    private final DataProductMapper mapper;
    private final DataProductsRepository repository;

    @Autowired
    public DataProductsServiceImpl(DataProductMapper mapper, DataProductsRepository repository) {
        this.mapper = mapper;
        this.repository = repository;
    }


    @Override
    protected PagingAndSortingAndSpecificationExecutorRepository<DataProduct, String> getRepository() {
        return repository;
    }

    @Override
    protected void validate(DataProduct objectToValidate) {
        if (objectToValidate == null) {
            throw new BadRequestException("DataProduct cannot be null");
        }

        // Validate required fields
        validateRequiredFields(objectToValidate);

        // Validate field constraints
        validateFieldConstraints(objectToValidate);

        // Validate nested DataProductRepo if present
        if (objectToValidate.getDataProductRepo() != null) {
            validateDataProductRepo(objectToValidate.getDataProductRepo());
        }

        // Validate additional data product repositories if present
        if (objectToValidate.getAdditionalDataProductRepos() != null) {
            validateAdditionalDataProductRepos(objectToValidate.getAdditionalDataProductRepos());
        }

        if (objectToValidate.getBlueprint() != null) {
            validateBlueprint(objectToValidate.getBlueprint());
        }
    }

    private void validateRequiredFields(DataProduct dataProduct) {
        validateRequired("FQN", dataProduct.getFqn());
        validateRequired("Name", dataProduct.getName());
        validateRequired("Domain", dataProduct.getDomain());
    }

    private void validateFieldConstraints(DataProduct dataProduct) {
        validateLength("FQN", dataProduct.getFqn(), 255);
        validateLength("Domain", dataProduct.getDomain(), 255);
        validateLength("Name", dataProduct.getName(), 255);
        validateLength("Display name", dataProduct.getDisplayName(), 255);
    }

    private void validateDataProductRepo(DataProductRepo dataProductRepo) {
        if (dataProductRepo == null) return;

        // Required fields (except description)
        validateRequired("Repository name", dataProductRepo.getName());
        validateRequired("External identifier", dataProductRepo.getExternalIdentifier());
        validateRequired("Descriptor root path", dataProductRepo.getDescriptorRootPath());
        validateRequired("HTTP remote URL", dataProductRepo.getRemoteUrlHttp());
        validateRequired("SSH remote URL", dataProductRepo.getRemoteUrlSsh());
        validateRequired("Default branch", dataProductRepo.getDefaultBranch());
        validateRequired("Provider base URL", dataProductRepo.getProviderBaseUrl());
        validateRequired("Owner ID", dataProductRepo.getOwnerId());

        if (dataProductRepo.getProviderType() == null) {
            throw new BadRequestException("Provider type is required");
        }

        // Validate provider type
        try {
            DataProductRepoProviderType.fromString(dataProductRepo.getProviderType().name());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid provider type: " + dataProductRepo.getProviderType());
        }

        if (dataProductRepo.getOwnerType() == null) {
            throw new BadRequestException("Owner type is required");
        }

        // Validate owner type
        try {
            DataProductRepoOwnerType.fromString(dataProductRepo.getOwnerType().name());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid owner type: " + dataProductRepo.getOwnerType());
        }

        // Length constraints
        validateLength("Repository name", dataProductRepo.getName(), 255);
        validateLength("External identifier", dataProductRepo.getExternalIdentifier(), 255);
        validateLength("Default branch", dataProductRepo.getDefaultBranch(), 255);
        validateLength("Descriptor root path", dataProductRepo.getDescriptorRootPath(), 500);
        validateLength("HTTP remote URL", dataProductRepo.getRemoteUrlHttp(), 500);
        validateLength("SSH remote URL", dataProductRepo.getRemoteUrlSsh(), 500);
        validateLength("Provider base URL", dataProductRepo.getProviderBaseUrl(), 500);
        validateLength("Owner ID", dataProductRepo.getOwnerId(), 255);
    }

    private void validateAdditionalDataProductRepos(List<DataProductAdditionalRepo> additionalDataProductRepos) {
        Set<String> seenRepositoryKeys = new HashSet<>();
        for (DataProductAdditionalRepo additionalRepo : additionalDataProductRepos) {
            if (additionalRepo == null) {
                throw new BadRequestException("Additional repository entry cannot be null");
            }
            validateAdditionalRepo(additionalRepo);
            String repositoryKey = additionalRepo.getRepositoryKey();
            if (StringUtils.hasText(repositoryKey) && !seenRepositoryKeys.add(repositoryKey)) {
                throw new BadRequestException("Duplicate repository key in additional repositories: " + repositoryKey);
            }
        }
    }

    private void validateAdditionalRepo(DataProductAdditionalRepo additionalRepo) {
        validateRequired("Repository key", additionalRepo.getRepositoryKey());
        validateRequired("Repository name", additionalRepo.getName());
        validateRequired("External identifier", additionalRepo.getExternalIdentifier());
        validateRequired("HTTP remote URL", additionalRepo.getRemoteUrlHttp());
        validateRequired("SSH remote URL", additionalRepo.getRemoteUrlSsh());
        validateRequired("Default branch", additionalRepo.getDefaultBranch());
        validateRequired("Provider base URL", additionalRepo.getProviderBaseUrl());
        validateRequired("Owner ID", additionalRepo.getOwnerId());

        if (additionalRepo.getProviderType() == null) {
            throw new BadRequestException("Provider type is required");
        }

        try {
            DataProductRepoProviderType.fromString(additionalRepo.getProviderType().name());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid provider type: " + additionalRepo.getProviderType());
        }

        if (additionalRepo.getOwnerType() == null) {
            throw new BadRequestException("Owner type is required");
        }

        try {
            DataProductRepoOwnerType.fromString(additionalRepo.getOwnerType().name());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid owner type: " + additionalRepo.getOwnerType());
        }

        validateLength("Repository key", additionalRepo.getRepositoryKey(), 255);
        validateLength("Repository name", additionalRepo.getName(), 255);
        validateLength("External identifier", additionalRepo.getExternalIdentifier(), 255);
        validateLength("Default branch", additionalRepo.getDefaultBranch(), 255);
        validateLength("HTTP remote URL", additionalRepo.getRemoteUrlHttp(), 500);
        validateLength("SSH remote URL", additionalRepo.getRemoteUrlSsh(), 500);
        validateLength("Provider base URL", additionalRepo.getProviderBaseUrl(), 500);
        validateLength("Owner ID", additionalRepo.getOwnerId(), 255);
    }

    private void validateBlueprint(JsonNode blueprint) {
        if (!blueprint.isObject()) {
            throw new BadRequestException("Blueprint must be an object");
        }
        validateRequired("Blueprint UUID", blueprint.path(BLUEPRINT_UUID_FIELD).asText(null));
        validateRequired("Blueprint name", blueprint.path(BLUEPRINT_NAME_FIELD).asText(null));
    }

    private void validateRequired(String fieldName, String value) {
        if (!StringUtils.hasText(value)) {
            throw new BadRequestException(fieldName + " is required");
        }
    }

    private void validateLength(String fieldName, String value, int maxLength) {
        if (StringUtils.hasText(value) && value.length() > maxLength) {
            throw new BadRequestException(fieldName + " cannot exceed " + maxLength + " characters");
        }
    }


    @Override
    protected void reconcile(DataProduct objectToReconcile) {
        if (objectToReconcile == null) {
            return;
        }

        // Reconcile nested DataProductRepo if present
        if (objectToReconcile.getDataProductRepo() != null) {
            reconcileDataProductRepo(objectToReconcile.getDataProductRepo(), objectToReconcile);
        }

        // Reconcile additional repositories if present
        if (objectToReconcile.getAdditionalDataProductRepos() != null) {
            for (DataProductAdditionalRepo additionalRepo : objectToReconcile.getAdditionalDataProductRepos()) {
                if (additionalRepo != null) {
                    reconcileAdditionalRepo(additionalRepo, objectToReconcile);
                }
            }
        }

        if (objectToReconcile.getBlueprint() instanceof ObjectNode blueprint) {
            reconcileBlueprintSchemaVersion(blueprint);
        }
    }

    private void reconcileBlueprintSchemaVersion(ObjectNode blueprint) {
        if (!StringUtils.hasText(blueprint.path(BLUEPRINT_SCHEMA_VERSION_FIELD).asText(null))) {
            blueprint.put(BLUEPRINT_SCHEMA_VERSION_FIELD, DEFAULT_BLUEPRINT_SCHEMA_VERSION);
        }
    }

    private void reconcileDataProductRepo(DataProductRepo dataProductRepo, DataProduct parentDataProduct) {
        // Set the parent DataProduct reference
        dataProductRepo.setDataProduct(parentDataProduct);

        // Set the dataProductUuid to maintain consistency
        if (parentDataProduct.getUuid() != null) {
            dataProductRepo.setDataProductUuid(parentDataProduct.getUuid());
        }

    }

    private void reconcileAdditionalRepo(DataProductAdditionalRepo additionalRepo, DataProduct parentDataProduct) {
        additionalRepo.setDataProduct(parentDataProduct);
        if (parentDataProduct.getUuid() != null) {
            additionalRepo.setDataProductUuid(parentDataProduct.getUuid());
        }
    }

    @Override
    protected Specification<DataProduct> getSpecFromFilters(DataProductSearchOptions filters) {
        List<Specification<DataProduct>> specs = new ArrayList<>();

        if (filters != null) {
            if (StringUtils.hasText(filters.getDomain())) {
                specs.add(DataProductsRepository.Specs.hasDomain(filters.getDomain()));
            }
            if (StringUtils.hasText(filters.getName())) {
                specs.add(DataProductsRepository.Specs.hasName(filters.getName()));
            }
            if (StringUtils.hasText(filters.getFqn())) {
                specs.add(DataProductsRepository.Specs.hasFqn(filters.getFqn()));
            }
        }

        return SpecsUtils.combineWithAnd(specs);
    }

    @Override
    protected DataProductRes toRes(DataProduct entity) {
        return mapper.toRes(entity);
    }

    @Override
    protected DataProduct toEntity(DataProductRes resource) {
        return mapper.toEntity(resource);
    }

    @Override
    protected void beforeCreation(DataProduct objectToCreate) {
        validateNaturalKeyConstraints(objectToCreate, null);
    }

    @Override
    protected void beforeOverwrite(DataProduct objectToOverwrite) {
        // For overwrite, we need to validate uniqueness excluding the current entity
        validateNaturalKeyConstraints(objectToOverwrite, objectToOverwrite.getUuid());
    }

    @Override
    public DataProductRes overwriteResource(String uuid, DataProductRes resource) {
        // Force the UUID in the resource to match the path parameter
        resource.setUuid(uuid);
        DataProduct entityToOverwrite = toEntity(resource);
        keepBlueprintWhenOmitted(uuid, entityToOverwrite);
        return toRes(overwrite(uuid, entityToOverwrite));
    }

    /**
     * The blueprint link is managed through init and update-documentation-fields:
     * a generic overwrite without the link must not remove it.
     */
    private void keepBlueprintWhenOmitted(String uuid, DataProduct entityToOverwrite) {
        if (entityToOverwrite.getBlueprint() == null) {
            repository.findById(uuid)
                    .ifPresent(existing -> entityToOverwrite.setBlueprint(existing.getBlueprint()));
        }
    }

    /**
     * Validates uniqueness constraints for name+domain and fqn
     *
     * @param dataProduct the data product to validate
     * @param excludeUuid UUID to exclude from uniqueness check (for updates)
     */
    private void validateNaturalKeyConstraints(DataProduct dataProduct, String excludeUuid) {
        // Validate name+domain uniqueness
        boolean existsByNameAndDomain;
        if (StringUtils.hasText(excludeUuid)) {
            existsByNameAndDomain = repository.existsByNameIgnoreCaseAndDomainIgnoreCaseAndUuidNot(
                    dataProduct.getName(), dataProduct.getDomain(), excludeUuid);
        } else {
            existsByNameAndDomain = repository.existsByNameIgnoreCaseAndDomainIgnoreCase(
                    dataProduct.getName(), dataProduct.getDomain());
        }

        if (existsByNameAndDomain) {
            throw new ResourceConflictException(
                    String.format("A data product with name '%s' and domain '%s' already exists",
                            dataProduct.getName(), dataProduct.getDomain()));
        }

        // Validate FQN uniqueness
        boolean existsByFqn;
        if (StringUtils.hasText(excludeUuid)) {
            existsByFqn = repository.existsByFqnIgnoreCaseAndUuidNot(dataProduct.getFqn(), excludeUuid);
        } else {
            existsByFqn = repository.existsByFqnIgnoreCase(dataProduct.getFqn());
        }

        if (existsByFqn) {
            throw new ResourceConflictException(
                    String.format("A data product with FQN '%s' already exists", dataProduct.getFqn()));
        }
    }

}
