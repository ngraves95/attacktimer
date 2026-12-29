package com.attacktimer;

/*
 * Copyright (c) 2026, Nick Graves <https://github.com/ngraves95>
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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.attacktimer.AttackTimerMetronomeConfig.TicksPosition;
import com.attacktimer.AttackTimerMetronomePlugin.AttackState;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class AttackTimerMetronomeTileOverlayTest
{
    @Mock
    private Client client;

    @Mock
    private AttackTimerMetronomeConfig config;

    @Mock
    private AttackTimerMetronomePlugin plugin;

    private Player player;
    private WorldView worldView;
    private AttackTimerMetronomeTileOverlay overlay;

    @Before
    public void setUp()
    {
        player = mock(Player.class);
        worldView = mock(WorldView.class);
        overlay = new AttackTimerMetronomeTileOverlay(client, config, plugin);

        lenient().when(client.getLocalPlayer()).thenReturn(player);
        lenient().when(client.getTopLevelWorldView()).thenReturn(worldView);
        lenient().when(worldView.getPlane()).thenReturn(0);
        lenient().when(worldView.getSizeX()).thenReturn(104);
        lenient().when(worldView.getSizeY()).thenReturn(104);
        lenient().when(worldView.getTileHeights()).thenReturn(new int[4][105][105]);

        LocalPoint localPoint = LocalPoint.fromScene(50, 50, worldView);
        lenient().when(player.getLocalLocation()).thenReturn(localPoint);
        lenient().when(player.getLogicalHeight()).thenReturn(150);
        lenient().when(player.getCanvasTextLocation(any(Graphics2D.class), anyString(), anyInt()))
                .thenReturn(new Point(100, 100));

        lenient().when(client.getCameraX()).thenReturn(localPoint.getX());
        lenient().when(client.getCameraY()).thenReturn(localPoint.getY() - 600);
        lenient().when(client.getCameraZ()).thenReturn(-600);
        lenient().when(client.getCameraPitch()).thenReturn(512);
        lenient().when(client.getCameraYaw()).thenReturn(0);
        lenient().when(client.getScale()).thenReturn(512);
        lenient().when(client.getViewportWidth()).thenReturn(800);
        lenient().when(client.getViewportHeight()).thenReturn(600);

        lenient().when(config.showTick()).thenReturn(true);
        lenient().when(config.showLostTicks()).thenReturn(false);
        lenient().when(config.useZeroBasedTickCount()).thenReturn(false);
        lenient().when(config.fontType()).thenReturn(FontTypes.BOLD);
        lenient().when(config.fontSize()).thenReturn(18);
        lenient().when(config.ticksPosition()).thenReturn(TicksPosition.BOTTOM);
        lenient().when(config.heightTickOffset()).thenReturn(5);
        lenient().when(config.NumberColor()).thenReturn(Color.CYAN);
        lenient().when(config.LastColor()).thenReturn(Color.GREEN);
        lenient().when(config.lostTickColor()).thenReturn(Color.RED);

        plugin.attackState = AttackState.DELAYED;
        lenient().when(plugin.getTicksUntilNextAttack()).thenReturn(3);
    }

    @Test
    public void returnsNullSafelyWhenLocalPlayerIsNull()
    {
        when(client.getLocalPlayer()).thenReturn(null);
        Graphics2D g = mock(Graphics2D.class);
        assertNull(overlay.render(g));
    }

    @Test
    public void rendersFontsColorsAndPositionsAndUpdatesRenderedState()
    {
        // Normal tick (>1) uses NumberColor and BOLD font
        Graphics2D g1 = mock(Graphics2D.class);
        overlay.render(g1);
        verify(plugin).onRender();
        assertSame(AttackState.DELAYED, plugin.renderedState);
        verify(player).getCanvasTextLocation(g1, "3", 15);
        verify(g1).setColor(Color.CYAN);
        ArgumentCaptor<Font> boldFont = ArgumentCaptor.forClass(Font.class);
        verify(g1).setFont(boldFont.capture());
        assertEquals(Font.BOLD, boldFont.getValue().getStyle());
        assertEquals(18, boldFont.getValue().getSize());

        // Last tick (==1) uses LastColor; zero-based renders "0"
        when(plugin.getTicksUntilNextAttack()).thenReturn(1);
        when(config.useZeroBasedTickCount()).thenReturn(true);
        when(config.fontType()).thenReturn(FontTypes.ARIAL);
        Graphics2D g2 = mock(Graphics2D.class);
        overlay.render(g2);
        verify(player).getCanvasTextLocation(g2, "0", 15);
        verify(g2).setColor(Color.GREEN);
        ArgumentCaptor<Font> plainFont = ArgumentCaptor.forClass(Font.class);
        verify(g2).setFont(plainFont.capture());
        assertEquals(Font.PLAIN, plainFont.getValue().getStyle());

        // Perspective-based positions: TOP (214+5=219) > DEFAULT (150+20+5=175) > CENTERED (100+5=105)
        // Higher world Z projects to lower canvas Y, so topY < defaultY < centeredY
        int topY = captureForegroundDrawY(TicksPosition.TOP, "0");
        int defaultY = captureForegroundDrawY(TicksPosition.DEFAULT, "0");
        int centeredY = captureForegroundDrawY(TicksPosition.CENTERED, "0");
        assertTrue("Expected topY (" + topY + ") < defaultY (" + defaultY + ")", topY < defaultY);
        assertTrue("Expected defaultY (" + defaultY + ") < centeredY (" + centeredY + ")", defaultY < centeredY);
    }

    private int captureForegroundDrawY(final TicksPosition position, final String expectedText)
    {
        when(config.ticksPosition()).thenReturn(position);
        Graphics2D gPos = mock(Graphics2D.class);
        overlay.render(gPos);
        ArgumentCaptor<Integer> yCaptor = ArgumentCaptor.forClass(Integer.class);
        // OverlayUtil.renderTextLocation draws drop shadow (+1,+1) then foreground text (x,y)
        verify(gPos, times(2)).drawString(eq(expectedText), anyInt(), yCaptor.capture());
        return yCaptor.getAllValues().get(1);
    }

    @Test
    public void rendersLostTicksInLostTickColor()
    {
        when(config.showLostTicks()).thenReturn(true);
        when(plugin.getTicksUntilNextAttack()).thenReturn(0);
        when(plugin.isTrackingLostTicks()).thenReturn(true);
        when(plugin.getLostAttackTicks()).thenReturn(2);

        Graphics2D g = mock(Graphics2D.class);
        overlay.render(g);
        verify(player).getCanvasTextLocation(g, "-2", 15);
        verify(g).setColor(Color.RED);
    }
}
