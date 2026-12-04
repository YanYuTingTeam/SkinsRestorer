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
package net.skinsrestorer.shared.plugin;

import ch.jalu.injector.Injector;
import net.skinsrestorer.shared.log.SRLogLevel;
import net.skinsrestorer.shared.log.SRLogger;
import net.skinsrestorer.shared.log.SRPlatformLogger;
import net.skinsrestorer.shared.update.UpdateCheckInit;
import net.skinsrestorer.shared.utils.SRHelpers;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

public final class SRBootstrapper {
    public static void startPlugin(
            Consumer<Runnable> shutdownHookConsumer,
            List<PlatformClass<?>> platformRegister,
            SRPlatformLogger isrLogger, boolean loggerColor,
            Class<? extends SRProxyAdapter> adapterClass,
            Path dataFolder,
            Class<? extends SRProxyPlatformInit> initClass) {
        SRPlugin srPlugin = null;
        try {
            Injector injector = SRHelpers.createInjector();

            platformRegister.forEach(pc -> pc.accept(injector));

            injector.register(SRLogger.class, new SRLogger(isrLogger, loggerColor));

            SRProxyAdapter adapter = injector.getSingleton(adapterClass);
            injector.register(SRPlatformAdapter.class, adapter);
            injector.register(SRProxyAdapter.class, adapter);

            srPlugin = new SRPlugin(injector, dataFolder);

            // Allow a platform to call plugin shutdown
            shutdownHookConsumer.accept(srPlugin::shutdown);

            srPlugin.startup(initClass);
        } catch (Throwable t) {
            isrLogger.log(SRLogLevel.SEVERE, "An unexpected error occurred while starting the plugin. Please check the console for more details.", t);

            if (SRPlugin.isUnitTest()) {
                throw new AssertionError(t);
            }
        }

        if (srPlugin != null && !srPlugin.isUpdaterInitialized()) {
            isrLogger.log(SRLogLevel.WARNING, "Updater was not initialized, a error occurred while starting the plugin. Forcing updater to initialize.");
            try {
                srPlugin.initUpdateCheck(UpdateCheckInit.InitCause.ERROR);
            } catch (Throwable t) {
                isrLogger.log(SRLogLevel.SEVERE, "An unexpected error occurred while initializing the updater. Please check the console for more details.", t);
            }
        }
    }

    public record PlatformClass<V>(Class<V> clazz, V value) {
        public void accept(Injector injector) {
            injector.register(clazz, value);
        }
    }

    private SRBootstrapper() {
    }
}
