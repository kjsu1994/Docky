package community.config;

import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.client.builder.AwsClientBuilder;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.util.StringUtils;

@Configuration
public class AWSConfig {
    @Value("${cloud.aws.s3.credentials.access-key}")
    private String iamAccessKey;

    @Value("${cloud.aws.s3.credentials.secret-key}")
    private String iamSecretKey;

    @Value("${cloud.aws.region.static:us-east-1}")
    private String region;

    @Value("${cloud.aws.s3.endpoint:http://minio:9000}")
    private String s3Endpoint;

    @Value("${cloud.aws.s3.presigned-public-endpoint:${cloud.aws.s3.endpoint:http://minio:9000}}")
    private String s3PresignedPublicEndpoint;

    @Bean
    @Primary
    public AmazonS3Client amazonS3Client() {
        return buildS3Client(s3Endpoint);
    }

    @Bean(name = "publicPresignS3Client")
    public AmazonS3Client publicPresignS3Client() {
        String endpoint = StringUtils.hasText(s3PresignedPublicEndpoint)
                ? s3PresignedPublicEndpoint
                : s3Endpoint;
        return buildS3Client(endpoint);
    }

    private AmazonS3Client buildS3Client(String endpoint) {
        BasicAWSCredentials basicAWSCredentials = new BasicAWSCredentials(iamAccessKey, iamSecretKey);
        return (AmazonS3Client) AmazonS3ClientBuilder.standard()
                // 환경별 MinIO endpoint를 설정값으로 분리해 docker/local 모두 안전하게 대응한다.
                // Split endpoint by config so docker/local can use the proper MinIO host.
                .withEndpointConfiguration(new AwsClientBuilder.EndpointConfiguration(endpoint, region))
                .withCredentials(new AWSStaticCredentialsProvider(basicAWSCredentials))
                .withPathStyleAccessEnabled(true)
                .build();
    }
}
