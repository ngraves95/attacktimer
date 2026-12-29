package com.attacktimer;

/*
 * Copyright (c) 2026, Lexer747 <https://github.com/Lexer747>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import com.google.common.io.ByteArrayDataOutput;
import com.google.inject.Guice;
import com.google.inject.Inject;
import com.google.inject.testing.fieldbinder.Bind;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.GameTick;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.NPCManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public abstract class IntegrationTests
{
    @Mock
    @Bind
    protected OverlayManager mockedOverlayManager;

    @Mock
    @Bind
    protected ConfigManager mockedConfigManager;

    @Mock
    @Bind
    protected AttackTimerMetronomeTileOverlay mockedOverlay;

    @Mock
    @Bind
    protected AttackTimerBarOverlayAboveScene mockedBarOverlayAboveScene;

    @Mock
    @Bind
    protected AttackTimerBarOverlayUnderWidgets mockedBarOverlayUnderWidgets;

    @Mock
    @Bind
    protected AttackTimerBarOverlayAboveWidgets mockedBarOverlayAboveWidgets;

    @Mock
    @Bind
    protected AttackTimerMetronomeConfig mockedConfig;

    @Mock
    @Bind
    protected ItemManager mockedItemManager;

    @Mock
    @Bind
    protected Client mockedClient;

    @Mock
    @Bind
    protected NPCManager mockedNpcManager;

    @Inject
    protected AttackTimerMetronomePlugin underTest;

    @Before
    public void setup()
    {
        Guice.createInjector(BoundFieldModule.of(this)).injectMembers(this);
    }

    public Player pluginMockSetup() throws Exception
    {
        // Create player
        Player mockedPlayer = mock(Player.class);
        lenient().when(mockedPlayer.getAnimation()).thenReturn(NO_ANIMATION);

        // Create the enemy
        NPC mockedTarget = mock(NPC.class);
        NPCComposition mockedCompositions = mock(NPCComposition.class);
        lenient().when(mockedTarget.getComposition()).thenReturn(mockedCompositions);
        int mockedNpcId = 0xFFFF;
        lenient().when(mockedTarget.getId()).thenReturn(mockedNpcId);
        lenient().when(mockedTarget.getName()).thenReturn("mockedNpc");
        String[] actions = {
                "Attack", "Examine",
        };
        lenient().when(mockedCompositions.getActions()).thenReturn(actions);
        lenient().when(mockedNpcManager.getHealth(mockedNpcId)).thenReturn(1);

        // set the player as "attacking" the NPC
        lenient().when(mockedClient.getLocalPlayer()).thenReturn(mockedPlayer);
        lenient().when(mockedPlayer.getInteracting()).thenReturn(mockedTarget);

        // need some extra mocks to stop the plugin running into an exception on the
        // client APIs
        // -- Mock World
        WorldView mockedWorldView = mock(WorldView.class);
        lenient().when(mockedClient.getTopLevelWorldView()).thenReturn(mockedWorldView);
        lenient().when(mockedClient.getWorldView(0)).thenReturn(mockedWorldView);
        int mockedPlane = 0;
        lenient().when(mockedWorldView.getPlane()).thenReturn(mockedPlane);
        LocalPoint localPoint = new LocalPoint(0, 0, mockedPlane);
        lenient().when(mockedPlayer.getLocalLocation()).thenReturn(localPoint);
        // -- NPCs
        // -- Attack Styles
        EnumComposition mockedWeaponEnum = mock(EnumComposition.class);
        lenient().when(mockedClient.getEnum(EnumID.WEAPON_STYLES)).thenReturn(mockedWeaponEnum);
        lenient().when(mockedWeaponEnum.getIntValue(0)).thenReturn(-1); // blue-moon-spear mock

        // Finally turn the plugin "on" (startUp resets all instance state)
        underTest.startUp();
        return mockedPlayer;
    }

    protected void setNPCMock(NPC npc, int mockedNpcId)
    {
        NPCComposition mockedCompositions = mock(NPCComposition.class);
        lenient().when(npc.getComposition()).thenReturn(mockedCompositions);
        lenient().when(npc.getId()).thenReturn(mockedNpcId);
        String[] actions = {
                "Attack", "Examine",
        };
        lenient().when(mockedCompositions.getActions()).thenReturn(actions);
        lenient().when(mockedNpcManager.getHealth(mockedNpcId)).thenReturn(1);
    }

    protected void performStateVerificationOrUpdate(ByteArrayDataOutput channel, Path path) throws IOException
    {
        var actualBytes = channel.toByteArray();
        switch (Update.system())
        {
        case NONE:
            // We verify that the file on disk/repo are the same as the one generated
            var expected = Files.readString(path, StandardCharsets.UTF_8);
            var actual = new String(actualBytes, StandardCharsets.UTF_8);
            assertEquals("Golden state mismatch for " + path, expected, actual);
            return;
        case ALL:
            // Write the generated one to disk, truncating any previous trailing bytes
            Files.write(path, actualBytes, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING);
            fail("Updated file: " + path);
            return;
        default:
            fail("Unexpected Update enum");
        }
    }

    protected void onGameTick(ByteArrayDataOutput file)
    {
        underTest.onGameTick(new GameTick());
        underTest.writeState(file);
    }

    protected void writeTestMessage(String message, ByteArrayDataOutput file)
    {
        file.write(PREFIX);
        file.write(message.getBytes(StandardCharsets.UTF_8));
        file.write(SUFFIX);
    }

    protected bounds getWorldForRegionId(int id)
    {
        // getRegionId is -> ((x >> 6) << 8) | (y >> 6)
        //
        // so working backwards the bottom 6 bits are the y coord and the top 6 bits are the x coord.
        final var res = new bounds();
        res.minX = ((id >> 8) & 0xFFFFFF) * 64;
        res.maxX = res.minX + 63;

        res.minY = (id & 0xFF) * 64;
        res.maxY = res.minY + 63;
        return res;
    }

    protected int[][][] createInstanceTemplateChunks(int regionId)
    {
        // 4 planes, 13x13 scene chunks (104x104 tiles)
        final int[][][] templateChunks = new int[4][13][13];

        final int regionX = (regionId >> 8) & 0xFF;
        final int regionY = regionId & 0xFF;

        final int baseWorldChunkX = (regionX * 64) / 8; // region lower-left chunk X
        final int baseWorldChunkY = (regionY * 64) / 8; // region lower-left chunk Y

        for (int plane = 0; plane < 4; plane++)
        {
            for (int x = 0; x < 13; x++)
            {
                for (int y = 0; y < 13; y++)
                {
                    final int worldChunkX = baseWorldChunkX + x;
                    final int worldChunkY = baseWorldChunkY + y;

                    // Pack plane, chunkX, chunkY, and rotation (0)
                    templateChunks[plane][x][y] = (plane << 27) | (worldChunkX << 14) | (worldChunkY << 3);
                }
            }
        }
        return templateChunks;
    }

    protected static final int NO_ANIMATION = -1;
    protected static final String TESTDATA = "src/test/java/com/attacktimer/testdata/";

    private static final byte[] PREFIX = "[TEST MESSAGE] ".getBytes(StandardCharsets.UTF_8);
    private static final byte[] SUFFIX = "\n".getBytes(StandardCharsets.UTF_8);

    protected class bounds
    {
        int minX;
        int maxX;
        int minY;
        int maxY;
    };
}