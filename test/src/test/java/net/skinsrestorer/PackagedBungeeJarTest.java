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
package net.skinsrestorer;

import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class PackagedBungeeJarTest {
    @Test
    void bungeeDistributionRunsOnJava17() throws IOException {
        var file = Path.of(System.getProperty("skinsrestorer.packagedPlugin")).toFile();
        try (JarFile jar = new JarFile(file, true, ZipFile.OPEN_READ, Runtime.Version.parse("17"))) {
            String bootstrap = "net.skinsrestorer.bungee.SRBungeeBootstrap";
            assertTrue(read(jar, "bungee.yml").lines().anyMatch(("main: " + bootstrap)::equals));
            assertEquals(61, classVersion(jar, jar.getJarEntry(bootstrap.replace('.', '/') + ".class")));
            for (String other : List.of("plugin.yml", "paper-plugin.yml", "velocity-plugin.json", "fabric.mod.json",
                    "META-INF/mods.toml", "META-INF/neoforge.mods.toml", "net/md_5/bungee/api/plugin/Plugin.class")) {
                assertNull(jar.getEntry(other), other);
            }
            for (String resource : List.of("skinsrestorer-build-data.properties", "locales/locale.json", "hardcoded_skins.json")) {
                assertNotNull(jar.getEntry(resource), resource);
            }
            String drivers = read(jar, "META-INF/services/java.sql.Driver");
            for (String driver : List.of("net.skinsrestorer.shadow.mariadb.Driver", "net.skinsrestorer.shadow.postgresql.Driver")) {
                assertTrue(drivers.lines().anyMatch(driver::equals), driver);
                assertNotNull(jar.getEntry(driver.replace('.', '/') + ".class"), driver);
            }
            // A multi-release dependency may contain newer variants; check what Java 17 actually sees.
            for (JarEntry entry : jar.versionedStream().filter(e -> e.getName().endsWith(".class")).toList()) {
                assertTrue(classVersion(jar, entry) <= 61, entry::getRealName);
            }
        }
    }

    private static String read(JarFile jar, String name) throws IOException {
        try (var input = jar.getInputStream(jar.getJarEntry(name))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int classVersion(JarFile jar, JarEntry entry) throws IOException {
        try (var input = new DataInputStream(jar.getInputStream(entry))) {
            assertEquals(0xCAFEBABE, input.readInt(), entry::getRealName);
            input.readUnsignedShort(); // minor version
            return input.readUnsignedShort();
        }
    }
}
