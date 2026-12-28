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
import static org.mockito.Mockito.when;

import com.attacktimer.AttackTimerMetronomePlugin.AttackState;
import net.runelite.api.NPC;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

public class DoomOfMokhaiotlTest extends IntegrationTests
{
    private static final int DOOM_DELVE_1 = 5269;
    private static final int DOOM_DELVE_5_PLUS = 14180;

    @Test
    public void larvaeWithDemonbaneWeaponOrSpellGrantsOneTickCooldownAndNoRenderOverwrite() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(DOOM_DELVE_1).equip(ItemID.EMBERLIGHT, 4).targetNpc(NpcID.DOM_DEMONIC_ENERGY_MELEE);

        s.playerAnim(AnimationData.MELEE_SCIM_SLASH).tick();
        assertEquals(1, underTest.tickPeriod);
        assertEquals(0, underTest.attackDelayHoldoffTicks);

        // Eye of Ayak on larvae also gives 1t cooldown
        s.clearAnim().tick();
        s.equip(ItemID.EYE_OF_AYAK, 3).playerAnim(AnimationData.MAGIC_EYE_OF_AYAK).tick();
        assertEquals(1, underTest.tickPeriod);

        // Arceuus demonbane spell on larvae gives 1t cooldown
        s.clearAnim().tick();
        s.equip(ItemID.PURGING_STAFF)
                .spellbook(3) // ARCEUUS
                .playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE)
                .tick();
        assertEquals(1, underTest.tickPeriod);

        // While already on 5t cooldown, onRender with demonbane on larvae does NOT overwrite cooldown
        s.clearAnim().ticks(2);
        s.targetNpc(NpcID.DOM_BOSS).equip(ItemID.SCYTHE_OF_VITUR, 5).playerAnim(AnimationData.MELEE_SCYTHE).tick();
        s.markRendered();
        assertEquals(4, underTest.attackDelayHoldoffTicks);
        s.equip(ItemID.SCORCHING_BOW, 5)
                .targetNpc(NpcID.DOM_DEMONIC_ENERGY_RANGE)
                .playerAnim(AnimationData.RANGED_SHORTBOW)
                .render();
        assertEquals(4, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void larvaeWithNormalWeaponOverwritesExistingCooldownOnRender() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(DOOM_DELVE_5_PLUS);

        // Start a 5t attack on Doom and close pre-attack window so checkForLateWeaponSwaps cannot fire
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).targetNpc(NpcID.DOM_BOSS).playerAnim(AnimationData.MELEE_SCYTHE).tick();
        s.markRendered();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        // Attack larvae with 3t blowpipe while on cooldown -> DoomOfMokhaiotl.onRender overwrites holdoff to 3
        s.equip(ItemID.TOXIC_BLOWPIPE, 3)
                .targetNpc(NpcID.DOM_DEMONIC_ENERGY_RANGE)
                .playerAnim(AnimationData.RANGED_BLOWPIPE)
                .render();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(3, underTest.tickPeriod);
        assertEquals(3, underTest.attackDelayHoldoffTicks);

        // Debounced within 1 tick so repeated renders do not keep resetting
        s.markRendered().clearAnim().tick();
        assertEquals(2, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.RANGED_BLOWPIPE).render();
        assertEquals(2, underTest.attackDelayHoldoffTicks);

        // Once the 1-tick debounce expires (2+ ticks later), DoomOfMokhaiotl.onRender can trigger again
        s.clearAnim().tick();
        assertEquals(1, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.RANGED_BLOWPIPE).render();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(3, underTest.tickPeriod);
        assertEquals(3, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void volatileEarthWithDemonbaneStillIncursFullCooldownAndOverwritesOnRender() throws Exception
    {
        // Regression test for #200: Volatile earth has no demonbane no-cooldown exception
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(DOOM_DELVE_1);

        // Direct attack with Emberlight (4t) on Volatile Earth must be 4t, NOT 1t
        s.equip(ItemID.EMBERLIGHT, 4)
                .targetNpc(NpcID.DOM_SHOCKWAVE_PATH_NODE)
                .playerAnim(AnimationData.MELEE_SCIM_SLASH)
                .tick();
        assertEquals(4, underTest.tickPeriod);

        // While on 5t cooldown, hitting Volatile Earth with Emberlight overwrites cooldown to 4t
        s.clearAnim().ticks(5);
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).targetNpc(NpcID.DOM_BOSS).playerAnim(AnimationData.MELEE_SCYTHE).tick();
        assertEquals(4, underTest.attackDelayHoldoffTicks);
        s.clearAnim().tick();
        assertEquals(3, underTest.attackDelayHoldoffTicks);

        s.equip(ItemID.EMBERLIGHT, 4)
                .targetNpc(NpcID.DOM_SHOCKWAVE_PATH_NODE)
                .playerAnim(AnimationData.MELEE_SCIM_SLASH)
                .render();
        assertEquals(4, underTest.tickPeriod);
        assertEquals(4, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void doomShieldChargeMeleePunishOverwritesCooldownOncePerThirtyTicks() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(DOOM_DELVE_1);
        NPC doom = s.mockNpc(NpcID.DOM_BOSS, "Doom of Mokhaiotl");
        when(doom.getAnimation()).thenReturn(AnimationID.DOM_BEAM_CHARGE_LOOP);

        // Start a 5t attack
        s.equip(ItemID.TUMEKENS_SHADOW, 5).targetNpc(doom).playerAnim(AnimationData.MAGIC_TUMEKENS_SHADOW).tick();
        s.markRendered();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        // Ranged weapon during beam charge does NOT trigger melee punish overwrite
        s.equip(ItemID.TWISTED_BOW, 6)
                .weaponCategoryId(WeaponType.BOW.ordinal())
                .attackStyleIndex(0)
                .playerAnim(AnimationData.RANGED_SHORTBOW)
                .render();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        // Melee punish with 7t Crystal Halberd overwrites cooldown to 7t
        s.equip(ItemID.CRYSTAL_HALBERD, 7)
                .weaponCategoryId(WeaponType.POLEARM_CRYSTAL_HALBERD.ordinal())
                .attackStyleIndex(1)
                .playerAnim(AnimationData.MELEE_CRYSTAL_HALBERD_SPEC)
                .render();
        assertEquals(7, underTest.tickPeriod);
        assertEquals(7, underTest.attackDelayHoldoffTicks);

        // Debounced for 30 ticks so next render does not overwrite again
        s.markRendered().clearAnim().tick();
        assertEquals(6, underTest.attackDelayHoldoffTicks);
        s.equip(ItemID.SWIFT_BLADE, 3)
                .weaponCategoryId(WeaponType.SLASH_SWORD.ordinal())
                .attackStyleIndex(0)
                .playerAnim(AnimationData.MELEE_SCIM_SLASH)
                .render();
        assertEquals(6, underTest.attackDelayHoldoffTicks);

        // Once the 30-tick debounce expires (tick 32), melee shield punish triggers again
        s.clearAnim().ticks(30);
        s.equip(ItemID.TUMEKENS_SHADOW, 5).playerAnim(AnimationData.MAGIC_TUMEKENS_SHADOW).tick();
        s.markRendered();
        assertEquals(4, underTest.attackDelayHoldoffTicks);
        s.equip(ItemID.SWIFT_BLADE, 3)
                .weaponCategoryId(WeaponType.SLASH_SWORD.ordinal())
                .attackStyleIndex(0)
                .playerAnim(AnimationData.MELEE_SCIM_SLASH)
                .render();
        assertEquals(3, underTest.tickPeriod);
        assertEquals(3, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void outsideDoomRegionNothingTriggers() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(12345)
                .equip(ItemID.EMBERLIGHT, 4)
                .targetNpc(NpcID.DOM_DEMONIC_ENERGY_MELEE)
                .playerAnim(AnimationData.MELEE_SCIM_SLASH)
                .tick();
        assertEquals(4, underTest.tickPeriod);
    }
}
