package community;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.TimeZone;

@SpringBootApplication
@EnableJpaAuditing
public class CommunityApplication {

	static final String AWS_EC2_METADATA_DISABLED_PROPERTY = "com.amazonaws.sdk.disableEc2Metadata";

	public static void main(String[] args) {
		// 서버/JPA 감사시간 기준을 KST로 고정해 DB 반영 시간 drift를 방지한다. (Server-side timezone lock)
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
		disableAwsEc2MetadataProbe();
		SpringApplication.run(CommunityApplication.class, args);
	}

	static void disableAwsEc2MetadataProbe() {
		// Docker/MinIO 환경은 EC2 metadata를 사용하지 않으므로 AWS SDK의 시작 시점 probe를 기본 차단한다.
		System.setProperty(
				AWS_EC2_METADATA_DISABLED_PROPERTY,
				System.getProperty(AWS_EC2_METADATA_DISABLED_PROPERTY, "true")
		);
	}

}
