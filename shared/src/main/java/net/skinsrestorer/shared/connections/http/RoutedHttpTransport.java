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

import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.DefaultHttpClientConnectionOperator;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.io.CloseMode;
import org.apache.hc.core5.pool.PoolConcurrencyPolicy;
import org.apache.hc.core5.pool.PoolReusePolicy;
import org.apache.hc.core5.ssl.SSLContexts;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.Proxy;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class RoutedHttpTransport implements AutoCloseable {
    private static final String ROUTE = "skinsrestorer.outbound-route";
    private final CloseableHttpClient client;

    RoutedHttpTransport() {
        this(SSLContexts.createSystemDefault());
    }

    RoutedHttpTransport(SSLContext sslContext) {
        var tls = new DefaultClientTlsStrategy(sslContext);
        // The route already selects the first hop. A plain Socket() could still pick up JVM-wide SOCKS settings.
        var operator = new DefaultHttpClientConnectionOperator(ignored -> new Socket(Proxy.NO_PROXY), null, null,
                scheme -> "https".equalsIgnoreCase(scheme) ? tls : null);
        var pool = new PoolingHttpClientConnectionManager(operator, PoolConcurrencyPolicy.STRICT, PoolReusePolicy.LIFO,
                TimeValue.NEG_ONE_MILLISECOND, null);
        client = HttpClients.custom()
                .setConnectionManager(pool)
                .setRoutePlanner((host, context) -> ((OutboundRoute) context.getAttribute(ROUTE)).to(host))
                .disableAutomaticRetries() // The skin APIs already implement their own retry and backoff policies.
                .disableCookieManagement()
                .build();
    }

    @SuppressWarnings("deprecation") // ConnectionConfig is pool/route-wide, but each API call has its own timeout.
    HttpResponse execute(URI uri, HttpClient.HttpMethod method, Map<String, String> headers, byte[] body,
                         int timeoutMs, OutboundRoute route) throws IOException {
        var context = HttpClientContext.create();
        context.setAttribute(ROUTE, route);
        var request = new HttpUriRequestBase(method.name(), uri);
        var timeout = Timeout.ofMilliseconds(timeoutMs);
        request.setConfig(RequestConfig.custom()
                .setConnectionRequestTimeout(timeout).setConnectTimeout(timeout).setResponseTimeout(timeout)
                .setRedirectsEnabled(body == null) // Never replay a skin submission or its API key on a redirect.
                .build());
        headers.forEach(request::setHeader);
        if (body != null) {
            request.setEntity(new ByteArrayEntity(body, null));
        }
        return client.execute(request, context, RoutedHttpTransport::readResponse);
    }

    private static HttpResponse readResponse(ClassicHttpResponse response) throws IOException {
        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Header header : response.getHeaders()) {
            headers.computeIfAbsent(header.getName(), ignored -> new ArrayList<>()).add(header.getValue());
        }
        String body = response.getEntity() == null ? ""
                : new String(EntityUtils.toByteArray(response.getEntity()), StandardCharsets.UTF_8);
        return new HttpResponse(response.getCode(), body, headers);
    }

    @Override
    public void close() {
        client.close(CloseMode.IMMEDIATE);
    }
}
