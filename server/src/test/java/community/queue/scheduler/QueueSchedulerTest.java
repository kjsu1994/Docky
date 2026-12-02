package community.queue.scheduler;

import community.common.lock.DistributedSchedulerLock;
import community.queue.config.QueueAdmissionProperties;
import community.queue.service.QueueService;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QueueSchedulerTest {

    @Test
    void processQueueAllowsEntryWhenDistributedLockIsAcquired() {
        QueueService queueService = mock(QueueService.class);
        QueueAdmissionProperties queueAdmissionProperties = mock(QueueAdmissionProperties.class);
        DistributedSchedulerLock distributedSchedulerLock = mock(DistributedSchedulerLock.class);
        when(queueAdmissionProperties.getEntryCountPerSecond()).thenReturn(3);
        when(distributedSchedulerLock.runOncePerLease(eq("queue-admission-tick"), any(Duration.class), any(Runnable.class)))
                .thenAnswer(invocation -> {
                    invocation.<Runnable>getArgument(2).run();
                    return true;
                });
        QueueScheduler scheduler = new QueueScheduler(queueService, queueAdmissionProperties, distributedSchedulerLock);

        scheduler.processQueue();

        verify(queueService).allowEntry(3);
    }

    @Test
    void processQueueSkipsWhenDistributedLockIsHeld() {
        QueueService queueService = mock(QueueService.class);
        QueueAdmissionProperties queueAdmissionProperties = mock(QueueAdmissionProperties.class);
        DistributedSchedulerLock distributedSchedulerLock = mock(DistributedSchedulerLock.class);
        when(distributedSchedulerLock.runOncePerLease(eq("queue-admission-tick"), any(Duration.class), any(Runnable.class)))
                .thenReturn(false);
        QueueScheduler scheduler = new QueueScheduler(queueService, queueAdmissionProperties, distributedSchedulerLock);

        scheduler.processQueue();

        verify(queueService, never()).allowEntry(anyInt());
    }
}
