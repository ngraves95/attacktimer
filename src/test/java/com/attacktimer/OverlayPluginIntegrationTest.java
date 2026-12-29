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
import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.attacktimer.AttackTimerMetronomeConfig.TicksPosition;
import com.attacktimer.AttackTimerMetronomePlugin.AttackState;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Color;
import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/**
 * End-to-end integration test wiring a real {@link AttackTimerMetronomePlugin} with real
 * {@link AttackTimerMetronomeTileOverlay} and {@link AttackTimerBarOverlayUnderWidgets}.
 */
public class OverlayPluginIntegrationTest extends IntegrationTests
{
    @Test
    public void realTickAndOverlayRenderLoopUpdatesRenderedStateClosesPreAttackWindowAndDrawsBar() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);

        // Configure camera & tile data for real Perspective.localToCanvas projection
        LocalPoint lp = s.player.getLocalLocation();
        lenient().when(s.worldView.getTileHeights()).thenReturn(new int[4][105][105]);
        lenient().when(s.worldView.getTileSettings()).thenReturn(new byte[4][104][104]);
        lenient().when(s.player.getLogicalHeight()).thenReturn(150);
        lenient().when(s.player.getCanvasTextLocation(any(Graphics2D.class), anyString(), anyInt()))
                .thenReturn(new Point(200, 200));
        lenient().when(mockedClient.getCameraX()).thenReturn(lp.getX());
        lenient().when(mockedClient.getCameraY()).thenReturn(lp.getY() - 600);
        lenient().when(mockedClient.getCameraZ()).thenReturn(-600);
        lenient().when(mockedClient.getCameraPitch()).thenReturn(512);
        lenient().when(mockedClient.getCameraYaw()).thenReturn(0);
        lenient().when(mockedClient.getScale()).thenReturn(512);
        lenient().when(mockedClient.getViewportWidth()).thenReturn(800);
        lenient().when(mockedClient.getViewportHeight()).thenReturn(600);

        when(mockedConfig.showTick()).thenReturn(true);
        when(mockedConfig.showLostTicks()).thenReturn(false);
        when(mockedConfig.useZeroBasedTickCount()).thenReturn(false);
        when(mockedConfig.fontType()).thenReturn(FontTypes.BOLD);
        when(mockedConfig.fontSize()).thenReturn(15);
        when(mockedConfig.ticksPosition()).thenReturn(TicksPosition.BOTTOM);
        when(mockedConfig.heightTickOffset()).thenReturn(0);
        when(mockedConfig.NumberColor()).thenReturn(Color.CYAN);
        when(mockedConfig.LastColor()).thenReturn(Color.GREEN);

        when(mockedConfig.showBar()).thenReturn(true);
        when(mockedConfig.BarOverlayLayer()).thenReturn(BarOverlayLayer.UNDER_WIDGETS);
        when(mockedConfig.barStyle()).thenReturn(AttackBarStyle.STANDARD);
        when(mockedConfig.barDirection()).thenReturn(true);
        when(mockedConfig.barEmpties()).thenReturn(true);
        when(mockedConfig.barFills()).thenReturn(true);
        when(mockedConfig.heightOffset()).thenReturn(0);

        // Instantiate real overlays bound to the real plugin instance underTest
        AttackTimerMetronomeTileOverlay realTileOverlay = new AttackTimerMetronomeTileOverlay(
                mockedClient, mockedConfig, underTest);
        Injector barInjector = Guice.createInjector(binder ->
        {
            binder.bind(Client.class).toProvider(() -> mockedClient);
            binder.bind(AttackTimerMetronomeConfig.class).toProvider(() -> mockedConfig);
            binder.bind(AttackTimerMetronomePlugin.class).toProvider(() -> underTest);
        });
        AttackTimerBarOverlayUnderWidgets realBarOverlay = barInjector.getInstance(
                AttackTimerBarOverlayUnderWidgets.class);

        // Tick 1: attack with 5t Scythe -> DELAYED_FIRST_TICK, renderedState still NOT_ATTACKING
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).playerAnim(AnimationData.MELEE_SCYTHE).tick();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertSame(AttackState.NOT_ATTACKING, underTest.renderedState);

        // Real tileOverlay.render() invokes plugin.onRender(), updates renderedState, and renders "5"
        Graphics2D gTile1 = mock(Graphics2D.class);
        realTileOverlay.render(gTile1);
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.renderedState);
        verify(gTile1, times(2)).drawString(eq("5"), anyInt(), anyInt());

        // Real render closed inPreAttackWindow(): swapping weapon now must NOT recompute tickPeriod
        s.equip(ItemID.TOXIC_BLOWPIPE, 3);
        Graphics2D gTilePostSwap = mock(Graphics2D.class);
        realTileOverlay.render(gTilePostSwap);
        assertEquals(5, underTest.tickPeriod);
        verify(gTilePostSwap, times(2)).drawString(eq("5"), anyInt(), anyInt());

        // Real barOverlay renders full bar (ticksUntilNextAttack=5, period=5 -> ratio=(5-1)/(5-1)=1.0 -> 30px)
        Graphics2D gBarFull = mock(Graphics2D.class);
        realBarOverlay.render(gBarFull);
        ArgumentCaptor<Integer> fullWidths = ArgumentCaptor.forClass(Integer.class);
        verify(gBarFull, times(2)).fillRect(anyInt(), anyInt(), fullWidths.capture(), eq(5));
        assertEquals(Integer.valueOf(30), fullWidths.getAllValues().get(1));

        // Advance 2 ticks -> ticksUntilNextAttack=3, ratio=(3-1)/(5-1)=0.5 -> 15px, text "3"
        s.clearAnim().ticks(2);
        Graphics2D gTileMid = mock(Graphics2D.class);
        realTileOverlay.render(gTileMid);
        assertSame(AttackState.DELAYED, underTest.renderedState);
        verify(gTileMid, times(2)).drawString(eq("3"), anyInt(), anyInt());

        Graphics2D gBarMid = mock(Graphics2D.class);
        realBarOverlay.render(gBarMid);
        ArgumentCaptor<Integer> midWidths = ArgumentCaptor.forClass(Integer.class);
        verify(gBarMid, times(2)).fillRect(anyInt(), anyInt(), midWidths.capture(), eq(5));
        assertEquals(Integer.valueOf(15), midWidths.getAllValues().get(1));

        // Advance 2 more ticks -> ticksUntilNextAttack=1 (last tick), text "1" in LastColor (GREEN)
        s.ticks(2);
        Graphics2D gTileLast = mock(Graphics2D.class);
        realTileOverlay.render(gTileLast);
        verify(gTileLast, times(2)).drawString(eq("1"), anyInt(), anyInt());
        verify(gTileLast).setColor(Color.GREEN);

        // Advance 2 more ticks (off cooldown + past 1-tick UI debounce) -> neither overlay draws
        s.ticks(2);
        Graphics2D gTileOff = mock(Graphics2D.class);
        realTileOverlay.render(gTileOff);
        verifyNoInteractions(gTileOff);

        Graphics2D gBarOff = mock(Graphics2D.class);
        realBarOverlay.render(gBarOff);
        verifyNoInteractions(gBarOff);
    }
}
