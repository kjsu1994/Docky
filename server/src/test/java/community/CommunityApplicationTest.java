package community;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommunityApplicationTest {

    @Test
    void disablesAwsEc2MetadataProbeByDefault() {
        String previous = System.getProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY);
        try {
            System.clearProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY);

            CommunityApplication.disableAwsEc2MetadataProbe();

            assertThat(System.getProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY)).isEqualTo("true");
        } finally {
            restoreAwsMetadataProperty(previous);
        }
    }

    @Test
    void preservesExplicitAwsEc2MetadataProbeSetting() {
        String previous = System.getProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY);
        try {
            System.setProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY, "false");

            CommunityApplication.disableAwsEc2MetadataProbe();

            assertThat(System.getProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY)).isEqualTo("false");
        } finally {
            restoreAwsMetadataProperty(previous);
        }
    }

    private void restoreAwsMetadataProperty(String previous) {
        if (previous == null) {
            System.clearProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY);
            return;
        }
        System.setProperty(CommunityApplication.AWS_EC2_METADATA_DISABLED_PROPERTY, previous);
    }
}
