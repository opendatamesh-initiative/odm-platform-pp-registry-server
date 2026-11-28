package org.opendatamesh.platform.pp.registry.dataproduct.services.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoOwnerType;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoProviderType;
import org.opendatamesh.platform.pp.registry.dataproduct.repositories.DataProductsRepository;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductMapper;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DataProductsServiceImplDescriptorRootPathTest {

    private DataProductsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DataProductsServiceImpl(Mockito.mock(DataProductMapper.class),
                Mockito.mock(DataProductsRepository.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "data-product-descriptor.json",
            "descriptors/data-product-descriptor.json",
            "/data-product-descriptor.json",
            "/descriptors",
            "./descriptors/dp.json"
    })
    void whenDescriptorRootPathIsInsideRepositoryThenValidationPasses(String descriptorRootPath) {
        DataProduct dataProduct = buildDataProduct(descriptorRootPath);

        assertThatCode(() -> service.validate(dataProduct)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "../data-product-descriptor.json",
            "descriptors/../../etc/passwd",
            "/../../etc/passwd",
            "descriptors/..",
            "..",
            "descriptors\\dp.json",
            "C:/Windows/win.ini",
            "c:dp.json"
    })
    void whenDescriptorRootPathEscapesRepositoryThenThrowBadRequest(String descriptorRootPath) {
        DataProduct dataProduct = buildDataProduct(descriptorRootPath);

        assertThatThrownBy(() -> service.validate(dataProduct))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Descriptor root path");
    }

    private DataProduct buildDataProduct(String descriptorRootPath) {
        DataProductRepo repo = new DataProductRepo();
        repo.setName("repo");
        repo.setExternalIdentifier("repo-id");
        repo.setDescriptorRootPath(descriptorRootPath);
        repo.setRemoteUrlHttp("https://github.com/owner/repo.git");
        repo.setRemoteUrlSsh("git@github.com:owner/repo.git");
        repo.setDefaultBranch("main");
        repo.setProviderBaseUrl("https://github.com");
        repo.setOwnerId("owner");
        repo.setProviderType(DataProductRepoProviderType.GITHUB);
        repo.setOwnerType(DataProductRepoOwnerType.ORGANIZATION);

        DataProduct dataProduct = new DataProduct();
        dataProduct.setFqn("domain:dp");
        dataProduct.setName("dp");
        dataProduct.setDomain("domain");
        dataProduct.setDataProductRepo(repo);
        return dataProduct;
    }
}
