package community.invest.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "invest")
public class InvestProperties {

    private final Dart dart = new Dart();
    private final Us us = new Us();
    private final Kis kis = new Kis();

    @Getter
    @Setter
    public static class Dart {
        private String apiKey;
        private String baseUrl = "https://opendart.fss.or.kr/api";
    }

    @Getter
    @Setter
    public static class Us {
        private final Sec sec = new Sec();
    }

    @Getter
    @Setter
    public static class Sec {
        private String dataBaseUrl = "https://data.sec.gov";
        private String tickersUrl = "https://www.sec.gov/files/company_tickers.json";
        private String userAgent = "CommunityServer contact@docky.co.kr";
    }

    @Getter
    @Setter
    public static class Kis {
        private boolean enabled;
        private boolean mock;
        private String appKey;
        private String appSecret;
        private String baseUrl = "https://openapi.koreainvestment.com:9443";
        private String mockBaseUrl = "https://openapivts.koreainvestment.com:29443";
    }
}
