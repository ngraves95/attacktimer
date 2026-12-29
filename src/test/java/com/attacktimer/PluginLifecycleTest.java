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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.verify;

import com.attacktimer.AttackTimerMetronomePlugin.AttackState;
import com.google.inject.Guice;
import com.google.inject.testing.fieldbinder.BoundFieldModule;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.events.ConfigChanged;
import org.junit.Test;

public class PluginLifecycleTest extends IntegrationTests
{
    @Test
    public void startUpAndShutDownManageAllOverlaysAndResetState() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        verify(mockedOverlayManager).add(mockedOverlay);
        verify(mockedOverlayManager).add(mockedBarOverlayAboveScene);
        verify(mockedOverlayManager).add(mockedBarOverlayUnderWidgets);
        verify(mockedOverlayManager).add(mockedBarOverlayAboveWidgets);

        // 1. Proc Zorya's tome 2t buff in VariableSpeed
        s.equip(ItemID.ZORYAS_TOME, 3)
                .fakeXp(Skill.HITPOINTS, 40)
                .playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC)
                .tick();
        s.clearAnim().ticks(3);

        // 2. Perform a manual cast with Kodai after queuing an eat (applies eat delay into addedDelayTicks,
        //    leaves Zorya buff queued, and sets isUsingMagic=true, dmgDealt=30), then queue a second pending eat
        s.chat("You eat the shark.");
        s.equip(ItemID.KODAI_WAND)
                .spellbook(0)
                .fakeXp(Skill.HITPOINTS, 40)
                .playerAnim(AnimationData.MAGIC_STANDARD_SURGE_STAFF)
                .tick();
        s.markRendered().chat("You eat the shark.");

        // Assert every field is non-default right BEFORE shutDown() so post-shutDown assertions are non-vacuous
        assertTrue(underTest.isTrackingLostTicks());
        assertEquals(5, underTest.tickPeriod);
        assertEquals(8, underTest.getCooldownLength()); // tickPeriod (5) + addedDelayTicks (3)
        assertEquals(7, underTest.attackDelayHoldoffTicks);
        assertEquals(3, underTest.pendingEatDelayTicks);
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.renderedState);
        assertEquals(30, underTest.getAttackSpeed().getDmgDealt());
        assertTrue(underTest.getAttackSpeed().isUsingMagic());

        underTest.shutDown();
        verify(mockedOverlayManager).remove(mockedOverlay);
        verify(mockedOverlayManager).remove(mockedBarOverlayAboveScene);
        verify(mockedOverlayManager).remove(mockedBarOverlayUnderWidgets);
        verify(mockedOverlayManager).remove(mockedBarOverlayAboveWidgets);
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        assertEquals(0, underTest.tickPeriod);
        assertEquals(0, underTest.getCooldownLength());
        assertEquals(0, underTest.pendingEatDelayTicks);
        assertSame(AttackState.NOT_ATTACKING, underTest.attackState);
        assertSame(AttackState.NOT_ATTACKING, underTest.renderedState);
        assertEquals(-1, underTest.getAttackSpeed().getDmgDealt());
        assertFalse(underTest.getAttackSpeed().isUsingMagic());
        assertFalse(underTest.isTrackingLostTicks());
        // Verify shutDown() itself cleared VariableSpeed state (Zorya buff is gone before startUp() runs)
        s.equip(ItemID.ZORYAS_TOME, 3);
        assertEquals(3, underTest.getAttackSpeed().compute(
                mockedClient, AnimationData.MAGIC_ZORYA_TOME, Spellbook.STANDARD, mockedItemManager, false));

        // Re-enabling plugin starts cleanly
        underTest.startUp();
        s.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(3, underTest.tickPeriod);
    }

    @Test
    public void twoPluginInstancesDoNotShareState() throws Exception
    {
        // Create and start two independent plugin instances BEFORE mutating either one
        AttackTimerMetronomePlugin pluginA = Guice.createInjector(BoundFieldModule.of(this))
                .getInstance(AttackTimerMetronomePlugin.class);
        AttackTimerMetronomePlugin pluginB = Guice.createInjector(BoundFieldModule.of(this))
                .getInstance(AttackTimerMetronomePlugin.class);

        CombatScenario scenarioA = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, pluginA);
        pluginB.startUp();

        // Mutate VariableSpeed (Zorya buff), AttackSpeed (dmgDealt, isUsingMagic), and plugin state in pluginA
        scenarioA.equip(ItemID.ZORYAS_TOME, 3)
                .fakeXp(Skill.HITPOINTS, 40)
                .playerAnim(AnimationData.MAGIC_ZORYA_TOME_SPEC)
                .tick();
        assertEquals(3, pluginA.tickPeriod);
        assertEquals(30, pluginA.getAttackSpeed().getDmgDealt());
        scenarioA.clearAnim().ticks(3);
        scenarioA.playerAnim(AnimationData.MAGIC_ZORYA_TOME).tick();
        assertEquals(2, pluginA.tickPeriod); // pluginA has active Zorya 2t buff
        // Also set isUsingMagic=true on pluginA via a manual cast
        scenarioA.clearAnim().ticks(2);
        scenarioA.equip(ItemID.KODAI_WAND)
                .spellbook(0)
                .playerAnim(AnimationData.MAGIC_STANDARD_SURGE_STAFF)
                .tick();
        assertTrue(pluginA.getAttackSpeed().isUsingMagic());

        // Without calling startUp() or reset() on pluginB, verify pluginB is completely unaffected
        assertSame(AttackState.NOT_ATTACKING, pluginB.attackState);
        assertEquals(-1, pluginB.getAttackSpeed().getDmgDealt());
        assertFalse(pluginB.getAttackSpeed().isUsingMagic());
        scenarioA.equip(ItemID.ZORYAS_TOME, 3).playerAnim(AnimationData.MAGIC_ZORYA_TOME);
        pluginB.onGameTick(new GameTick());
        assertEquals(3, pluginB.tickPeriod);
    }

    @Test
    public void onInteractingChangedTriggersInstantAttackAndIgnoresWhenAlreadyDelayed() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        NPC target = s.mockNpc(100, "Goblin");
        s.equip(ItemID.ABYSSAL_WHIP, 4)
                .targetNpc(target)
                .playerAnim(AnimationData.MELEE_ABYSSAL_WHIP);

        // Instant attack while NOT_ATTACKING sets DELAYED_FIRST_TICK and applies pending eats
        s.chat("You eat the shark.");
        underTest.onInteractingChanged(new InteractingChanged(s.player, target));
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(4, underTest.tickPeriod);
        assertEquals(7, underTest.attackDelayHoldoffTicks); // 4 + 3 eat delay
        assertEquals(0, underTest.pendingEatDelayTicks);

        // Switching target while already delayed does NOT reset cooldown
        NPC secondTarget = s.mockNpc(101, "Hobgoblin");
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).targetNpc(secondTarget);
        underTest.onInteractingChanged(new InteractingChanged(s.player, secondTarget));
        assertEquals(4, underTest.tickPeriod);
        assertEquals(7, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void checkForLateWeaponSwapsOnlyRecomputesInsidePreAttackWindow() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        // Attack starts with 4t whip -> DELAYED_FIRST_TICK, renderedState still NOT_ATTACKING
        s.equip(ItemID.ABYSSAL_WHIP, 4).playerAnim(AnimationData.MELEE_ABYSSAL_WHIP).tick();
        assertEquals(4, underTest.tickPeriod);
        assertEquals(3, underTest.attackDelayHoldoffTicks);

        // Swap to 5t scythe before overlay renders -> recomputes to 5t
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).render();
        assertEquals(5, underTest.tickPeriod);
        assertEquals(5, underTest.attackDelayHoldoffTicks);

        // Once rendered, swapping weapons again does NOT recompute
        s.markRendered().equip(ItemID.TOXIC_BLOWPIPE, 3).render();
        assertEquals(5, underTest.tickPeriod);
        assertEquals(5, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void postRenderXpDropsOnNextTickDoNotRecomputeOrExtendCooldown() throws Exception
    {
        // Regression test for Issue #142 / PR #144: on Tick T+1 before onGameTick runs, attackState is still
        // DELAYED_FIRST_TICK while renderedState == DELAYED_FIRST_TICK. A Hitpoints StatChanged (brew/regen/
        // delayed hit) or FakeXpDrop must not call performAttack(), overwrite tickPeriod, or add +1 tick.
        final CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.KERIS_PARTISAN_CORRUPTION, 4)
                .specEnergy(1000)
                .statXp(Skill.HITPOINTS, 1000)
                .tick();

        // Tick T: StatChanged (+40 HP XP -> 30 dmg) arrives during packet processing BEFORE onGameTick -> 8t
        s.specEnergy(250)
                .statXp(Skill.HITPOINTS, 1040)
                .playerAnim(AnimationData.MELEE_RED_KERIS_SPEC)
                .tick();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(8, underTest.tickPeriod);
        assertEquals(7, underTest.attackDelayHoldoffTicks);

        // Tick T overlay renders -> closes pre-attack window
        s.markRendered();

        // Tick T+1 pre-GameTick: swap to 5t Scythe (spurious recompute would yield 5 + 4 = 9t, distinct from
        // both tickPeriod=8 and holdoff=7) and verify neither StatChanged nor FakeXpDrop recomputes or extends holdoff
        s.equip(ItemID.SCYTHE_OF_VITUR, 5).statXp(Skill.HITPOINTS, 5000);
        assertEquals(8, underTest.tickPeriod);
        assertEquals(7, underTest.attackDelayHoldoffTicks);

        s.fakeXp(Skill.HITPOINTS, 40);
        assertEquals(8, underTest.tickPeriod);
        assertEquals(7, underTest.attackDelayHoldoffTicks);
    }

    @Test
    public void gameStateAndConfigChangesResetExpectedState() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(ItemID.ABYSSAL_WHIP, 4).playerAnim(AnimationData.MELEE_ABYSSAL_WHIP).tick();
        assertTrue(underTest.isTrackingLostTicks());

        // LOGGED_IN keeps tracking active
        GameStateChanged loggedIn = new GameStateChanged();
        loggedIn.setGameState(GameState.LOGGED_IN);
        underTest.onGameStateChanged(loggedIn);
        assertTrue(underTest.isTrackingLostTicks());

        // LOADING clears lost-tick tracking
        GameStateChanged loading = new GameStateChanged();
        loading.setGameState(GameState.LOADING);
        underTest.onGameStateChanged(loading);
        assertFalse(underTest.isTrackingLostTicks());

        // Re-attack, verify unrelated config group is ignored
        s.clearAnim().ticks(4).playerAnim(AnimationData.MELEE_ABYSSAL_WHIP).tick();
        assertEquals(3, underTest.attackDelayHoldoffTicks);
        assertTrue(underTest.isTrackingLostTicks());

        ConfigChanged other = new ConfigChanged();
        other.setGroup("someotherplugin");
        underTest.onConfigChanged(other);
        assertEquals(3, underTest.attackDelayHoldoffTicks);
        assertTrue(underTest.isTrackingLostTicks());

        // Our plugin config group resets lost-tick tracking while preserving active attack cooldown
        ConfigChanged ours = new ConfigChanged();
        ours.setGroup("attacktimermetronome");
        underTest.onConfigChanged(ours);
        assertEquals(3, underTest.attackDelayHoldoffTicks);
        assertFalse(underTest.isTrackingLostTicks());
    }

    @Test
    public void spellbookIsReadOnDemandAcrossPluginTogglesAndUnknownVarbitDefaultsToStandard() throws Exception
    {
        final CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);

        // Enabled mid-session on Ancient spellbook with no VarbitChanged event -> 5t Ancient manual cast
        s.equip(ItemID.KODAI_WAND)
                .spellbook(1) // ANCIENT
                .playerAnim(AnimationData.MAGIC_ANCIENT_MULTI_TARGET)
                .tick();
        assertEquals(5, underTest.tickPeriod);
        assertTrue(underTest.getAttackSpeed().isUsingMagic());

        // Toggling plugin off -> on preserves client spellbook (does NOT reset to STANDARD)
        underTest.shutDown();
        underTest.startUp();
        s.playerAnim(AnimationData.MAGIC_ANCIENT_MULTI_TARGET).tick();
        assertEquals(5, underTest.tickPeriod);
        assertTrue(underTest.getAttackSpeed().isUsingMagic());

        // Switching spellbooks while plugin is disabled is picked up immediately after re-enabling
        underTest.shutDown();
        s.spellbook(3); // ARCEUUS
        underTest.startUp();
        s.playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE).tick();
        assertEquals(5, underTest.tickPeriod);
        assertTrue(underTest.getAttackSpeed().isUsingMagic());

        // Unknown varbit value safely defaults to STANDARD without NPE
        underTest.shutDown();
        s.spellbook(99);
        underTest.startUp();
        s.playerAnim(AnimationData.MAGIC_STANDARD_SURGE_STAFF).tick();
        assertEquals(5, underTest.tickPeriod);
        assertTrue(underTest.getAttackSpeed().isUsingMagic());
    }
}
