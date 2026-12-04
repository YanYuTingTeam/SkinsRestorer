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
package net.skinsrestorer.shared.listeners;

import lombok.RequiredArgsConstructor;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload.AddFavouritePayload;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload.ClearSkinPayload;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload.OpenPagePayload;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload.RemoveFavouritePayload;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload.SetSkinPayload;
import net.skinsrestorer.shared.commands.library.SRCommandManager;
import net.skinsrestorer.shared.gui.SharedGUI;
import net.skinsrestorer.shared.log.SRLogger;
import net.skinsrestorer.shared.plugin.SRPlatformAdapter;
import net.skinsrestorer.shared.storage.GUIStorage;
import net.skinsrestorer.shared.storage.PlayerStorageImpl;
import net.skinsrestorer.shared.storage.model.player.FavouriteData;
import net.skinsrestorer.shared.subjects.SRPlayer;
import net.skinsrestorer.shared.utils.SRHelpers;

import javax.inject.Inject;
import java.util.List;

@RequiredArgsConstructor(onConstructor_ = @Inject)
public class GUIActionListener {
    private final SRLogger logger;
    private final SRPlatformAdapter adapter;
    private final GUIStorage guiStorage;
    private final SharedGUI sharedGUI;
    private final SRCommandManager commandManager;
    private final PlayerStorageImpl playerStorage;

    public void handle(SRPlayer player, List<GUIActionChannelPayload> actionChannelPayload) {
        for (GUIActionChannelPayload payload : actionChannelPayload) {
            var actionPayload = payload.payload();
            if (actionPayload instanceof OpenPagePayload open) {
                var page = guiStorage.getGUIPage(player, open.page(), open.type());
                adapter.openGUI(player, sharedGUI.createGUIPage(player, page));
            } else if (actionPayload instanceof ClearSkinPayload) {
                commandManager.execute(player, "skin clear");
            } else if (actionPayload instanceof SetSkinPayload set) {
                commandManager.execute(player, "skin set \"%s\"".formatted(set.skinIdentifier().getIdentifier()));
            } else if (actionPayload instanceof AddFavouritePayload add) {
                var favourite = FavouriteData.of(SRHelpers.getEpochSecond(), add.skinIdentifier());
                playerStorage.addFavourite(player.getUniqueId(), favourite);
            } else if (actionPayload instanceof RemoveFavouritePayload remove) {
                playerStorage.removeFavourite(player.getUniqueId(), remove.skinIdentifier());
            } else {
                logger.warning("Received an unknown GUI action from the server. Check backend protocol compatibility.");
            }
        }
    }
}
