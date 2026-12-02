package community.common.support;

import community.member.entity.Member;

import java.util.Collection;

/**
 * 관리자(ADMIN/MASTER) 권한 판별 공통 유틸리티.
 */
public final class AdminAuthorityUtils {
    private AdminAuthorityUtils() {
    }

    public static boolean isAdminOrMaster(Member member) {
        return member != null && isAdminOrMaster(member.getRoles());
    }

    public static boolean isAdminOrMaster(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        for (String role : roles) {
            if ("ROLE_ADMIN".equals(role)
                    || "ADMIN".equals(role)
                    || "ROLE_MASTER".equals(role)
                    || "MASTER".equals(role)) {
                return true;
            }
        }
        return false;
    }
}
