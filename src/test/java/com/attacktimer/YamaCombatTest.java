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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.attacktimer.AttackTimerMetronomePlugin.AttackState;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.Deque;
import net.runelite.api.GraphicsObject;
import net.runelite.api.NPC;
import net.runelite.api.Skill;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

public class YamaCombatTest extends IntegrationTests
{
    private static final int YAMA_REGION = 6045;
    private static final int YAMA_TRANSITION_ANIM = 12147;
    private static final int FIREBALL_ID = 3262;
    private static final int TILE = 128;

    private CombatScenario setupYamaP3(final StateTrackersTest.MutableClock clock) throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        underTest.getVariableSpeed().setMarkOfDarknessClock(clock);
        when(mockedClient.getRealSkillLevel(Skill.MAGIC)).thenReturn(99);
        s.regions(YAMA_REGION).tick();

        NPC yama = s.spawnNpc(NpcID.YAMA);
        // Advance P1 -> P2 -> P3
        when(yama.getAnimation()).thenReturn(YAMA_TRANSITION_ANIM);
        s.tick(); // P2
        s.ticks(20); // cooldown ends & transitions to P3

        // Activate Mark of Darkness
        s.chat("<col=6800bf>You have placed a Mark of Darkness upon yourself.</col>");
        return s;
    }

    private void mockFireballLine(final CombatScenario s, final WorldPoint centreWp,
            final int dxTiles, final int dyTiles, final int animFrame)
    {
        LocalPoint centreLp = LocalPoint.fromWorld(s.worldView, centreWp);
        LocalPoint p1 = centreLp.plus(-dxTiles * TILE, -dyTiles * TILE);
        LocalPoint p3 = centreLp.plus(dxTiles * TILE, dyTiles * TILE);

        GraphicsObject g1 = mockFireball(p1, animFrame);
        GraphicsObject g2 = mockFireball(centreLp, animFrame);
        GraphicsObject g3 = mockFireball(p3, animFrame);

        Deque<GraphicsObject> deque = mockDeque(Arrays.asList(g1, g2, g3));
        when(s.worldView.getGraphicsObjects()).thenReturn(deque);
    }

    private static GraphicsObject mockFireball(final LocalPoint lp, final int frame)
    {
        GraphicsObject g = mock(GraphicsObject.class);
        when(g.getId()).thenReturn(FIREBALL_ID);
        when(g.getLocation()).thenReturn(lp);
        when(g.getAnimationFrame()).thenReturn(frame);
        return g;
    }

    @SuppressWarnings("unchecked")
    private static Deque<GraphicsObject> mockDeque(final List<GraphicsObject> items)
    {
        Deque<GraphicsObject> deque = mock(Deque.class);
        when(deque.iterator()).thenAnswer(inv -> items.iterator());
        return deque;
    }

    @Test
    public void shadowCrashDetectsAllFourOrientationsAndSweetSpots() throws Exception
    {
        // Orientation specs: {dxTiles, dyTiles, sweetSpot1Dx, sweetSpot1Dy, sweetSpot2Dx, sweetSpot2Dy}
        int[][] orientations = {
            {0, 3, 1, 0, -1, 0},   // V
            {3, 0, 0, 1, 0, -1},   // H
            {2, -2, 1, 1, -1, -1}, // D1
            {2, 2, -1, 1, 1, -1},  // D2
        };

        WorldPoint centre = new WorldPoint(3210, 3210, 0);
        for (int[] spec : orientations)
        {
            StateTrackersTest.MutableClock clock = new StateTrackersTest.MutableClock(
                    Instant.parse("2026-01-01T00:00:00Z"));
            CombatScenario s = setupYamaP3(clock);
            s.playerLocation(centre);
            mockFireballLine(s, centre, spec[0], spec[1], 35);

            // Centre itself is NOT a sweet spot
            assertEquals(0, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));

            // Sweet spot #1
            when(s.player.getWorldLocation()).thenReturn(centre.dx(spec[2]).dy(spec[3]));
            assertEquals(-1, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));

            // Debounced within 2 ticks
            assertEquals(0, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));

            // After 3 ticks, sweet spot #2 works
            s.ticks(3);
            when(s.player.getWorldLocation()).thenReturn(centre.dx(spec[4]).dy(spec[5]));
            assertEquals(-1, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));
        }
    }

    @Test
    public void shadowCrashRespectsFrameWindowDeferralHoldoffGuardAndModExpiry() throws Exception
    {
        StateTrackersTest.MutableClock clock = new StateTrackersTest.MutableClock(
                Instant.parse("2026-01-01T00:00:00Z"));
        CombatScenario s = setupYamaP3(clock);
        WorldPoint centre = new WorldPoint(3210, 3210, 0);
        s.playerLocation(centre);
        when(s.player.getWorldLocation()).thenReturn(centre.dx(1)); // V sweet spot

        // Frame outside [30, 40] -> 0
        mockFireballLine(s, centre, 0, 3, 29);
        assertEquals(0, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));
        mockFireballLine(s, centre, 0, 3, 41);
        assertEquals(0, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));

        // Early in tick (cyclesSinceTick <= 15) with positive holdoff -> immediately reduces holdoff by 1
        mockFireballLine(s, centre, 0, 3, 30);
        when(mockedClient.getGameCycle()).thenReturn(100);
        s.equip(ItemID.PURGING_STAFF)
                .spellbook(3) // ARCEUUS
                .playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE)
                .tick();
        s.clearAnim().ticks(2); // holdoff is now 2 (5 - 1 - 2 = 2)
        assertEquals(2, underTest.attackDelayHoldoffTicks);
        when(mockedClient.getGameCycle()).thenReturn(110); // cyclesSinceTick == 10 <= 15
        s.render();
        assertEquals(1, underTest.attackDelayHoldoffTicks);

        // Crash on the last tick (holdoff == 0) cannot make the next attack any sooner
        s.ticks(3); // wait past 2-tick debounce
        when(mockedClient.getGameCycle()).thenReturn(200);
        s.equip(ItemID.EMBERLIGHT, 4).playerAnim(AnimationData.MELEE_SCIM_SLASH).tick();
        s.clearAnim().ticks(3); // holdoff == 0
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        when(mockedClient.getGameCycle()).thenReturn(205); // cyclesSinceTick == 5 <= 15
        s.render();
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        assertSame(AttackState.DELAYED, underTest.attackState);

        // Late in tick (cyclesSinceTick > 15) defers speedup to the next game tick (even with positive holdoff)
        s.ticks(3); // wait past 2-tick debounce
        when(mockedClient.getGameCycle()).thenReturn(300);
        s.equip(ItemID.EMBERLIGHT, 4).playerAnim(AnimationData.MELEE_SCIM_SLASH).tick();
        assertEquals(3, underTest.attackDelayHoldoffTicks);
        when(mockedClient.getGameCycle()).thenReturn(320); // cyclesSinceTick == 20 > 15
        s.render(); // marks pending + waitForTick, returns 0 on current tick (does NOT decrement holdoff)
        assertEquals(3, underTest.attackDelayHoldoffTicks);
        // Next tick decrements holdoff naturally (3 -> 2), then deferred crash speeds it up (2 -> 1)
        when(mockedClient.getGameCycle()).thenReturn(330);
        s.clearAnim().tick();
        assertEquals(2, underTest.attackDelayHoldoffTicks);
        s.render();
        assertEquals(1, underTest.attackDelayHoldoffTicks);

        // Once Mark of Darkness expires, shadow crash returns 0
        s.clearAnim().ticks(5);
        clock.advance(Duration.ofMinutes(10));
        assertEquals(0, underTest.getVariableSpeed().shadowCrash.onRender(mockedClient, false));
    }

    @Test
    public void purgingStaffSpecReducesCooldownByTwoOnVoidFlareKill() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(YAMA_REGION).tick();
        NPC yama = s.spawnNpc(NpcID.YAMA);
        when(yama.getAnimation()).thenReturn(-1);

        NPC flare = s.mockNpc(NpcID.YAMA_VOIDFLARE, "Void flare");
        s.equip(ItemID.PURGING_STAFF)
                .spellbook(3) // ARCEUUS
                .targetNpc(flare)
                .specEnergy(1000)
                .tick();

        // Partial hit (90 damage < 138 P1 HP) with spec -> normal 5t
        s.specEnergy(750)
                .fakeXp(Skill.HITPOINTS, 120) // 120 * 3/4 = 90 damage
                .playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE)
                .tick();
        assertEquals(5, underTest.tickPeriod);
        s.clearAnim().ticks(5);

        // Killing blow (60 damage, total 150 >= 138) with -250 spec -> 5 - 2 = 3t
        s.specEnergy(500)
                .fakeXp(Skill.HITPOINTS, 80) // 80 * 3/4 = 60 damage
                .playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE)
                .tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Wrong spellbook (STANDARD) does not reduce speed even on kill
        NPC flare2 = s.mockNpc(NpcID.YAMA_VOIDFLARE, "Void flare");
        s.targetNpc(flare2)
                .spellbook(0)
                .specEnergy(250)
                .fakeXp(Skill.HITPOINTS, 200)
                .playerAnim(AnimationData.MAGIC_STANDARD_SURGE_STAFF)
                .tick();
        assertEquals(5, underTest.tickPeriod);
    }

    @Test
    public void purgingStaffSpecRecomputesInRealTickThenXpDropOrder() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(YAMA_REGION).tick();
        NPC yama = s.spawnNpc(NpcID.YAMA);
        when(yama.getAnimation()).thenReturn(-1);

        NPC flare = s.mockNpc(NpcID.YAMA_VOIDFLARE, "Void flare");
        // Prior stale XP drop ensures tick-time damage is 0 (real in-combat state where HP XP was seen earlier)
        s.equip(ItemID.PURGING_STAFF)
                .spellbook(3) // ARCEUUS
                .targetNpc(flare)
                .fakeXp(Skill.HITPOINTS, 4)
                .specEnergy(1000)
                .ticks(3);

        // Hit 1: onGameTick fires first (0 dmg -> 5t), then FakeXpDrop arrives inside pre-attack window (90 dmg)
        s.specEnergy(750).playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE).tick();
        assertEquals(5, underTest.tickPeriod);
        s.fakeXp(Skill.HITPOINTS, 120); // 90 damage (48 HP left of 138)
        assertEquals(5, underTest.tickPeriod);
        // Advance through cooldown, marking rendered in DELAYED state just as the overlay does between attacks
        s.markRendered().clearAnim().tick().markRendered().ticks(4);

        // Hit 2 (killing blow): onGameTick fires first (0 dmg -> 5t), then FakeXpDrop arrives (60 dmg -> dead -> 3t!)
        s.specEnergy(500).playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE).tick();
        assertEquals(5, underTest.tickPeriod);
        s.fakeXp(Skill.HITPOINTS, 80); // 60 damage -> 48 - 60 <= 0 -> PurgingStaffSpec recomputes to 3t
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void purgingStaffSpecWithRealTickThenXpDropOrderDoesNotCorruptVoidFlareHp() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(YAMA_REGION).tick();
        NPC yama = s.spawnNpc(NpcID.YAMA);
        // Advance Yama to P3 (void flare HP = 69)
        when(yama.getAnimation()).thenReturn(YAMA_TRANSITION_ANIM);
        s.tick(); // P2
        s.ticks(20); // P3

        NPC flare = s.mockNpc(NpcID.YAMA_VOIDFLARE, "Void flare");
        s.equip(ItemID.PURGING_STAFF)
                .spellbook(3) // ARCEUUS
                .targetNpc(flare)
                .specEnergy(1000)
                .tick();

        // Real event order with no prior XP drop: onGameTick fires first (dmgDealt == -1),
        // then onFakeXpDrop arrives on the same tick inside inPreAttackWindow() with exact 69 dmg (92 HP XP)
        s.specEnergy(750).playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE).tick();
        assertEquals(5, underTest.tickPeriod);

        s.fakeXp(Skill.HITPOINTS, 92); // 92 * 3/4 = 69 damage -> exact kill on P3 void flare
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void purgingStaffSpecSameTickRecomputationDoesNotDoubleSubtractDamage() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(YAMA_REGION).tick();
        NPC yama = s.spawnNpc(NpcID.YAMA);
        when(yama.getAnimation()).thenReturn(-1);

        NPC flare = s.mockNpc(NpcID.YAMA_VOIDFLARE, "Void flare");
        s.equip(ItemID.PURGING_STAFF)
                .spellbook(3) // ARCEUUS
                .targetNpc(flare)
                .specEnergy(1000)
                .tick();

        // Hit 1 on P1 void flare (138 HP): 90 damage (120 HP XP) leaves 48 HP -> must stay 5t
        s.specEnergy(750).playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE).tick();
        assertEquals(5, underTest.tickPeriod);
        s.fakeXp(Skill.HITPOINTS, 120); // 90 dmg -> 48 HP left
        assertEquals(5, underTest.tickPeriod);

        // Second recomputation on the same tick (still inside inPreAttackWindow) must NOT double-subtract 90 dmg
        s.fakeXp(Skill.HITPOINTS, 120);
        assertEquals(5, underTest.tickPeriod);

        // Next attack (different tick) dealing exact remaining 48 damage (64 HP XP) kills the flare -> 3t
        s.markRendered().clearAnim().tick().markRendered().ticks(4);
        s.specEnergy(500).playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE).tick();
        assertEquals(5, underTest.tickPeriod);
        s.fakeXp(Skill.HITPOINTS, 64); // 64 * 3/4 = 48 dmg -> 48 - 48 == 0 -> dead -> 3t
        assertEquals(3, underTest.tickPeriod);
    }
}
