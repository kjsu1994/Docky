package community.admin.banner.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AdminBannerSchemaIndexTest {

    @Test
    void adminBannerReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        assertIndex(
                "idx_admin_banner_admin_read",
                "placement, banner_type, active_yn, priority, createdAt, banner_id"
        );
        assertIndex(
                "idx_admin_banner_public_read",
                "active_yn, placement, target_audience, priority, createdAt, banner_id"
        );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_ADMIN_BANNER_ADMIN_READ")
                .containsIgnoringCase("ON ADMIN_BANNER_TB (placement, banner_type, active_yn, priority, created_at, banner_id)")
                .containsIgnoringCase("IDX_ADMIN_BANNER_PUBLIC_READ")
                .containsIgnoringCase("ON ADMIN_BANNER_TB (active_yn, placement, target_audience, priority, created_at, banner_id)");
    }

    @Test
    void adminBannerQueriesUseStableBannerIdTieBreaker() throws Exception {
        String repositorySource = Files.readString(Path.of("src/main/java/community/admin/banner/repository/AdminBannerRepository.java"));

        assertThat(repositorySource)
                .contains("ORDER BY b.priority DESC, b.createdAt DESC, b.bannerId DESC");
    }

    private static void assertIndex(String name, String columnList) {
        Table table = AdminBanner.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name)).contains(name);
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList)).contains(columnList);
    }
}

