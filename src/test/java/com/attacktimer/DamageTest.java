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
import static org.mockito.Mockito.mock;

import com.attacktimer.VariableSpeed.State.TickCount;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.events.FakeXpDrop;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import org.junit.Before;
import org.junit.Test;

public class DamageTest
{
    private Damage damage;
    private TickCount tc;
    private Client client;

    @Before
    public void setUp()
    {
        damage = new Damage();
        tc = new TickCount();
        client = mock(Client.class);
    }

    @Test
    public void emptyReturnsMinusOne()
    {
        assertEquals(-1, damage.compute(tc));
    }

    @Test
    public void nonHitpointsSkillsAreIgnored()
    {
        assertFalse(damage.onXpDrop(new StatChanged(Skill.ATTACK, 1000, 99, 99), tc));
        assertFalse(damage.onXpDrop(new FakeXpDrop(Skill.MAGIC, 100), tc));
        assertEquals(-1, damage.compute(tc));
    }

    @Test
    public void statChangedDeltaComputesThreeFourthsDamage()
    {
        assertTrue(damage.onXpDrop(new StatChanged(Skill.HITPOINTS, 1000, 99, 99), tc));
        tc.onGameTick(client, new GameTick());
        // +40 HP XP => 40 * 3/4 = 30 damage
        assertTrue(damage.onXpDrop(new StatChanged(Skill.HITPOINTS, 1040, 99, 99), tc));
        assertEquals(30, damage.compute(tc));
    }

    @Test
    public void fakeXpDropComputesDirectDamageWithoutPriorBaseline()
    {
        // 60 HP XP => 60 * 3/4 = 45 damage
        assertTrue(damage.onXpDrop(new FakeXpDrop(Skill.HITPOINTS, 60), tc));
        assertEquals(45, damage.compute(tc));
    }

    @Test
    public void staleXpDropBeyondOneTickReturnsZero()
    {
        damage.onXpDrop(new FakeXpDrop(Skill.HITPOINTS, 40), tc);
        assertEquals(30, damage.compute(tc));

        // 1 tick later: still within 1 tick
        tc.onGameTick(client, new GameTick());
        assertEquals(30, damage.compute(tc));

        // 2 ticks later: treated as a 0-hit / stale
        tc.onGameTick(client, new GameTick());
        assertEquals(0, damage.compute(tc));
    }

    @Test
    public void onTickPrunesHistoryAndResetClearsState()
    {
        for (int i = 1; i <= 10; i++)
        {
            tc.onGameTick(client, new GameTick());
            damage.onXpDrop(new StatChanged(Skill.HITPOINTS, i * 20, 99, 99), tc);
            damage.onTick();
            assertTrue(damage.getHpExpHistorySize() <= 5);
            assertTrue(damage.getTickHistorySize() <= 5);
        }
        assertEquals(5, damage.getHpExpHistorySize());
        assertEquals(5, damage.getTickHistorySize());
        // Last delta is 20 HP XP => 15 damage
        assertEquals(15, damage.compute(tc));

        damage.reset();
        assertEquals(0, damage.getHpExpHistorySize());
        assertEquals(0, damage.getTickHistorySize());
        assertEquals(-1, damage.compute(tc));
    }
}
