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
package net.skinsrestorer.codec;

import net.skinsrestorer.shared.codec.SRProxyPluginMessage;
import net.skinsrestorer.shared.codec.SRProxyPluginMessage.GUIActionChannelPayload;
import net.skinsrestorer.shared.commands.library.SRCommandManager;
import net.skinsrestorer.shared.listeners.GUIActionListener;
import net.skinsrestorer.shared.listeners.SRProxyMessageAdapter;
import net.skinsrestorer.shared.listeners.event.SRProxyMessageEvent;
import net.skinsrestorer.shared.log.SRLogger;
import net.skinsrestorer.shared.plugin.SRPlatformAdapter;
import net.skinsrestorer.shared.subjects.SRProxyPlayer;
import net.skinsrestorer.shared.utils.ByteBufWriter;
import net.skinsrestorer.shared.utils.ProxyAckTracker;
import net.skinsrestorer.shared.utils.SRHelpers;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class ProxyMessageDispatchTest {
    private final SRProxyPlayer player = mock(SRProxyPlayer.class);
    private final SRPlatformAdapter platform = mock(SRPlatformAdapter.class);
    private final SRLogger logger = mock(SRLogger.class);
    private final ProxyAckTracker tracker = mock(ProxyAckTracker.class);
    private final SRCommandManager commands = mock(SRCommandManager.class);
    private final GUIActionListener gui = new GUIActionListener(logger, platform, null, null, commands, null);
    private final SRProxyMessageAdapter listener = new SRProxyMessageAdapter(logger, platform, gui, tracker);

    private void receive(SRProxyPluginMessage.ChannelPayload<?> payload) {
        var event = mock(SRProxyMessageEvent.class);
        ByteBufWriter packet = out -> SRProxyPluginMessage.CODEC.write(out, new SRProxyPluginMessage(payload));
        when(event.getData()).thenReturn(packet.toByteArray());
        when(event.getChannel()).thenReturn(SRHelpers.MESSAGE_CHANNEL);
        when(event.isSenderServerConnection()).thenReturn(true);
        when(event.isReceiverProxyPlayer()).thenReturn(true);
        when(event.getPlayer()).thenReturn(player);
        doAnswer(invocation -> {
            invocation.getArgument(0, Runnable.class).run();
            return null;
        }).when(platform).runAsync(any());
        listener.handlePluginMessage(event);
    }

    @Test
    void routesBackendAcknowledgement() {
        UUID id = UUID.randomUUID();
        receive(new SRProxyPluginMessage.AckChannelPayload(id, "test-version"));
        verify(tracker).receivedAck(player, id, "test-version");
        verifyNoInteractions(commands);
    }

    @Test
    void runsBackendGuiActionOnProxy() {
        var clear = new GUIActionChannelPayload(GUIActionChannelPayload.ClearSkinPayload.INSTANCE);
        receive(new SRProxyPluginMessage.GUIActionListChannelPayload(List.of(clear)));
        verify(commands).execute(player, "skin clear");
        verifyNoInteractions(tracker);
    }
}
