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
import static org.junit.Assert.assertTrue;

import net.runelite.api.events.SoundEffectPlayed;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class AttackSpeedTest extends IntegrationTests
{
    @Test
    public void poweredStavesAttackAtFourTicksIncludingWalkMerge() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.SANGUINESTI_STAFF);
        assertEquals(4, attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_STANDARD_WAVE_STAFF, Spellbook.STANDARD, mockedItemManager, false));
        assertTrue(attackSpeed.isUsingMagic());

        // Gauntlet staff with WalkMerge animation on Ancients spellbook (#184)
        s.equip(ItemID.GAUNTLET_MAGIC_T3_HM);
        SoundEffectPlayed shadowSound = new SoundEffectPlayed(null);
        shadowSound.setSoundId(178); // ANCIENT_SHADOW_SPELL
        attackSpeed.onSoundEffectPlayed(mockedClient, shadowSound);
        assertEquals(4, attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_STANDARD_WAVE_STAFF_WALK, Spellbook.ANCIENT, mockedItemManager, false));
        assertTrue(attackSpeed.isUsingMagic());

        // Harmonised nightmare staff on standard surge walk-merge
        s.equip(ItemID.NIGHTMARE_STAFF_HARMONISED);
        assertEquals(4, attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_STANDARD_SURGE_STAFF_WALK, Spellbook.STANDARD, mockedItemManager, false));
    }

    @Test
    public void eyeOfAyakWithAncientsAndShadowSoundIsNotMistakenForManualCast() throws Exception
    {
        // Regression test for #181/#165/#126/#184: Eye of Ayak reuses sound 178 (shadow spell)
        // and has a null spellbook in AnimationData; must stay 3t instead of 5t manual cast.
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.EYE_OF_AYAK, 3);
        s.sound(178);

        int speed = attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_EYE_OF_AYAK, Spellbook.ANCIENT, mockedItemManager, false);
        assertEquals(3, speed);
        assertFalse(attackSpeed.isUsingMagic());
    }

    @Test
    public void manualCastingUsesFiveTicksOrSixForTwinflame() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.KODAI_WAND);

        assertEquals(5, attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_ANCIENT_MULTI_TARGET, Spellbook.ANCIENT, mockedItemManager, false));
        assertTrue(attackSpeed.isUsingMagic());

        // Twinflame staff is 6t when manually/auto-casting standard spells
        s.equip(ItemID.TWINFLAME_STAFF);
        assertEquals(6, attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_STANDARD_WAVE_STAFF, Spellbook.STANDARD, mockedItemManager, false));
        assertTrue(attackSpeed.isUsingMagic());
    }

    @Test
    public void manualCastingViaSoundEffectFallbackWhenAnimationIsNull() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.TOXIC_BLOWPIPE, 3);
        s.sound(171); // ANCIENT_ICE_SPELL on current tick (0)

        assertEquals(5, attackSpeed.compute(
                mockedClient, null, Spellbook.ANCIENT, mockedItemManager, false));
        assertTrue(attackSpeed.isUsingMagic());

        // Wrong spellbook ignores the sound
        assertEquals(3, attackSpeed.compute(
                mockedClient, null, Spellbook.STANDARD, mockedItemManager, false));
        assertFalse(attackSpeed.isUsingMagic());
    }

    @Test
    public void sailingCannonUsesSevenTicksRegardlessOfEquippedWeapon() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.ABYSSAL_WHIP);

        assertEquals(7, attackSpeed.compute(
                mockedClient, AnimationData.SAILING_CANNON_ATTACK, Spellbook.STANDARD, mockedItemManager, false));
        assertFalse(attackSpeed.isUsingMagic());
    }

    @Test
    public void clearUsingMagicResetsFlag() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();
        s.equip(ItemID.SANGUINESTI_STAFF);
        attackSpeed.compute(
                mockedClient, AnimationData.MAGIC_STANDARD_WAVE_STAFF, Spellbook.STANDARD, mockedItemManager, false);
        assertTrue(attackSpeed.isUsingMagic());

        attackSpeed.clearUsingMagic();
        assertFalse(attackSpeed.isUsingMagic());
    }

    @Test
    public void starterStaffUnknownAnimationDoesNotThrowNpeAndAttacksAtFourTicks() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        AttackSpeed attackSpeed = underTest.getAttackSpeed();

        // End-to-end through onGameTick with DEADMAN_STARTER_STAFF (animations == null in PoweredStaves)
        s.equip(ItemID.DEADMAN_STARTER_STAFF)
                .playerAnim(AnimationData.MAGIC_STANDARD_STRIKE_BOLT_BLAST_STAFF)
                .tick();
        assertEquals(4, underTest.tickPeriod);
        assertTrue(attackSpeed.isUsingMagic());

        // Second starter staff ID (DEADMAN_APOCALYPSE_STAFF)
        s.clearAnim().ticks(4);
        s.equip(ItemID.DEADMAN_APOCALYPSE_STAFF)
                .playerAnim(AnimationData.MAGIC_STANDARD_WAVE_STAFF)
                .tick();
        assertEquals(4, underTest.tickPeriod);
        assertTrue(attackSpeed.isUsingMagic());

        // Null animation does not match getPoweredStaves and falls back cleanly to weapon speed
        s.equip(ItemID.DEADMAN_STARTER_STAFF, 4);
        assertEquals(4, attackSpeed.compute(
                mockedClient, null, Spellbook.STANDARD, mockedItemManager, false));
        assertFalse(attackSpeed.isUsingMagic());

        // Known-animation powered staff (5t melee) with non-matching melee animation falls back to melee speed
        s.equip(ItemID.NIGHTMARE_STAFF_HARMONISED, 5);
        assertEquals(5, attackSpeed.compute(
                mockedClient, AnimationData.MELEE_STAFF_CRUSH_3, Spellbook.STANDARD, mockedItemManager, false));
        assertFalse(attackSpeed.isUsingMagic());
    }
}
