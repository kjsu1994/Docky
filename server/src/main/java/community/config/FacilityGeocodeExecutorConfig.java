package community.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 시설 4종(주차장·화장실·도서관·대피소) 지오코드 백필 전용 단일 스레드 실행기 통합 설정.
 */
@Configuration
public class FacilityGeocodeExecutorConfig {

    @Bean(name = "parkingGeocodeExecutor")
    public Executor parkingGeocodeExecutor() {
        return createSingleThreadExecutor("parking-geocode-");
    }

    @Bean(name = "restroomGeocodeExecutor")
    public Executor restroomGeocodeExecutor() {
        return createSingleThreadExecutor("restroom-geocode-");
    }

    @Bean(name = "libraryGeocodeExecutor")
    public Executor libraryGeocodeExecutor() {
        return createSingleThreadExecutor("library-geocode-");
    }

    @Bean(name = "bunkerGeocodeExecutor")
    public Executor bunkerGeocodeExecutor() {
        return createSingleThreadExecutor("bunker-geocode-");
    }

    private Executor createSingleThreadExecutor(String threadNamePrefix) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.setThreadNamePrefix(threadNamePrefix);
        executor.initialize();
        return executor;
    }
}
