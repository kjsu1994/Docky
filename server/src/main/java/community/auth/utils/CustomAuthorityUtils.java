package community.auth.utils;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
@Component
public class CustomAuthorityUtils {

    @Value("${mail.address.master:${mail.address.admin:}}")
    private String masterEmails;

    private final List<String> MASTER_ROLES_STRING = List.of("ROLE_MASTER", "ROLE_USER");

    private final List<String> USER_ROLES_STRING = List.of("ROLE_USER");

    public List<GrantedAuthority> createAuthorities(List<String> roles){
        List<GrantedAuthority> authorities=
                roles.stream()
                        .map(role ->new SimpleGrantedAuthority(role))
                        .collect(Collectors.toList());

        return authorities;
    }

    public List<String> createRoles(String email){
        if (isMasterEmail(email)) {
            return MASTER_ROLES_STRING;
        }
        return USER_ROLES_STRING;
    }

    public boolean isMasterEmail(String email) {
        if (email == null || masterEmails == null || masterEmails.trim().isEmpty()) {
            return false;
        }
        return Arrays.stream(masterEmails.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .anyMatch(value -> value.equalsIgnoreCase(email));
    }
}
