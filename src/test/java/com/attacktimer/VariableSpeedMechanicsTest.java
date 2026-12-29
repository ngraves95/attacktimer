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

public class VariableSpeedMechanicsTest extends IntegrationTests
{
    @Test
    public void amoxliatlIceBlockIsOneTickWithMeleeOnly() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        // Region 5446 => regionX = 5446 >> 8 = 21 (x=1344..1407), regionY = 5446 & 0xFF = 70 (y=4480..4543)
        WorldPoint amoxPoint = new WorldPoint(1360, 4500, 0);
        assertEquals(5446, amoxPoint.getRegionID());

        s.playerLocation(amoxPoint)
                .targetNpc(NpcID.AMOXLIATL_ICE_BLOCK)
                .equip(ItemID.SCYTHE_OF_VITUR, 5)
                .weaponCategoryId(WeaponType.SCYTHE.ordinal())
                .attackStyleIndex(0);

        s.playerAnim(AnimationData.MELEE_SCYTHE).tick();
        assertEquals(1, underTest.tickPeriod);

        // Magic/ranged does NOT get 1t
        s.clearAnim().tick();
        s.equip(ItemID.TWISTED_BOW, 6)
                .weaponCategoryId(WeaponType.BOW.ordinal())
                .attackStyleIndex(0)
                .playerAnim(AnimationData.RANGED_SHORTBOW)
                .tick();
        assertEquals(6, underTest.tickPeriod);
    }

    @Test
    public void bloodMoonSetSpotAnimReducesAttackSpeedByOne() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.DUAL_MACUAHUITL, 4).playerAnim(AnimationData.MELEE_DUAL_MACUAHUITL);

        // Without spotanim -> 4t
        s.tick();
        assertEquals(4, underTest.tickPeriod);
        s.clearAnim().ticks(4);

        // With Blood Moon set proc spotanim -> 3t
        s.playerSpotAnim(SpotanimID.SPECIAL_DUAL_MACUAHUITL_SPOTANIM, true)
                .playerAnim(AnimationData.MELEE_DUAL_MACUAHUITL)
                .tick();
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void eyeOfAyakSpecIsFiveTicksWhileNormalIsThree() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.EYE_OF_AYAK, 3);

        s.playerAnim(AnimationData.MAGIC_EYE_OF_AYAK).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        s.playerAnim(AnimationData.MAGIC_EYE_OF_AYAK_SPEC).tick();
        assertEquals(5, underTest.tickPeriod);
    }

    @Test
    public void rapidAttackStyleReducesRangedWeaponsIncludingAscensionCrossbows() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ASCENSION_CROSSBOWS, 3)
                .weaponCategory(WeaponType.BOW.ordinal(), "Accurate", "Ranging", "Longrange");

        // Accurate (index 0) -> 3t
        s.attackStyleIndex(0).playerAnim(AnimationData.RANGED_ASCENSION_CROSSBOW_LEFT).tick();
        assertEquals(3, underTest.tickPeriod);
        s.clearAnim().ticks(3);

        // Rapid (index 1, style RANGING) -> 2t
        s.attackStyleIndex(1).playerAnim(AnimationData.RANGED_ASCENSION_CROSSBOW_RIGHT).tick();
        assertEquals(2, underTest.tickPeriod);
        s.clearAnim().ticks(2);

        // Manual casting on index 1 does NOT get rapid reduction
        s.spellbook(0).playerAnim(AnimationData.MAGIC_STANDARD_SURGE_STAFF).tick();
        assertEquals(5, underTest.tickPeriod);
    }

    @Test
    public void redKerisSpecAddsFourTicksOnlyWhenDamageLands() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.KERIS_PARTISAN_CORRUPTION, 4).specEnergy(1000).tick();

        // Splash (0 damage) with -750 spec -> stays 4t
        s.specEnergy(250).playerAnim(AnimationData.MELEE_RED_KERIS_SPEC).tick();
        assertEquals(4, underTest.tickPeriod);
        s.clearAnim().ticks(4);

        // Hit (damage > 0) with -750 spec -> 4 + 4 = 8t
        s.specEnergy(1000).tick();
        s.specEnergy(250)
                .fakeXp(Skill.HITPOINTS, 40)
                .playerAnim(AnimationData.MELEE_RED_KERIS_SPEC)
                .tick();
        assertEquals(8, underTest.tickPeriod);
    }

    @Test
    public void scurriusBoneWeaponsAreOneTickInsideArenaBoundsOnly() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        // Region 13210 => x=3264..3327, y=9856..9919; Scurrius box is x=[3290,3307], y=[9859,9876]
        WorldPoint insideBox = new WorldPoint(3298, 9868, 0);
        WorldPoint outsideBox = new WorldPoint(3280, 9868, 0);
        assertEquals(13210, insideBox.getRegionID());

        s.playerLocation(insideBox)
                .targetNpc(NpcID.RAT_BOSS_GIANT_RAT)
                .equip(ItemID.RAT_BONE_MACE, 4)
                .playerAnim(AnimationData.MELEE_MACE_STAB)
                .tick();
        assertEquals(1, underTest.tickPeriod);

        // Bone bow inside box -> 1t
        s.clearAnim().tick();
        s.equip(ItemID.RAT_BONE_BOW, 4).playerAnim(AnimationData.RANGED_SHORTBOW).tick();
        assertEquals(1, underTest.tickPeriod);

        // Bone staff inside box -> 1t
        s.clearAnim().tick();
        s.equip(ItemID.RAT_BONE_STAFF, 4).playerAnim(AnimationData.MELEE_GENERIC_SLASH).tick();
        assertEquals(1, underTest.tickPeriod);

        // Outside bounding box -> normal 4t
        s.clearAnim().tick();
        s.playerLocation(outsideBox).equip(ItemID.RAT_BONE_MACE, 4).playerAnim(AnimationData.MELEE_MACE_STAB).tick();
        assertEquals(4, underTest.tickPeriod);
    }

    @Test
    public void tombsOfAmascutWardenSkullsAreOneTickWithMeleeOnly() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.targetNpc(NpcID.WARDENS_P3_ORB_BLUE)
                .equip(ItemID.GHRAZI_RAPIER, 4)
                .weaponCategoryId(WeaponType.STAB_SWORD.ordinal())
                .attackStyleIndex(0)
                .playerAnim(AnimationData.MELEE_GHAZI_RAPIER_STAB)
                .tick();
        assertEquals(1, underTest.tickPeriod);

        // Non-melee stays normal speed
        s.clearAnim().tick();
        s.equip(ItemID.TWISTED_BOW, 6)
                .weaponCategoryId(WeaponType.BOW.ordinal())
                .attackStyleIndex(0)
                .playerAnim(AnimationData.RANGED_SHORTBOW)
                .tick();
        assertEquals(6, underTest.tickPeriod);
    }
}
