package org.opendatamesh.platform.pp.registry.old.v1.registryservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.dpds.parser.IdentifierStrategyFactory;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.services.core.DataProductsService;
import org.opendatamesh.platform.pp.registry.exceptions.NotFoundException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductSearchOptions;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RegistryV1ServiceTest {

    private static final int PAGE_SIZE = 1000;
    private static final long TOTAL_DATA_PRODUCTS = PAGE_SIZE + 1L;

    private final IdentifierStrategy identifierStrategy = IdentifierStrategyFactory.getDefault("org.opendatamesh");
    private DataProductsService dataProductsService;
    private RegistryV1Service registryV1Service;

    @BeforeEach
    void setUp() {
        dataProductsService = mock(DataProductsService.class);
        registryV1Service = new RegistryV1Service();
        ReflectionTestUtils.setField(registryV1Service, "dataProductsService", dataProductsService);
        ReflectionTestUtils.setField(registryV1Service, "identifierStrategy", identifierStrategy);
        when(dataProductsService.findOne(anyString())).thenThrow(new NotFoundException("not found"));
    }

    /*
    Scenario: A data product is found by its legacy (fqn-derived) id even when it is beyond the first 1000 data products
      Given more than 1000 data products, the searched one being on the second page
      When the data product is requested with its legacy id
      Then all pages are scanned with a stable sort and the data product is returned
    */
    @Test
    void whenLegacyIdBelongsToDataProductBeyondFirstPageThenDataProductIsFound() {
        // Given
        DataProduct target = dataProduct("target-uuid", "urn:dpds:test:dataproducts:target:1");
        List<DataProduct> firstPage = new ArrayList<>();
        for (int i = 0; i < PAGE_SIZE; i++) {
            firstPage.add(dataProduct("uuid-" + i, "urn:dpds:test:dataproducts:other" + i + ":1"));
        }
        when(dataProductsService.findAllFiltered(any(Pageable.class), any(DataProductSearchOptions.class)))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(0);
                    List<DataProduct> content = pageable.getPageNumber() == 0 ? firstPage : List.of(target);
                    return new PageImpl<>(content, pageable, TOTAL_DATA_PRODUCTS);
                });

        // When
        RegistryV1DataProductResource result = registryV1Service.getDataProduct(identifierStrategy.getId(target.getFqn()));

        // Then
        assertThat(result.getId()).isEqualTo("target-uuid");
        assertThat(result.getFullyQualifiedName()).isEqualTo(target.getFqn());
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(dataProductsService, times(2)).findAllFiltered(pageableCaptor.capture(), any(DataProductSearchOptions.class));
        assertThat(pageableCaptor.getAllValues()).extracting(Pageable::getPageNumber).containsExactly(0, 1);
        assertThat(pageableCaptor.getAllValues()).allSatisfy(pageable ->
                assertThat(pageable.getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "uuid")));
    }

    /*
    Scenario: An unknown legacy id is reported as not found after scanning every page
    */
    @Test
    void whenLegacyIdDoesNotMatchAnyDataProductThenNotFound() {
        // Given
        when(dataProductsService.findAllFiltered(any(Pageable.class), any(DataProductSearchOptions.class)))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(0);
                    List<DataProduct> content = pageable.getPageNumber() == 0
                            ? List.of(dataProduct("uuid-1", "urn:dpds:test:dataproducts:a:1"))
                            : List.of(dataProduct("uuid-2", "urn:dpds:test:dataproducts:b:1"));
                    return new PageImpl<>(content, PageRequest.of(pageable.getPageNumber(), 1), 2);
                });

        // When / Then
        assertThatThrownBy(() -> registryV1Service.getDataProduct("unknown-id"))
                .isInstanceOf(NotFoundException.class);
        verify(dataProductsService, times(2)).findAllFiltered(any(Pageable.class), any(DataProductSearchOptions.class));
    }

    private DataProduct dataProduct(String uuid, String fqn) {
        DataProduct dataProduct = new DataProduct();
        dataProduct.setUuid(uuid);
        dataProduct.setFqn(fqn);
        return dataProduct;
    }
}
