package org.opendatamesh.platform.pp.registry.git.provider;

import jakarta.annotation.PostConstruct;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Validates the Git provider base URL before the caller's credentials are sent to it.
 * <p>
 * The base URL must be a well-formed absolute {@code http}/{@code https} URL without user info.
 * When {@code odm.git-providers.allowed-base-urls} is set (comma-separated list of base URLs or
 * host names), the base URL must also match one of the entries. When the property is empty every
 * well-formed URL is accepted, for backward compatibility.
 */
@Component
public class GitProviderBaseUrlValidator {

    private static final Logger logger = LoggerFactory.getLogger(GitProviderBaseUrlValidator.class);

    private final List<AllowedBaseUrl> allowedBaseUrls;

    public GitProviderBaseUrlValidator(@Value("${odm.git-providers.allowed-base-urls:}") String allowedBaseUrls) {
        this.allowedBaseUrls = parseAllowedBaseUrls(allowedBaseUrls);
    }

    @PostConstruct
    void warnWhenAllowListIsEmpty() {
        if (allowedBaseUrls.isEmpty()) {
            logger.warn("Property 'odm.git-providers.allowed-base-urls' is not set: Git provider requests "
                    + "(and the caller's credentials) are sent to any provider base URL. Configure the list of "
                    + "allowed Git provider base URLs or hosts to restrict them.");
        }
    }

    /**
     * @param baseUrl the provider base URL to validate
     * @throws BadRequestException if the URL is malformed, uses a scheme other than http/https,
     *                             contains user info, or is not in the configured allow-list
     */
    public void validate(String baseUrl) {
        URI uri = parseHttpUrl(baseUrl);
        if (allowedBaseUrls.isEmpty()) {
            return;
        }
        boolean allowed = allowedBaseUrls.stream().anyMatch(entry -> entry.matches(uri));
        if (!allowed) {
            throw new BadRequestException("Git provider base URL is not allowed: " + baseUrl);
        }
    }

    private static URI parseHttpUrl(String baseUrl) {
        URI uri;
        try {
            uri = new URI(baseUrl.trim());
        } catch (URISyntaxException e) {
            throw new BadRequestException("Invalid Git provider base URL: " + baseUrl, e);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new BadRequestException("Git provider base URL must use the http or https scheme: " + baseUrl);
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new BadRequestException("Git provider base URL must contain a host: " + baseUrl);
        }
        if (uri.getRawUserInfo() != null) {
            throw new BadRequestException("Git provider base URL must not contain user info");
        }
        return uri;
    }

    private static List<AllowedBaseUrl> parseAllowedBaseUrls(String property) {
        if (!StringUtils.hasText(property)) {
            return List.of();
        }
        return Arrays.stream(property.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(AllowedBaseUrl::parse)
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * An allow-list entry: either a bare host name (matches any URL on that host) or a base URL
     * (matches same scheme, host and port, and a path equal to or below the entry path).
     */
    private record AllowedBaseUrl(String scheme, String host, int port, String path) {

        static AllowedBaseUrl parse(String entry) {
            if (!entry.contains("://")) {
                return new AllowedBaseUrl(null, entry.toLowerCase(Locale.ROOT), -1, null);
            }
            try {
                URI uri = new URI(entry);
                if (uri.getHost() == null || uri.getScheme() == null) {
                    logger.warn("Ignoring invalid entry in 'odm.git-providers.allowed-base-urls': {}", entry);
                    return null;
                }
                String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
                return new AllowedBaseUrl(scheme, uri.getHost().toLowerCase(Locale.ROOT),
                        effectivePort(scheme, uri.getPort()), trimTrailingSlash(uri.getPath()));
            } catch (URISyntaxException e) {
                logger.warn("Ignoring invalid entry in 'odm.git-providers.allowed-base-urls': {}", entry);
                return null;
            }
        }

        boolean matches(URI candidate) {
            String candidateHost = candidate.getHost().toLowerCase(Locale.ROOT);
            if (!host.equals(candidateHost)) {
                return false;
            }
            if (scheme == null) {
                return true;
            }
            String candidateScheme = candidate.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals(candidateScheme) || port != effectivePort(candidateScheme, candidate.getPort())) {
                return false;
            }
            String candidatePath = trimTrailingSlash(candidate.normalize().getPath());
            return path.isEmpty() || candidatePath.equals(path) || candidatePath.startsWith(path + "/");
        }

        private static int effectivePort(String scheme, int port) {
            if (port != -1) {
                return port;
            }
            return "https".equals(scheme) ? 443 : 80;
        }

        private static String trimTrailingSlash(String path) {
            if (path == null) {
                return "";
            }
            String result = path;
            while (result.endsWith("/")) {
                result = result.substring(0, result.length() - 1);
            }
            return result;
        }
    }
}
