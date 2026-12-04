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
import net.skinsrestorer.shared.config.APIConfig;
import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.impl.DefaultSchemePortResolver;
import org.apache.hc.client5.http.routing.RoutingSupport;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.ProtocolException;
import org.apache.hc.core5.net.InetAddressUtils;

import java.io.IOException;
import java.net.InetAddress;

/** Immutable for one request (including redirects), not for the lifetime of a command or connection pool. */
record OutboundRoute(InetAddress source, HttpHost proxy) {
    static OutboundRoute configured(SettingsManager settings) throws IOException {
        if (!settings.getProperty(APIConfig.OUTBOUND_ENABLED)) {
            return null; // Leave the historical JVM transport untouched unless routing was explicitly enabled.
        }
        String bindIp = settings.getProperty(APIConfig.OUTBOUND_BIND_IP).trim();
        InetAddress source = bindIp.isEmpty() ? null : literalIp(bindIp, APIConfig.OUTBOUND_BIND_IP.getPath());
        if (!settings.getProperty(APIConfig.OUTBOUND_PROXY_ENABLED)) {
            return new OutboundRoute(source, null);
        }

        String proxyIp = settings.getProperty(APIConfig.OUTBOUND_PROXY_IP).trim();
        InetAddress address = literalIp(proxyIp, APIConfig.OUTBOUND_PROXY_IP.getPath());
        int port = settings.getProperty(APIConfig.OUTBOUND_PROXY_PORT);
        if (port < 1 || port > 65535) {
            throw new IOException(APIConfig.OUTBOUND_PROXY_PORT.getPath() + " must be between 1 and 65535.");
        }
        return new OutboundRoute(source, new HttpHost("http", address, address.getHostAddress(), port));
    }

    private static InetAddress literalIp(String value, String setting) throws IOException {
        if (!InetAddressUtils.isIPv4(value) && !InetAddressUtils.isIPv6(value)) {
            throw new IOException(setting + " must be an IPv4 or IPv6 address without a scheme or port.");
        }
        InetAddress address = InetAddress.getByName(value);
        if (address.isAnyLocalAddress() || address.isMulticastAddress()) {
            throw new IOException(setting + " must be a unicast address, not a wildcard or multicast address.");
        }
        return address;
    }

    HttpRoute to(HttpHost target) throws ProtocolException {
        // The client calls the planner again after redirects. Never downgrade a skin request to plain HTTP.
        if (!"https".equalsIgnoreCase(target.getSchemeName())) {
            throw new ProtocolException("Only HTTPS is supported.");
        }
        HttpHost https = RoutingSupport.normalize(target, DefaultSchemePortResolver.INSTANCE);
        return proxy == null ? new HttpRoute(https, source, true) : new HttpRoute(https, source, proxy, true);
    }
}
