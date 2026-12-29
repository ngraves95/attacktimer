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
import static org.mockito.Mockito.when;

import net.runelite.api.NPC;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import org.junit.Test;

public class MaggotKingTest extends IntegrationTests
{
    private static final int MAGGOT_KING_REGION = 11645;

    @Test
    public void flyingLarvaeWithStandardBowOverwritesCooldownAndDebounces() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(MAGGOT_KING_REGION);

        // Start a 5t cooldown on boss
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).playerAnim(AnimationData.MELEE_SCYTHE).tick();
        s.markRendered();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        NPC larvae = s.mockNpc(NpcID.UR_MAGGOT_LARVAE, "Ur-maggot larvae");
        when(larvae.getAnimation()).thenReturn(AnimationID.UR_MAGGOT_LARVAE_FLY);

        // Non-standard bow (crossbow) does not overwrite
        s.equip(ItemID.ASCENSION_CROSSBOWS, 3)
                .targetNpc(larvae)
                .playerAnim(AnimationData.RANGED_RUNE_CROSSBOW)
                .render();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        // Grounded larvae does not overwrite
        when(larvae.getAnimation()).thenReturn(-1);
        s.equip(ItemID.MAGIC_SHORTBOW, 4)
                .playerAnim(AnimationData.RANGED_SHORTBOW)
                .render();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        // Flying larvae + standard bow overwrites cooldown to bow's speed (4t)
        when(larvae.getAnimation()).thenReturn(AnimationID.UR_MAGGOT_LARVAE_FLY);
        s.render();
        assertEquals(4, underTest.tickPeriod);
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        // Debounced within 1 tick
        s.clearAnim().tick();
        assertEquals(3, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.RANGED_SHORTBOW).render();
        assertEquals(3, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void stickyAcidAndScreechChatMessagesAddAttackDelay() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);

        s.chat("The sticky acid hampers your ability to attack!");
        assertEquals(1, underTest.pendingEatDelayTicks);

        s.chat("@mes_hl_red@The Maggot King's screech disrupts your concentration!");
        assertEquals(4, underTest.pendingEatDelayTicks);

        s.chat("<col=ff0000>The Maggot King's screech disrupts your concentration!</col>");
        assertEquals(7, underTest.pendingEatDelayTicks);

        s.chat("Unrelated game message.");
        assertEquals(7, underTest.pendingEatDelayTicks);
    }

    @Test
    public void outsideMaggotKingRegionDoesNotOverwriteCooldown() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.regions(9999).equip(ItemID.SCYTHE_OF_VITUR, 5).playerAnim(AnimationData.MELEE_SCYTHE).tick();
        s.markRendered();
        assertEquals(4, underTest.attackDelayHoldoffTicks);

        NPC larvae = s.mockNpc(NpcID.UR_MAGGOT_LARVAE, "Ur-maggot larvae");
        s.equip(ItemID.MAGIC_SHORTBOW, 4).targetNpc(larvae).playerAnim(AnimationData.RANGED_SHORTBOW).render();
        assertEquals(4, underTest.attackDelayHoldoffTicks);
    }
}
