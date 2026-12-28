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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.attacktimer.VariableSpeed.State.MarkOfDarkness;
import com.attacktimer.VariableSpeed.State.Teleported;
import com.attacktimer.VariableSpeed.State.TickCount;
import com.attacktimer.VariableSpeed.State.Yama;
import com.attacktimer.VariableSpeed.State.YamaPhase;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.util.RSTimeUnit;
import org.junit.Test;

public class StateTrackersTest
{
    @Test
    public void tickCountTracksTicksWindowAndReset()
    {
        TickCount tc = new TickCount();
        Client client = mock(Client.class);
        assertEquals(0, tc.get());
        // Valid tick 0 still matches, while negative sentinels (-1) never match
        assertTrue(tc.isWithinNTicks(0, 1));
        assertFalse(tc.isWithinNTicks(-1, 1));
        assertFalse(tc.isWithinNTicks(-1, 30));

        for (int i = 0; i < 5; i++)
        {
            when(client.getGameCycle()).thenReturn((i + 1) * 30);
            tc.onGameTick(client, new GameTick());
        }
        assertEquals(5, tc.get());
        when(client.getGameCycle()).thenReturn(160);
        assertEquals(10, tc.cyclesSinceTick(client));
        assertTrue(tc.isWithinNTicks(5, 0));
        assertTrue(tc.isWithinNTicks(3, 2));
        assertFalse(tc.isWithinNTicks(2, 2));
        assertFalse(tc.isWithinNTicks(6, 2));
        assertFalse(tc.isWithinNTicks(-1, 30));

        tc.reset();
        assertEquals(0, tc.get());
        assertEquals(160, tc.cyclesSinceTick(client));
        assertFalse(tc.isWithinNTicks(-1, 1));
    }

