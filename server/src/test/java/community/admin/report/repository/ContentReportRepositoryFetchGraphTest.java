package community.admin.report.repository;

import community.admin.report.entity.ContentReport;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ContentReportRepositoryFetchGraphTest {

    @Test
    void reportResponseReadMethodsFetchReporterUsedByDtoMapping() throws Exception {
        assertEntityGraph(
                ContentReportRepository.class.getMethod(
                        "findByReporterMemberIdOrderByCreatedAtDescReportIdDesc",
                        long.class,
                        Pageable.class
                ),
                "reporter"
        );
        assertEntityGraph(
                ContentReportRepository.class.getMethod(
                        "findByReporterMemberIdAndReportStatusOrderByCreatedAtDescReportIdDesc",
                        long.class,
                        ContentReport.ReportStatus.class,
                        Pageable.class
                ),
                "reporter"
        );
        assertEntityGraph(
                ContentReportRepository.class.getMethod(
                        "findByReportStatusOrderByCreatedAtDescReportIdDesc",
                        ContentReport.ReportStatus.class,
                        Pageable.class
                ),
                "reporter"
        );
        assertEntityGraph(
                ContentReportRepository.class.getMethod("findAllByOrderByCreatedAtDescReportIdDesc", Pageable.class),
                "reporter"
        );
        assertEntityGraph(
                ContentReportRepository.class.getMethod("findByReportId", Long.class),
                "reporter"
        );
    }

    private void assertEntityGraph(Method method, String... attributePaths) {
        EntityGraph entityGraph = method.getAnnotation(EntityGraph.class);
        assertThat(entityGraph).isNotNull();
        assertThat(Arrays.asList(entityGraph.attributePaths())).containsExactlyInAnyOrder(attributePaths);
    }
}
