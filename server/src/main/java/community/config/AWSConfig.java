package community.config;

import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.client.builder.AwsClientBuilder;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AWSConfig {
    /**
     * AWS 연동관련 설정
     */
    @Value("${cloud.aws.s3.credentials.access-key}")
    private String iamAccessKey; // IAM Access Key
    @Value("${cloud.aws.s3.credentials.secret-key}")
    private String iamSecretKey; // IAM Secret Key
    private String region = "us-east-1"; // minio 기본 region

    @Bean
    public AmazonS3Client amazonS3Client() {
        BasicAWSCredentials basicAWSCredentials = new BasicAWSCredentials(iamAccessKey, iamSecretKey);
        return (AmazonS3Client) AmazonS3ClientBuilder.standard()
                .withEndpointConfiguration(
//                        new AwsClientBuilder.EndpointConfiguration("http://localhost:9000", region) // 엔드포인트 직접설정
                        new AwsClientBuilder.EndpointConfiguration("http://host.docker.internal:9000", region) //컨테이너 내부 minio 호출시
                )
                .withCredentials(new AWSStaticCredentialsProvider(basicAWSCredentials))
                .withPathStyleAccessEnabled(true) // MinIO 필수 옵션
                .build();
    }
}
