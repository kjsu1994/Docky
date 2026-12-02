package community.facility.medical.service;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class MedicalServiceTransactionBoundaryTest {

    @Test
    void processDistributedBackfillChunkIsNotAnnotatedTransactional() throws Exception {
        Method method = MedicalService.class.getMethod(
                "processDistributedBackfillChunk",
                int.class,
                String.class,
                int.class
        );
        assertThat(method.getAnnotation(Transactional.class)).isNull();
    }

    @Test
    void claimGeocodeQueueChunkUsesRequiresNewTransaction() throws Exception {
        Method method = MedicalImportBatchWriter.class.getMethod(
                "claimGeocodeQueueChunk",
                int.class,
                int.class,
                String.class,
                java.time.LocalDateTime.class
        );
        Transactional annotation = method.getAnnotation(Transactional.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.propagation()).isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
    }
}
