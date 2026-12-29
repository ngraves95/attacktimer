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
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Graphics2D;
import java.awt.Image;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.SpritePixels;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.ui.overlay.OverlayLayer;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class AttackTimerBarOverlayTest
{
    @Mock
    private Client client;

    @Mock
    private AttackTimerMetronomeConfig config;

    @Mock
    private AttackTimerMetronomePlugin plugin;

    private AttackTimerBarOverlayAboveScene aboveScene;
    private AttackTimerBarOverlayUnderWidgets underWidgets;
    private AttackTimerBarOverlayAboveWidgets aboveWidgets;

    private Player player;
    private WorldView worldView;

    @Before
    public void setUp()
    {
        Injector injector = Guice.createInjector(binder ->
        {
            binder.bind(Client.class).toProvider(() -> client);
            binder.bind(AttackTimerMetronomeConfig.class).toProvider(() -> config);
            binder.bind(AttackTimerMetronomePlugin.class).toProvider(() -> plugin);
        });
        aboveScene = injector.getInstance(AttackTimerBarOverlayAboveScene.class);
        underWidgets = injector.getInstance(AttackTimerBarOverlayUnderWidgets.class);
        aboveWidgets = injector.getInstance(AttackTimerBarOverlayAboveWidgets.class);
        player = mock(Player.class);
        worldView = mock(WorldView.class);

        lenient().when(client.getLocalPlayer()).thenReturn(player);
        lenient().when(client.getTopLevelWorldView()).thenReturn(worldView);
        lenient().when(client.getWorldView(0)).thenReturn(worldView);
        lenient().when(worldView.getPlane()).thenReturn(0);
        lenient().when(worldView.getSizeX()).thenReturn(104);
        lenient().when(worldView.getSizeY()).thenReturn(104);
        lenient().when(worldView.getTileHeights()).thenReturn(new int[4][105][105]);
        lenient().when(worldView.getTileSettings()).thenReturn(new byte[4][104][104]);

        LocalPoint localPoint = LocalPoint.fromScene(50, 50, worldView);
        lenient().when(player.getLocalLocation()).thenReturn(localPoint);
        lenient().when(player.getLogicalHeight()).thenReturn(150);

        // Configure camera so Perspective.localToCanvas projects onto the viewport
        lenient().when(client.getCameraX()).thenReturn(localPoint.getX());
        lenient().when(client.getCameraY()).thenReturn(localPoint.getY() - 600);
        lenient().when(client.getCameraZ()).thenReturn(-600);
        lenient().when(client.getCameraPitch()).thenReturn(512);
        lenient().when(client.getCameraYaw()).thenReturn(0);
        lenient().when(client.getScale()).thenReturn(512);
        lenient().when(client.getViewportWidth()).thenReturn(800);
        lenient().when(client.getViewportHeight()).thenReturn(600);
        lenient().when(client.getViewportXOffset()).thenReturn(0);
        lenient().when(client.getViewportYOffset()).thenReturn(0);

        lenient().when(config.showBar()).thenReturn(true);
        lenient().when(config.BarOverlayLayer()).thenReturn(BarOverlayLayer.UNDER_WIDGETS);
        lenient().when(config.barStyle()).thenReturn(AttackBarStyle.STANDARD);
        lenient().when(config.barDirection()).thenReturn(true);
        lenient().when(config.barEmpties()).thenReturn(true);
        lenient().when(config.barFills()).thenReturn(true);
        lenient().when(config.heightOffset()).thenReturn(0);

        lenient().when(plugin.isAttackCooldownPending()).thenReturn(true);
        lenient().when(plugin.getWeaponPeriod()).thenReturn(5);
        lenient().when(plugin.getTicksUntilNextAttack()).thenReturn(3);
    }

    @Test
    public void onlyOverlayMatchingConfiguredLayerRenders()
    {
        assertEquals(OverlayLayer.ABOVE_SCENE, aboveScene.getLayer());
        assertEquals(OverlayLayer.UNDER_WIDGETS, underWidgets.getLayer());
        assertEquals(OverlayLayer.ABOVE_WIDGETS, aboveWidgets.getLayer());

        // Configured for UNDER_WIDGETS
        Graphics2D gAboveScene = mock(Graphics2D.class);
        Graphics2D gUnderWidgets = mock(Graphics2D.class);
        Graphics2D gAboveWidgets = mock(Graphics2D.class);
        aboveScene.render(gAboveScene);
        underWidgets.render(gUnderWidgets);
        aboveWidgets.render(gAboveWidgets);
        verifyNoInteractions(gAboveScene);
        verifyNoInteractions(gAboveWidgets);
        verify(gUnderWidgets, times(2)).fillRect(anyInt(), anyInt(), anyInt(), eq(5));

        // Switch to ABOVE_SCENE
        when(config.BarOverlayLayer()).thenReturn(BarOverlayLayer.ABOVE_SCENE);
        Graphics2D g2AboveScene = mock(Graphics2D.class);
        Graphics2D g2UnderWidgets = mock(Graphics2D.class);
        aboveScene.render(g2AboveScene);
        underWidgets.render(g2UnderWidgets);
        verify(g2AboveScene, times(2)).fillRect(anyInt(), anyInt(), anyInt(), eq(5));
        verifyNoInteractions(g2UnderWidgets);

        // Switch to ABOVE_WIDGETS
        when(config.BarOverlayLayer()).thenReturn(BarOverlayLayer.ABOVE_WIDGETS);
        Graphics2D g3AboveWidgets = mock(Graphics2D.class);
        aboveWidgets.render(g3AboveWidgets);
        verify(g3AboveWidgets, times(2)).fillRect(anyInt(), anyInt(), anyInt(), eq(5));
    }

    @Test
    public void hiddenWhenShowBarFalseOrNoCooldownPending()
    {
        Graphics2D g = mock(Graphics2D.class);
        when(config.showBar()).thenReturn(false);
        underWidgets.render(g);
        verifyNoInteractions(g);

        when(config.showBar()).thenReturn(true);
        when(plugin.isAttackCooldownPending()).thenReturn(false);
        underWidgets.render(g);
        verifyNoInteractions(g);
    }

    @Test
    public void standardBarFillWidthMatchesDrainAndFillDirectionMath()
    {
        // ticks=3, period=5, barFills=true (numerMod=1), barEmpties=true (denomMod=1) => ratio = (3-1)/(5-1) = 0.5
        // Drain: width = ceil(30 * 0.5) = 15
        Graphics2D gDrain = mock(Graphics2D.class);
        underWidgets.render(gDrain);
        ArgumentCaptor<Integer> widthCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(gDrain, times(2)).fillRect(anyInt(), anyInt(), widthCaptor.capture(), eq(5));
        assertEquals(Integer.valueOf(30), widthCaptor.getAllValues().get(0));
        assertEquals(Integer.valueOf(15), widthCaptor.getAllValues().get(1));

        // Fill mode with ticks=2, period=5 => raw ratio = 1/4 = 0.25 => fill ratio = 0.75 => ceil(22.5) = 23
        when(plugin.getTicksUntilNextAttack()).thenReturn(2);
        when(config.barDirection()).thenReturn(false);
        Graphics2D gFill = mock(Graphics2D.class);
        underWidgets.render(gFill);
        ArgumentCaptor<Integer> fillWidthCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(gFill, times(2)).fillRect(anyInt(), anyInt(), fillWidthCaptor.capture(), eq(5));
        assertEquals(Integer.valueOf(30), fillWidthCaptor.getAllValues().get(0));
        assertEquals(Integer.valueOf(23), fillWidthCaptor.getAllValues().get(1));
    }

    @Test
    public void hdBarDrawsImagesWithExpectedProgressFillAndGuardsZeroProgressFill()
    {
        when(config.barStyle()).thenReturn(AttackBarStyle.HIGH_DETAIL);

        // ratio = (3 - 1) / (5 - 1) = 0.5 -> progressFill = ceil(barWidth * 0.5)
        Graphics2D gHalf = mock(Graphics2D.class);
        underWidgets.render(gHalf);
        ArgumentCaptor<Integer> halfWidths = ArgumentCaptor.forClass(Integer.class);
        verify(gHalf, times(2)).drawImage(any(Image.class), anyInt(), anyInt(), halfWidths.capture(), anyInt(),
                eq(null));
        int barWidth = halfWidths.getAllValues().get(0);
        assertTrue("HD bar width should be positive", barWidth > 0);
        assertEquals(Integer.valueOf((int) Math.ceil(barWidth * 0.5f)), halfWidths.getAllValues().get(1));

        // ratio = (2 - 1) / (5 - 1) = 0.25 -> progressFill = ceil(barWidth * 0.25)
        when(plugin.getTicksUntilNextAttack()).thenReturn(2);
        Graphics2D gQuarter = mock(Graphics2D.class);
        underWidgets.render(gQuarter);
        ArgumentCaptor<Integer> quarterWidths = ArgumentCaptor.forClass(Integer.class);
        verify(gQuarter, times(2)).drawImage(any(Image.class), anyInt(), anyInt(), quarterWidths.capture(), anyInt(),
                eq(null));
        assertEquals(Integer.valueOf(barWidth), quarterWidths.getAllValues().get(0));
        assertEquals(Integer.valueOf((int) Math.ceil(barWidth * 0.25f)), quarterWidths.getAllValues().get(1));

        // Zero ratio (ticks=1, barFills=true -> ratio=0 -> progressFill=0) draws ONLY back bar, no crash (#92)
        when(plugin.getTicksUntilNextAttack()).thenReturn(1);
        Graphics2D gZero = mock(Graphics2D.class);
        underWidgets.render(gZero);
        verify(gZero, times(1)).drawImage(any(Image.class), anyInt(), anyInt(), eq(barWidth), anyInt(), eq(null));

        // AUTO style detects HD via SpriteID.StandardHealth30._0 override and draws expected fill width
        when(config.barStyle()).thenReturn(AttackBarStyle.AUTO);
        when(plugin.getTicksUntilNextAttack()).thenReturn(3);
        Map<Integer, SpritePixels> overrides = new HashMap<>();
        overrides.put(SpriteID.StandardHealth30._0, mock(SpritePixels.class));
        when(client.getSpriteOverrides()).thenReturn(overrides);
        Graphics2D gAutoHd = mock(Graphics2D.class);
        underWidgets.render(gAutoHd);
        ArgumentCaptor<Integer> autoWidths = ArgumentCaptor.forClass(Integer.class);
        verify(gAutoHd, times(2)).drawImage(any(Image.class), anyInt(), anyInt(), autoWidths.capture(), anyInt(),
                eq(null));
        assertEquals(Integer.valueOf((int) Math.ceil(barWidth * 0.5f)), autoWidths.getAllValues().get(1));
        verify(gAutoHd, never()).fillRect(anyInt(), anyInt(), anyInt(), anyInt());
    }
}
