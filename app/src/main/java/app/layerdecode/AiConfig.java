package app.layerdecode;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Only settings entered on the private settings screen can construct the destination. */
final class AiConfig {
    enum Protocol {
        CHAT("/chat/completions"), RESPONSES("/responses");
        final String path;
        Protocol(String path) { this.path = path; }
    }

    final Protocol protocol;
    final String base;
    final String endpoint;
    final String model;

    AiConfig(Protocol protocol, String address, String model) {
        this.protocol = protocol;
        this.base = normalize(address);
        this.endpoint = base + protocol.path;
        this.model = model.trim();
        if (this.model.isEmpty() || this.model.length() > 192) throw new IllegalArgumentException("model");
        for (int i = 0; i < this.model.length(); i++) {
            char c = this.model.charAt(i);
            if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) {
                throw new IllegalArgumentException("model");
            }
        }
    }

    // Accept either a base URL or a complete endpoint, including a custom gateway prefix.
    private static String normalize(String address) {
        try {
            String url = address.trim();
            if (url.length() > 1024) throw new IllegalArgumentException("address");
            URI uri = new URI(url).parseServerAuthority();
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || uri.getPort() == 0 || uri.getPort() > 65535
                    || !uri.getRawAuthority().matches("[a-zA-Z0-9.\\[\\]:-]+")
                    || uri.getRawAuthority().endsWith(":")) throw new IllegalArgumentException("address");
            String path = uri.getRawPath();
            if (!path.matches("[a-zA-Z0-9._~/-]*") || path.contains("//")
                    || (path + "/").contains("/./") || (path + "/").contains("/../")) {
                throw new IllegalArgumentException("address");
            }
            if (path.endsWith("/")) path = path.substring(0, path.length() - 1);
            if (path.isEmpty()) path = "/v1";
            for (Protocol p : Protocol.values()) {
                if (path.endsWith(p.path)) {
                    path = path.substring(0, path.length() - p.path.length());
                    break;
                }
            }
            return "https://" + uri.getRawAuthority().toLowerCase(Locale.ROOT) + path;
        } catch (URISyntaxException invalid) {
            throw new IllegalArgumentException("address");
        }
    }

    static boolean validKey(String value) {
        if (value.length() > 4096) return false;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '!' || value.charAt(i) > '~') return false;
        }
        return true;
    }

    boolean sameTarget(AiConfig other) {
        return other != null && endpoint.equals(other.endpoint) && model.equals(other.model);
    }
}
