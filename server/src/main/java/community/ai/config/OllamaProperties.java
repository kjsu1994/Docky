package community.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "ollama")
public class OllamaProperties {

    private boolean enabled;
    private String baseUrl = "http://localhost:11434";
    private String chatCompletionsPath = "/v1/chat/completions";
    private String apiKey = "";
    private String chatModel = "ornith:9b-q4_K_M";
    private String visionModel = "ornith-1.5:9b";
    private boolean imageEnabled = true;
    private String imageProvider = "openai";
    private String imageBaseUrl = "http://host.docker.internal:7865";
    private String imageModel = "sdxl-turbo";
    private String reasoningEffort = "";
    private int maxRetries = 2;
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 120000;
    private long maxImageBytes = 5242880L; // 5MB per image
    private int maxImagesPerRequest = 4;
}
