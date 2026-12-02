package community.common.web;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

@Component
public class ClientIpResolver {
    private static final int MAX_CLIENT_IP_TOKEN_LENGTH = 80;
    private static final List<String> PROXY_IP_HEADERS = Arrays.asList(
            "CF-Connecting-IP",
            "X-Forwarded-For",
            "X-Real-IP",
            "Forwarded"
    );

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }

        for (String headerName : PROXY_IP_HEADERS) {
            String clientIp = resolveFromHeader(headerName, request.getHeader(headerName));
            if (StringUtils.hasText(clientIp)) {
                return clientIp;
            }
        }

        String remoteAddr = normalizeIpToken(request.getRemoteAddr());
        return StringUtils.hasText(remoteAddr) ? remoteAddr : "unknown";
    }

    private String resolveFromHeader(String headerName, String headerValue) {
        if (!StringUtils.hasText(headerValue)) {
            return null;
        }

        for (String rawToken : headerValue.split(",")) {
            String token = "Forwarded".equalsIgnoreCase(headerName)
                    ? extractForwardedFor(rawToken)
                    : rawToken;
            String normalized = normalizeIpToken(token);
            if (StringUtils.hasText(normalized)) {
                return normalized;
            }
        }
        return null;
    }

    private String extractForwardedFor(String forwardedToken) {
        if (!StringUtils.hasText(forwardedToken)) {
            return null;
        }

        for (String part : forwardedToken.split(";")) {
            String trimmed = part.trim();
            if (trimmed.regionMatches(true, 0, "for=", 0, 4)) {
                return trimmed.substring(4);
            }
        }
        return null;
    }

    private String normalizeIpToken(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }

        String token = removeControlCharacters(value.trim().replace("\"", ""));
        if (!StringUtils.hasText(token) || "unknown".equalsIgnoreCase(token)) {
            return null;
        }

        if (token.startsWith("[") && token.contains("]")) {
            return normalizeIpLiteral(token.substring(1, token.indexOf(']')));
        }

        int lastColon = token.lastIndexOf(':');
        if (lastColon > 0 && token.indexOf(':') == lastColon && isNumeric(token.substring(lastColon + 1))) {
            return normalizeIpLiteral(token.substring(0, lastColon));
        }

        return normalizeIpLiteral(token);
    }

    private String normalizeIpLiteral(String value) {
        String limited = limitTokenLength(value);
        return isIpLiteral(limited) ? limited : null;
    }

    private boolean isIpLiteral(String value) {
        return isIpv4Literal(value) || isIpv6Literal(value);
    }

    private boolean isIpv4Literal(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (!isNumeric(part)) {
                return false;
            }
            try {
                int octet = Integer.parseInt(part);
                if (octet < 0 || octet > 255) {
                    return false;
                }
            } catch (NumberFormatException ex) {
                return false;
            }
        }
        return true;
    }

    private boolean isIpv6Literal(String value) {
        if (!StringUtils.hasText(value) || !value.contains(":")) {
            return false;
        }
        String address = value;
        int zoneIndex = address.indexOf('%');
        if (zoneIndex >= 0) {
            address = address.substring(0, zoneIndex);
        }
        if (!address.matches("[0-9A-Fa-f:.]+")) {
            return false;
        }
        try {
            return InetAddress.getByName(address) instanceof Inet6Address;
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    private String removeControlCharacters(String value) {
        StringBuilder sanitized = null;
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (Character.isISOControl(current)) {
                if (sanitized == null) {
                    sanitized = new StringBuilder(value.length());
                    sanitized.append(value, 0, i);
                }
                continue;
            }
            if (sanitized != null) {
                sanitized.append(current);
            }
        }
        return sanitized == null ? value : sanitized.toString();
    }

    private String limitTokenLength(String value) {
        if (value.length() <= MAX_CLIENT_IP_TOKEN_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_CLIENT_IP_TOKEN_LENGTH);
    }

    private boolean isNumeric(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
