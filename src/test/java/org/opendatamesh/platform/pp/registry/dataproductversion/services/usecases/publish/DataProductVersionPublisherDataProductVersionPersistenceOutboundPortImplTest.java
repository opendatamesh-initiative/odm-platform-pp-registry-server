package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.publish;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.dataproductversion.entities.DataProductVersionShort;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.core.DataProductVersionCrudService;
import org.opendatamesh.platform.pp.registry.dataproductversion.services.core.DataProductVersionsQueryService;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.DataProductVersionSearchOptions;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.DataProductVersionValidationStateRes;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataProductVersionPublisherDataProductVersionPersistenceOutboundPortImplTest {

    @Mock
    private DataProductVersionCrudService dataProductVersionCrudService;

    @Mock
    private DataProductVersionsQueryService dataProductVersionsQueryService;

    private DataProductVersionPublisherDataProductVersionPersistenceOutboundPortImpl persistencePort;

    @BeforeEach
    void setUp() {
        persistencePort = new DataProductVersionPublisherDataProductVersionPersistenceOutboundPortImpl(
                dataProductVersionCrudService, dataProductVersionsQueryService);
    }

    @Test
    void whenFindingThePreviousVersionThenOnlyApprovedVersionsAreSearchedNewestFirst() {
        // Given
        DataProductVersionShort approvedVersion = versionShort("approved-uuid");
        when(dataProductVersionsQueryService.findAllShort(any(Pageable.class), any(DataProductVersionSearchOptions.class)))
                .thenReturn(new PageImpl<>(List.of(approvedVersion)));

        // When
        Optional<DataProductVersionShort> previous = persistencePort.findLatestApprovedByDataProductUuidExcludingUuid("dp-uuid", "new-uuid");

        // Then
        assertThat(previous).containsSame(approvedVersion);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<DataProductVersionSearchOptions> filterCaptor = ArgumentCaptor.forClass(DataProductVersionSearchOptions.class);
        verify(dataProductVersionsQueryService).findAllShort(pageableCaptor.capture(), filterCaptor.capture());
        assertThat(filterCaptor.getValue().getDataProductUuid()).isEqualTo("dp-uuid");
        assertThat(filterCaptor.getValue().getValidationState()).isEqualTo(DataProductVersionValidationStateRes.APPROVED);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("createdAt"))
                .isEqualTo(Sort.Order.desc("createdAt"));
    }

    @Test
    void whenTheOnlyApprovedVersionIsTheExcludedOneThenNoPreviousVersionIsReturned() {
        // Given
        when(dataProductVersionsQueryService.findAllShort(any(Pageable.class), any(DataProductVersionSearchOptions.class)))
                .thenReturn(new PageImpl<>(List.of(versionShort("new-uuid"))));

        // When
        Optional<DataProductVersionShort> previous = persistencePort.findLatestApprovedByDataProductUuidExcludingUuid("dp-uuid", "new-uuid");

        // Then
        assertThat(previous).isEmpty();
    }

    private DataProductVersionShort versionShort(String uuid) {
        DataProductVersionShort versionShort = new DataProductVersionShort();
        versionShort.setUuid(uuid);
        versionShort.setDataProductUuid("dp-uuid");
        return versionShort;
    }
}
