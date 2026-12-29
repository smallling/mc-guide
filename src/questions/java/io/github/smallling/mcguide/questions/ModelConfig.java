package io.github.smallling.mcguide.questions;

import java.net.URI;
import java.util.Map;
import java.util.Set;

/** Credentials are read locally only on demand. They are never persisted, rendered or logged. */
final class ModelConfig {
    final URI endpoint;
    final String model;
    final String key;

    private ModelConfig(URI endpoint, String model, String key) {
        this.endpoint = endpoint;
        this.model = model;
        this.key = key;
    }

    static ModelConfig read(Map<String, String> source) {
        String address = source.getOrDefault("MCGUIDE_AI_ENDPOINT", "").strip();
        String model = source.getOrDefault("MCGUIDE_AI_MODEL", "").strip();
        String key = source.getOrDefault("MCGUIDE_AI_KEY", "").strip();
        if (address.isBlank() || model.isBlank() || model.length() > 150
                || key.chars().anyMatch(c -> c < 33 || c > 126)
                || model.chars().anyMatch(Character::isISOControl)) return null;
        try {
            URI uri = URI.create(address);
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null
                    || uri.getQuery() != null || uri.getPort() > 65535 || uri.getPort() == 0) return null;
            boolean local = Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost());
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    && !(local && "http".equalsIgnoreCase(uri.getScheme()))) return null;
            return new ModelConfig(uri, model, key);
        } catch (IllegalArgumentException ex) { return null; }
    }

    String service() { return endpoint.getRawAuthority() + "  /  " + model; }
}
