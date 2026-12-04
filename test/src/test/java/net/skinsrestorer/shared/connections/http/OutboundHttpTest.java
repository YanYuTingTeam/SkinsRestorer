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
import ch.jalu.configme.SettingsManagerBuilder;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import net.skinsrestorer.shared.config.APIConfig;
import net.skinsrestorer.shared.config.AdvancedConfig;
import net.skinsrestorer.shared.config.DatabaseConfig;
import net.skinsrestorer.shared.connections.DumpService;
import net.skinsrestorer.shared.info.Platform;
import net.skinsrestorer.shared.log.SRLogger;
import net.skinsrestorer.shared.plugin.SRPlatformAdapter;
import net.skinsrestorer.shared.plugin.SRPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static net.skinsrestorer.shared.connections.http.HttpClient.HttpType.JSON;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboundHttpTest {
    private static SSLContext tls;
    private SettingsManager settings;
    private Path config;
    private HttpClient http;
    private HttpsServer origin;
    private final List<String> peers = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void testCertificate(@TempDir Path dir) throws Exception {
        // Ephemeral test CA/key, trusted only by these test clients. Never change the process-wide TLS defaults.
        Path store = dir.resolve("loopback.p12");
        var keytool = Path.of(System.getProperty("java.home"), "bin", "keytool");
        var process = new ProcessBuilder(keytool.toString(), "-genkeypair", "-alias", "loopback", "-dname", "CN=local",
                "-ext", "SAN=ip:127.0.0.1,dns:skin.invalid", "-validity", "2", "-keyalg", "EC", "-storetype", "PKCS12",
                "-keystore", store.toString(), "-storepass", "test-store", "-noprompt").redirectErrorStream(true).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("Timed out creating the local test certificate");
        }
        assertEquals(0, process.exitValue(), new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        char[] password = "test-store".toCharArray();
        KeyStore ks = KeyStore.getInstance(store.toFile(), password);
        var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(ks, password);
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(ks);
        tls = SSLContext.getInstance("TLS");
        tls.init(keys.getKeyManagers(), trust.getTrustManagers(), null);
    }

    @BeforeEach
    void setup(@TempDir Path dir) throws Exception {
        config = dir.resolve("config.yml");
        settings = SettingsManagerBuilder.withYamlFile(config).configurationData(APIConfig.class,
                        AdvancedConfig.class, DatabaseConfig.class)
                .create();
        http = new HttpClient(mock(SRLogger.class), settings, new RoutedHttpTransport(tls));
        origin = HttpsServer.create(new InetSocketAddress(loopback(), 0), 0);
        origin.setHttpsConfigurator(new HttpsConfigurator(tls));
        origin.createContext("/", exchange -> {
            try (exchange) {
                peers.add(exchange.getRemoteAddress().getAddress().getHostAddress());
                if ("/redirect".equals(exchange.getRequestURI().getPath())) {
                    exchange.getResponseHeaders().set("Location", "http://127.0.0.1:1/plain");
                    exchange.sendResponseHeaders(302, -1);
                    return;
                }
                byte[] body = exchange.getRequestBody().readAllBytes();
                exchange.getResponseHeaders().add("Retry-After", "3");
                exchange.getResponseHeaders().add("X-Method", exchange.getRequestMethod());
                exchange.getResponseHeaders().add("X-Agent", exchange.getRequestHeaders().getFirst("User-Agent"));
                exchange.sendResponseHeaders(429, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        origin.start();
    }

    @AfterEach
    void close() {
        http.close();
        origin.stop(0);
    }

    private static InetAddress loopback() throws IOException {
        return InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
    }

    private URI origin(String path) {
        return URI.create("https://127.0.0.1:" + origin.getAddress().getPort() + path);
    }

    private HttpResponse get(URI uri) throws IOException {
        return http.execute(uri, null, JSON, "sr-test", HttpClient.HttpMethod.GET, Map.of(), 4_000);
    }

    @Test
    void directBindsSourceAndReloadDoesNotReuseAnOldRoute() throws Exception {
        assertFalse(settings.getProperty(APIConfig.OUTBOUND_ENABLED));
        settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "127.0.0.2");
        var body = new HttpClient.RequestBody("{\"skin\":\"你好\"}", JSON);
        var response = http.execute(origin("/skin"), body, JSON, "MineSkin-test", HttpClient.HttpMethod.POST,
                Map.of(), 4_000);
        assertEquals(429, response.statusCode());
        assertEquals(body.body(), response.body());
        assertEquals(List.of("3"), response.headers().get("retry-after"));
        assertEquals(List.of("POST"), response.headers().get("X-Method"));
        assertEquals(List.of("MineSkin-test"), response.headers().get("X-Agent"));
        Files.writeString(config, "api:\n  outbound:\n    enabled: true\n    bindIp: '127.0.0.1'\n");
        settings.reload();
        get(origin("/skin"));
        assertEquals(List.of("127.0.0.2", "127.0.0.1"), peers);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "127.0.0.2"})
    void httpsUsesConnectProxyWithOrWithoutSourceBinding(String bindIp) throws Exception {
        try (var proxy = new ServerSocket(0, 1, loopback())) {
            proxy.setSoTimeout(6_000);
            settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
            settings.setProperty(APIConfig.OUTBOUND_BIND_IP, bindIp);
            settings.setProperty(APIConfig.OUTBOUND_PROXY_ENABLED, true);
            settings.setProperty(APIConfig.OUTBOUND_PROXY_PORT, proxy.getLocalPort());
            var peer = new FutureTask<>(() -> answerTunnel(proxy));
            Thread responder = new Thread(peer, "test-connect-proxy");
            responder.setDaemon(true);
            responder.start();
            var response = http.execute(URI.create("https://skin.invalid/profile"), null, JSON, "sr-test",
                    HttpClient.HttpMethod.GET, Map.of("Authorization", "Bearer test-only"), 4_000);
            assertEquals(200, response.statusCode());
            assertEquals("ok", response.body());
            assertEquals(bindIp.isEmpty() ? "127.0.0.1" : bindIp, peer.get(6, TimeUnit.SECONDS));
        }
    }

    // Serve the HTTPS response inside the tunnel; this fixture never forwards traffic outside loopback.
    private static String answerTunnel(ServerSocket proxy) throws IOException {
        try (Socket socket = proxy.accept()) {
            socket.setSoTimeout(5_000);
            var connect = readHeaders(socket);
            assertEquals("CONNECT skin.invalid:443 HTTP/1.1", connect.get(0));
            assertFalse(connect.stream().anyMatch(h -> h.contains("test-only")));
            socket.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            try (var https = (SSLSocket) tls.getSocketFactory().createSocket(socket, "skin.invalid", 443, false)) {
                https.setUseClientMode(false);
                var request = readHeaders(https);
                assertEquals("GET /profile HTTP/1.1", request.get(0));
                assertTrue(request.stream().anyMatch("Authorization: Bearer test-only"::equalsIgnoreCase));
                https.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                        .getBytes(StandardCharsets.US_ASCII));
            }
            return socket.getInetAddress().getHostAddress();
        }
    }

    private static List<String> readHeaders(Socket socket) throws IOException {
        var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
        List<String> headers = new ArrayList<>();
        for (String line; (line = in.readLine()) != null && !line.isEmpty();) {
            headers.add(line);
        }
        return headers;
    }

    @Test
    void unavailableProxyDoesNotFallBackToDirect() throws Exception {
        int closedPort;
        try (var reservation = new ServerSocket(0, 1, loopback())) {
            closedPort = reservation.getLocalPort();
        }
        settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
        settings.setProperty(APIConfig.OUTBOUND_PROXY_ENABLED, true);
        settings.setProperty(APIConfig.OUTBOUND_PROXY_PORT, closedPort);
        assertThrows(IOException.class, () -> get(origin("/skin")));
        assertTrue(peers.isEmpty());
    }

    @Test
    void badConfigurationFailsClosedAndNoConnectionsWins() {
        settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "localhost");
        assertTrue(assertThrows(IOException.class, () -> get(origin("/"))).getMessage().contains("bindIp"));
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "0.0.0.0");
        assertTrue(assertThrows(IOException.class, () -> get(origin("/"))).getMessage().contains("wildcard"));
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "");
        settings.setProperty(APIConfig.OUTBOUND_PROXY_ENABLED, true);
        settings.setProperty(APIConfig.OUTBOUND_PROXY_PORT, 65536);
        assertTrue(assertThrows(IOException.class, () -> get(origin("/"))).getMessage().contains("proxy.port"));
        settings.setProperty(APIConfig.OUTBOUND_PROXY_IP, "http://127.0.0.1:8080");
        assertTrue(assertThrows(IOException.class, () -> get(origin("/"))).getMessage().contains("proxy.ip"));
        settings.setProperty(AdvancedConfig.NO_CONNECTIONS, true);
        assertEquals("Connections are disabled.", assertThrows(IOException.class, () -> get(origin("/"))).getMessage());
        assertTrue(peers.isEmpty());
    }

    @Test
    void unavailableSourceAddressDoesNotFallBackToOsSelection() {
        settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "192.0.2.123"); // TEST-NET-1, not a loopback source.
        assertThrows(IOException.class, () -> get(origin("/skin")));
        assertTrue(peers.isEmpty());
    }

    @Test
    void dumpDoesNotUploadRouteSettings() throws Exception {
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "192.0.2.123");
        settings.setProperty(APIConfig.OUTBOUND_PROXY_IP, "198.51.100.11");
        var api = mock(HttpClient.class);
        var adapter = mock(SRPlatformAdapter.class);
        when(adapter.getPlatform()).thenReturn(Platform.BUNGEE_CORD);
        var sent = ArgumentCaptor.forClass(HttpClient.RequestBody.class);
        when(api.execute(any(), sent.capture(), any(), any(), any(), any(), anyInt()))
                .thenReturn(new HttpResponse(201, "{\"key\":\"test\"}", Map.of()));
        new DumpService(mock(SRLogger.class), mock(SRPlugin.class), adapter, api, settings).dump();
        String json = sent.getValue().body();
        assertTrue(json.contains("mojangBatchWindowSeconds"));
        assertFalse(json.contains("\"outbound\""));
        assertFalse(json.contains("192.0.2.123"));
        assertFalse(json.contains("198.51.100.11"));
    }

    @Test
    void defaultAndUpdateChecksKeepSystemTransport() {
        settings.setProperty(APIConfig.OUTBOUND_BIND_IP, "not an IP");
        // Only our custom transport trusts the local test certificate, not the JVM transport.
        assertThrows(SSLException.class, () -> get(origin("/")));
        settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
        assertThrows(SSLException.class, () -> http.getWithSystemRoute(origin("/"), "sr-test", 4_000));
        assertTrue(peers.isEmpty());
    }

    @Test
    void doesNotDowngradeHttpsOrTrustAnUnknownCertificate() {
        settings.setProperty(APIConfig.OUTBOUND_ENABLED, true);
        assertTrue(assertThrows(IOException.class, () -> get(origin("/redirect"))).getMessage().contains("HTTPS"));
        try (var normalTrust = new HttpClient(mock(SRLogger.class), settings)) {
            assertThrows(SSLException.class, () -> normalTrust.execute(origin("/"), null, JSON, "sr-test",
                    HttpClient.HttpMethod.GET, Map.of(), 4_000));
        }
        assertEquals(List.of("127.0.0.1"), peers);
    }
}
