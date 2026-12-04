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
package net.skinsrestorer.shared.config;

import ch.jalu.configme.properties.Property;
import ch.jalu.configme.properties.TypeBasedProperty;
import ch.jalu.configme.properties.types.PrimitivePropertyType;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public final class ConfigHelpers {
    public static Property<Integer> newCappedProperty(String path, int defaultValue, int min, int max) {
        return new CappedIntegerProperty(path, defaultValue, min, max);
    }

    public static Property<Locale> newLocaleProperty(String path, Locale defaultValue) {
        return new TypeBasedProperty<>(path, defaultValue, LocaleProperty.instance());
    }

    public static class CappedIntegerProperty extends TypeBasedProperty<Integer> {
        public CappedIntegerProperty(@NotNull String path, @NotNull Integer defaultValue, Integer min, Integer max) {
            super(path, defaultValue, new PrimitivePropertyType<>(object -> object instanceof Number num
                    ? clamp(num.intValue(), min, max) : null));
        }

        private static int clamp(int value, int min, int max) {
            if (min > max) {
                throw new IllegalArgumentException("min must not exceed max");
            }
            return Math.max(min, Math.min(max, value));
        }
    }

    private ConfigHelpers() {
    }
}
