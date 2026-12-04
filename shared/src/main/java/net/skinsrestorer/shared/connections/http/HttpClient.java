/*
 * SkinsRestorer
 * Copyright (C) 2026  SkinsRestorer Team
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package net.skinsrestorer.shared.connections.http;

import ch.jalu.configme.SettingsManager;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.skinsrestorer.shared.config.AdvancedConfig;
import net.skinsrestorer.shared.log.SRLogger;

import javax.inject.Inject;
import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class HttpClient implements AutoCloseable {
    private final SRLogger logger;
    private final SettingsManager settings;
    private final RoutedHttpTransport routed;

    @Inject
    public HttpClient(SRLogger logger, SettingsManager settings) {
        this(logger, settings, new RoutedHttpTransport());
    }

    public static void validateOutboundSettings(SettingsManager settings) throws IOException {
        OutboundRoute.configured(settings);
    }

    private InputStream extractInputStream(HttpsURLConnection connection) throws IOException {
        InputStream is;
        IOException suppressedException = null;
        try {
            is = connection.getInputStream();
        } catch (IOException e) {
            suppressedException = e;
            logger.debug("Failed to get input stream, falling back to error stream.", e);
            is = connection.getErrorStream();
        }

        if (is == null) {
            IOException ioException = new IOException("Both input stream and error stream are null.");
            if (suppressedException != null) {
                ioException.addSuppressed(suppressedException);
            }

            throw ioException;
        }

        return is;
    }

    private HttpResponse parseResponse(HttpsURLConnection connection) throws IOException {
        try (InputStream is = extractInputStream(connection)) {
            return new HttpResponse(
                    connection.getResponseCode(),
                    new String(is.readAllBytes(), StandardCharsets.UTF_8),
                    connection.getHeaderFields()
            );
        }
    }

    public HttpResponse execute(URI uri, RequestBody requestBody, HttpType accepts,
                                String userAgent, HttpMethod method,
                                Map<String, String> headers, int timeout) throws IOException {
        return send(uri, requestBody, accepts, userAgent, method, headers, timeout, true);
    }

    /** Update checks are not player/API requests; preserve the JVM's existing route. */
    public HttpResponse getWithSystemRoute(URI uri, String userAgent, int timeout) throws IOException {
        return send(uri, null, HttpType.JSON, userAgent, HttpMethod.GET, Map.of(), timeout, false);
    }

    private HttpResponse send(URI uri, RequestBody requestBody, HttpType accepts, String userAgent,
                              HttpMethod method, Map<String, String> headers, int timeout, boolean allowCustomRoute)
            throws IOException {
        if (settings.getProperty(AdvancedConfig.NO_CONNECTIONS)) {
            throw new IOException("Connections are disabled.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IOException("Only HTTPS is supported.");
        }

        long start = System.currentTimeMillis();
        logger.debug("Sending %s request to %s".formatted(method, uri));
        Map<String, String> requestHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        requestHeaders.put("Accept", accepts.getContentType());
        requestHeaders.put("User-Agent", userAgent);
        requestHeaders.putAll(headers);
        byte[] body = null;
        if (requestBody != null) {
            requestHeaders.put("Content-Type", requestBody.type().getContentType());
            body = requestBody.body().getBytes(StandardCharsets.UTF_8);
        }

        OutboundRoute route = allowCustomRoute ? OutboundRoute.configured(settings) : null;
        HttpResponse response = route == null ? executeDefault(uri.toURL(), method, requestHeaders, body, timeout)
                : routed.execute(uri, method, requestHeaders, body, timeout, route);

        logger.debug("Response body: %s".formatted(response.body().replace("\n", "").replace("\r", "")));
        logger.debug("Response code: %d".formatted(response.statusCode()));
        logger.debug("Request took %dms.".formatted(System.currentTimeMillis() - start));
        return response;
    }

    private HttpResponse executeDefault(URL url, HttpMethod method, Map<String, String> headers,
                                        byte[] body, int timeout) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setRequestMethod(method.name());
        connection.setConnectTimeout(timeout);
        connection.setReadTimeout(timeout);
        connection.setUseCaches(false);
        headers.forEach(connection::setRequestProperty);
        if (body != null) {
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
        }
        connection.connect();
        return parseResponse(connection);
    }

    @Override
    public void close() {
        routed.close();
    }

    public enum HttpMethod {
        GET,
        POST,
        PUT,
        DELETE
    }

    @Getter
    @RequiredArgsConstructor
    public enum HttpType {
        JSON("application/json");

        private final String contentType;
    }

    public record RequestBody(String body, HttpType type) {
    }
}
