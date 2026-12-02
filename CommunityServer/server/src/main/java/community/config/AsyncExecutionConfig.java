package community.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncExecutionConfig {

    @Bean(name = "streamingTaskExecutor")
    public Executor streamingTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // Large video transcoding should stay serialized first to protect API responsiveness.
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        // 최대 8개 일괄 업로드가 진행 중 인코딩과 겹쳐도 TaskRejectedException으로 PROCESSING 고착이 생기지 않도록 큐 여유를 확보한다.
        executor.setQueueCapacity(32);
        executor.setThreadNamePrefix("streaming-transcode-");
        executor.initialize();
        return executor;
    }

    @Bean(name = "chatAiReplyExecutor")
    public Executor chatAiReplyExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(64);
        executor.setThreadNamePrefix("chat-ai-reply-");
        executor.initialize();
        return executor;
    }
}
