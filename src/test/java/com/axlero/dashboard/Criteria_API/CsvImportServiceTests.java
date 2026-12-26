package com.axlero.dashboard.Criteria_API;

import com.axlero.dashboard.Criteria_API.dataset.dto.ImportResult;
import com.axlero.dashboard.Criteria_API.dataset.entity.Dataset;
import com.axlero.dashboard.Criteria_API.dataset.repository.DatasetRepository;
import com.axlero.dashboard.Criteria_API.dataset.repository.SalesRecordRepository;
import com.axlero.dashboard.Criteria_API.dataset.service.CsvImportService;
import com.axlero.dashboard.Criteria_API.exception.ApiException;
import com.axlero.dashboard.Criteria_API.metric.cache.MetricCache;
import com.axlero.dashboard.Criteria_API.workspace.member.enums.WorkspaceRole;
import com.axlero.dashboard.Criteria_API.workspace.service.WorkspaceAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CsvImportServiceTests {

    @Mock
    private WorkspaceAccessService accessService;
    @Mock
    private DatasetRepository datasetRepository;
    @Mock
    private SalesRecordRepository salesRecordRepository;
    @Mock
    private MetricCache metricCache;

    private CsvImportService service;
    private Dataset dataset;

    @BeforeEach
    void setUp() {
        service = new CsvImportService(accessService, datasetRepository, salesRecordRepository, metricCache);
        dataset = new Dataset();
        dataset.setId(10L);
        dataset.setDatasetKey("sales");
        dataset.setName("Sales");
    }

    @Test
    void importGoodCsvSavesRowsAndEvictsCache() {
        String csv = """
                region,product,amount,quantity,saleDate
                North,Laptop,1250.50,2,2026-10-01
                South,"Phone, Pro",699.00,3,2026-10-02
                """;
        MockMultipartFile file = csvFile(csv);
        when(datasetRepository.findByWorkspaceIdAndDatasetKey(1L, "sales")).thenReturn(Optional.of(dataset));

        ImportResult result = service.importCsv(42L, 1L, "sales", file);

        assertThat(result.datasetKey()).isEqualTo("sales");
        assertThat(result.rowsImported()).isEqualTo(2);
        verify(accessService).requireRole(1L, 42L, WorkspaceRole.ADMIN);
        verify(salesRecordRepository).saveAll(anyList());
        verify(salesRecordRepository).flush();
        verify(metricCache).evictDataset(1L, "sales");
    }

    @Test
    void importBadRowAndFormulaInjectionSavesNothing() {
        String csv = """
                region,product,amount,quantity,saleDate
                North,Laptop,100.00,1,2026-10-01
                =SUM(A1:A2),Phone,-5.00,abc,2026/10/02
                """;
        MockMultipartFile file = csvFile(csv);
        when(datasetRepository.findByWorkspaceIdAndDatasetKey(1L, "sales")).thenReturn(Optional.of(dataset));

        assertThatThrownBy(() -> service.importCsv(42L, 1L, "sales", file))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(api.getFieldErrors()).extracting(e -> e.field()).contains("row 3");
                    assertThat(api.getFieldErrors()).anyMatch(e -> e.message().contains("formula"));
                });

        verify(salesRecordRepository, never()).saveAll(anyList());
        verify(metricCache, never()).evictDataset(anyLong(), anyString());
    }

    @Test
    void importWrongRoleThrowsForbiddenAndSavesNothing() {
        MockMultipartFile file = csvFile("region,product,amount,quantity,saleDate\nNorth,Laptop,10.00,1,2026-10-01\n");
        when(accessService.requireRole(1L, 99L, WorkspaceRole.ADMIN))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "Forbidden"));

        assertThatThrownBy(() -> service.importCsv(99L, 1L, "sales", file))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verifyNoInteractions(datasetRepository, salesRecordRepository, metricCache);
    }

    @Test
    void importWrongWorkspaceThrowsNotFound() {
        MockMultipartFile file = csvFile("region,product,amount,quantity,saleDate\nNorth,Laptop,10.00,1,2026-10-01\n");
        when(datasetRepository.findByWorkspaceIdAndDatasetKey(2L, "sales")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.importCsv(42L, 2L, "sales", file))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verifyNoInteractions(salesRecordRepository, metricCache);
    }

    @Test
    void importBadHeaderThrowsBadRequest() {
        MockMultipartFile file = csvFile("city,item,price,qty,date\nNorth,Laptop,10.00,1,2026-10-01\n");
        when(datasetRepository.findByWorkspaceIdAndDatasetKey(1L, "sales")).thenReturn(Optional.of(dataset));

        assertThatThrownBy(() -> service.importCsv(42L, 1L, "sales", file))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(salesRecordRepository, metricCache);
    }

    private static MockMultipartFile csvFile(String content) {
        return new MockMultipartFile(
                "file",
                "sales.csv",
                "text/csv",
                content.getBytes(StandardCharsets.UTF_8)
        );
    }
}
