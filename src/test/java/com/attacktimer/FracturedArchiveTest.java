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

import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;
import org.junit.Test;

public class FracturedArchiveTest extends IntegrationTests
{
    @Test
    public void obligatorSpeedsForNormalMultihitAndStyleFallback() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.OBLIGATOR, 5)
                .weaponCategory(10, "Accurate", "Aggressive", "Defensive");

        // Normal smash (male & female) -> 3t
        assertEquals(3, attackSpeed.compute(
                mockedClient, AnimationData.MELEE_OBLIGATOR, Spellbook.STANDARD, mockedItemManager, false));
        assertEquals(3, attackSpeed.compute(
                mockedClient, AnimationData.MELEE_OBLIGATOR_FEMALE, Spellbook.STANDARD, mockedItemManager, false));

        // Multihit thrust (male & female) -> 5t
        assertEquals(5, attackSpeed.compute(
                mockedClient, AnimationData.MELEE_OBLIGATOR_MULTIHIT, Spellbook.STANDARD, mockedItemManager, false));
        assertEquals(5, attackSpeed.compute(
                mockedClient, AnimationData.MELEE_OBLIGATOR_MULTIHIT_FEMALE, Spellbook.STANDARD, mockedItemManager, false));

        // Masked animation fallback (e.g. thrall cast) infers from attack style
        s.equip(ItemID.OBLIGATOR_UNCHARGED, 5).attackStyleIndex(0); // ACCURATE
        assertEquals(3, attackSpeed.compute(
                mockedClient, null, Spellbook.STANDARD, mockedItemManager, false));

        s.attackStyleIndex(1); // AGGRESSIVE
        assertEquals(5, attackSpeed.compute(
                mockedClient, null, Spellbook.STANDARD, mockedItemManager, false));
    }

    @Test
    public void zoryaSpecBuffsNextThreeAttacksAndMissDoesNotBuff() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ZORYAS_TOME, 3);

        // Normal attack is 3t
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Missed spec (0 damage / no XP) does not buff
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Landed spec (damage > 0) is itself 3t, then next 3 attacks are 2t
        s.fakeXp(Skill.HITPOINTS, 40).playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        for (int i = 0; i < 3; i++)
        {
            s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
            assertEquals("Buffed attack #" + (i + 1) + " should be 2t", 2, underTest.tickPeriod);
            s.clearAnim().ticks(2);
        }

        // 4th attack returns to 3t
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void zoryaTwoConsecutiveLandedSpecsStackToFiveBuffedAttacks() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ZORYAS_TOME, 3);

        // 1st spec lands -> 3t, queues 3 buffed attacks
        s.fakeXp(Skill.HITPOINTS, 40).playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // 2nd spec lands while buffed -> 2t (uses 1, adds 3 -> 5 remaining)
        s.fakeXp(Skill.HITPOINTS, 40).playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC_FEMALE).tick();
        assertEquals(2, underTest.tickPeriod);
        s.clearAnim().ticks(2);

        for (int i = 0; i < 5; i++)
        {
            s.playerAnim(AnimationData.MAGIC_ZORYA_TOME_FEMALE).tick();
            assertEquals("Stacked buffed attack #" + (i + 1) + " should be 2t", 2, underTest.tickPeriod);
            s.clearAnim().ticks(2);
        }

        // 6th attack is unbuffed 3t
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void zoryaRecomputationOnSameTickDoesNotDoubleConsumeBuff() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ZORYAS_TOME, 3);

        // Spec starts on tick 1 without XP yet, then XP arrives on same tick in pre-attack window
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC).tick();
        assertEquals(3, underTest.tickPeriod);
        s.fakeXp(Skill.HITPOINTS, 40);
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Next attack recomputed twice on same tick should still leave 2 buffed attacks remaining
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(2, underTest.tickPeriod);
        s.fakeXp(Skill.HITPOINTS, 20);
        assertEquals(2, underTest.tickPeriod);
        s.clearAnim().ticks(2);

        // 2nd and 3rd buffed attacks still 2t
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(2, underTest.tickPeriod);
        s.clearAnim().ticks(2);

        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(2, underTest.tickPeriod);
    }

    @Test
    public void zoryaBuffProcsOnCombatDummyAndExpiresAfterFiftyTicksOrTeleport() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ZORYAS_TOME, 3).targetNpc(NpcID.POH_COMBAT_DUMMY_UPGRADED_NPC);

        // Combat dummy grants 0 XP, still activates buff
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Attack after 40 ticks still buffed (2t) and refreshes the 50-tick timer
        s.ticks(37).playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(2, underTest.tickPeriod);
        s.clearAnim().ticks(2);

        // Wait 51 ticks -> buff expires back to 3t
        s.ticks(51).playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Re-proc on dummy, then teleport (>2 tiles) -> buff immediately expires
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        s.playerLocation(new WorldPoint(3250, 3250, 0)).tick();
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void zoryaNullAnimationFallbackUsesSpecDeltaWithinOneTick() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ZORYAS_TOME_UNCHARGED, 3);

        // Spec energy drains 1000 -> 500 (-500) on tick 1 with null AnimationData (-1) + standard spotanim
        // Exercises the curAnimation == null guard and spec-delta fallback in FracturedArchive.apply
        s.specEnergy(1000).tick();
        s.specEnergy(500)
                .fakeXp(Skill.HITPOINTS, 40)
                .clearAnim()
                .playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM, true)
                .tick();
        assertEquals(3, underTest.tickPeriod);
        s.playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM, false).ticks(3);

        // Next 3 attacks are 2t (buffed), and stale spec delta (>1 tick old) does NOT re-grant spec buff
        for (int i = 0; i < 3; i++)
        {
            s.fakeXp(Skill.HITPOINTS, 40)
                    .clearAnim()
                    .playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM, true)
                    .tick();
            assertEquals("Buffed attack #" + (i + 1) + " should be 2t", 2, underTest.tickPeriod);
            s.playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM, false).ticks(2);
        }

        // 4th attack must be 3t, proving stale -500 delta did not keep re-proccing
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void zoryaSpecSpotAnimFallbackWorksWithoutSpecEnergyDelta() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ZORYAS_TOME, 3);

        // No spec energy varp change; spec detected solely via VFX_ZORYA_TOME_SPEC_SPOTANIM with null animation
        s.fakeXp(Skill.HITPOINTS, 40)
                .clearAnim()
                .playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM, true)
                .tick();
        assertEquals(3, underTest.tickPeriod);
        s.playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM, false).ticks(3);

        // Next attack is buffed 2t; also verify female spec spotanim while masked by thrall animation stacks
        s.fakeXp(Skill.HITPOINTS, 40)
                .playerAnim(AnimationData.SUMMON_THRALL)
                .playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM_FEMALE, true)
                .tick();
        assertEquals(2, underTest.tickPeriod);
        s.clearAnim().playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM_FEMALE, false).ticks(2);

        for (int i = 0; i < 5; i++)
        {
            s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
            assertEquals("Stacked attack #" + (i + 1) + " should be 2t", 2, underTest.tickPeriod);
            s.clearAnim().ticks(2);
        }

        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
    }
}