    @Test
    public void teleportedDetectsMovesOverTwoTilesAndWindow()
    {
        TickCount tc = new TickCount();
        Teleported tp = new Teleported(tc);
        Client client = mock(Client.class);
        Player player = mock(Player.class);

        // Null local player is safe
        when(client.getLocalPlayer()).thenReturn(null);
        tp.onGameTick(client, new GameTick());
        assertFalse(tp.HasTeleported());

        when(client.getLocalPlayer()).thenReturn(player);
        // Initial position
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
        tc.onGameTick(client, new GameTick());
        tp.onGameTick(client, new GameTick());
        assertFalse(tp.HasTeleported());

        // Normal run (2 tiles) -> not a teleport
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3202, 3200, 0));
        tc.onGameTick(client, new GameTick());
        tp.onGameTick(client, new GameTick());
        assertFalse(tp.HasTeleported());

        // Move >2 tiles on tick 3 -> teleported
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3210, 3200, 0));
        tc.onGameTick(client, new GameTick());
        tp.onGameTick(client, new GameTick());
        assertTrue(tp.HasTeleported());
        assertTrue(tp.TeleportedInWindow(1, 5));
        assertTrue(tp.TeleportedInWindow(3, 3));
        assertFalse(tp.TeleportedInWindow(4, 10));
    }

    @Test
    public void markOfDarknessDurationWithAndWithoutPurgingStaff()
    {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        MarkOfDarkness mod = new MarkOfDarkness(clock);
        assertFalse(mod.isActive());

        Client client = mock(Client.class);
        when(client.getRealSkillLevel(Skill.MAGIC)).thenReturn(99);
        ItemContainer worn = mock(ItemContainer.class);
        when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);

        // Unrelated chat ignored
        mod.onChatMessage(client, new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", "Hello", "", 0));
        assertFalse(mod.isActive());

        // Normal weapon: 99 * 3 = 297 game ticks
        when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(ItemID.KODAI_WAND, 1));
        mod.onChatMessage(client, new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "",
                "<col=6800bf>You have placed a Mark of Darkness upon yourself.</col>", "", 0));
        assertTrue(mod.isActive());

        Duration baseDuration = Duration.of(99L * 3, RSTimeUnit.GAME_TICKS);
        clock.advance(baseDuration.minusMillis(1));
        assertTrue(mod.isActive());
        clock.advance(Duration.ofMillis(1));
        assertFalse(mod.isActive());

        // Purging staff multiplies duration by 5
        when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(ItemID.PURGING_STAFF, 1));
        mod.onChatMessage(client, new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "",
                "<col=6800bf>You have placed a Mark of Darkness upon yourself.</col>", "", 0));
        clock.advance(baseDuration.multipliedBy(5).minusMillis(1));
        assertTrue(mod.isActive());
        clock.advance(Duration.ofMillis(1));
        assertFalse(mod.isActive());
    }

    @Test
    public void yamaTracksPhasesCooldownVoidFlaresAndKillReset()
    {
        TickCount tc = new TickCount();
        Yama yama = new Yama(tc);
        Client client = mock(Client.class);
        WorldView wv = mock(WorldView.class);
        when(client.getTopLevelWorldView()).thenReturn(wv);
        when(wv.getMapRegions()).thenReturn(new int[]{
            6045,
        });

        // Enter region
        tc.onGameTick(client, new GameTick());
        yama.onGameTick(client, new GameTick());
        assertTrue(yama.inYamaRegion);
        assertEquals(YamaPhase.P1, yama.phase());

        // Spawn Yama
        NPC yamaNpc = mock(NPC.class);
        when(yamaNpc.getId()).thenReturn(NpcID.YAMA);
        when(yamaNpc.getAnimation()).thenReturn(-1);
        yama.onNpcSpawned(client, new NpcSpawned(yamaNpc));
        assertNotNull(yama.yama);

        // P1 void flare HP is 138 (140 - 2); <= 0 damage is ignored and same-tick recompute is idempotent
        NPC flare1 = mock(NPC.class);
        when(flare1.getId()).thenReturn(NpcID.YAMA_VOIDFLARE);
        assertEquals(flare1, Yama.isEitherVoidFlare(flare1, null));
        assertEquals(flare1, Yama.isEitherVoidFlare(null, flare1));
        assertNull(Yama.isEitherVoidFlare(yamaNpc, null));

        yama.dealVoidFlareDamage(flare1, -1);
        yama.dealVoidFlareDamage(flare1, 0);
        yama.dealVoidFlareDamage(flare1, 100);
        yama.dealVoidFlareDamage(flare1, 100); // same tick recompute must not double-subtract
        assertFalse(yama.getVoidFlareDead(flare1));
        tc.onGameTick(client, new GameTick());
        yama.dealVoidFlareDamage(flare1, 38);
        assertTrue(yama.getVoidFlareDead(flare1));

        // Transition P1 -> P2 on animation 12147; repeated ticks inside 20t cooldown do not double-advance
        when(yamaNpc.getAnimation()).thenReturn(12147);
        tc.onGameTick(client, new GameTick());
        yama.onGameTick(client, new GameTick());
        assertEquals(YamaPhase.P2, yama.phase());
        for (int i = 0; i < 19; i++)
        {
            tc.onGameTick(client, new GameTick());
            yama.onGameTick(client, new GameTick());
            assertEquals(YamaPhase.P2, yama.phase());
        }
        // Cooldown expired -> advances P2 -> P3
        tc.onGameTick(client, new GameTick());
        yama.onGameTick(client, new GameTick());
        assertEquals(YamaPhase.P3, yama.phase());

        // P3 void flare HP is 69 (71 - 2)
        NPC flareP3 = mock(NPC.class);
        when(flareP3.getId()).thenReturn(NpcID.YAMA_VOIDFLARE);
        yama.dealVoidFlareDamage(flareP3, -1); // negative sentinel must not add +1 HP
        yama.dealVoidFlareDamage(flareP3, 68);
        assertFalse(yama.getVoidFlareDead(flareP3));
        tc.onGameTick(client, new GameTick());
        yama.dealVoidFlareDamage(flareP3, 1);
        assertTrue(yama.getVoidFlareDead(flareP3));

        // Kill chat message resets phase to P1 and clears void flares
        yama.onChatMessage(client, new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "",
                "Your Yama success count is: 42.", "", 0));
        assertEquals(YamaPhase.P1, yama.phase());
        assertFalse(yama.getVoidFlareDead(flareP3));

        // Staying in region for a second kill spawns a new Yama NPC object; onNpcSpawned rebinds it
        when(yamaNpc.getAnimation()).thenReturn(-1);
        NPC respawnedYama = mock(NPC.class);
        when(respawnedYama.getId()).thenReturn(NpcID.YAMA);
        when(respawnedYama.getAnimation()).thenReturn(12147);
        yama.onNpcSpawned(client, new NpcSpawned(respawnedYama));
        // Advance past the 20-tick phase-change cooldown from the P2 -> P3 transition
        for (int i = 0; i < 20; i++)
        {
            yama.onGameTick(client, new GameTick());
        }
        assertEquals(YamaPhase.P2, yama.phase());

        // Leaving region clears yama instance
        when(wv.getMapRegions()).thenReturn(new int[]{
            1234,
        });
        yama.onGameTick(client, new GameTick());
        assertFalse(yama.inYamaRegion);
        assertNull(yama.yama);
    }

    static final class MutableClock extends Clock
    {
        private Instant current;

        MutableClock(final Instant initial)
        {
            this.current = initial;
        }

        void advance(final Duration delta)
        {
            this.current = this.current.plus(delta);
        }

        @Override
        public ZoneId getZone()
        {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone)
        {
            return this;
        }

        @Override
        public Instant instant()
        {
            return current;
        }
    }
}
