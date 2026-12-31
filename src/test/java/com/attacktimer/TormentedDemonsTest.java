package com.attacktimer;

/*
 * Copyright (c) 2026, Lexer747 <https://github.com/Lexer747>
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
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import java.nio.file.Paths;
import net.runelite.api.ChatMessageType;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.VarPlayer;
import net.runelite.api.Varbits;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemStats;
import org.junit.Test;

public class TormentedDemonsTest extends IntegrationTests
{
    @Test
    public void PunishTest() throws Exception
    {
        // Equip a weapon which is normally MORE than 4 ticks and correct attack style
        runTest("PunishTest", 8, 0, 0, 3);
    }

    @Test
    public void PunishWastedTest() throws Exception
    {
        runTest("PunishWastedTest", 4, 0, 0, 3);
    }

    @Test
    public void PunishWastedWrongStyleTest() throws Exception
    {
        runTest("PunishWastedWrongStyleTest", 8, 0, 8, 7);
    }

    @Test
    public void secondAttackDuringSameVulnerabilityWindowIsNotPunished() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.equip(4718, 7) // 7t crush weapon
                .weaponCategoryId(WeaponType.UNARMED.ordinal())
                .attackStyleIndex(0); // CRUSH

        NPC demon = s.spawnNpc(13600);
        s.targetNpc(demon);

        // Multi-tick vulnerability spotanim: starts on tick 1 and continues through tick 3
        when(demon.hasSpotAnim(2852)).thenReturn(true);
        s.tick(); // tick 1: vulnerability starts

        // Tick 2: 1st attack while spotanim is still active consumes vulnerability -> 4t punish
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
        // Same-tick recomputation via XP drop keeps the 4t punish
        s.fakeXp(Skill.HITPOINTS, 40);
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Tick 3: spotanim still active (must NOT reset consumed state), then ends on tick 4
        s.tick();
        s.markRendered();
        when(demon.hasSpotAnim(2852)).thenReturn(false);
        s.ticks(3); // ticks 4, 5, 6 -> holdoff reaches 0 (ready to attack), still inside 10t window (3 + 10 > 7)
        assertEquals(0, underTest.attackDelayHoldoffTicks);

        // Tick 7: 2nd attack in the same vulnerability window must NOT receive a second 4t punish
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Wait past cooldown + vulnerability expiry, then trigger a new vulnerability window -> 4t punish again
        s.ticks(10);
        when(demon.hasSpotAnim(2852)).thenReturn(true);
        s.tick();
        when(demon.hasSpotAnim(2852)).thenReturn(false);

        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
    }

    @Test
    public void wastedWrongStyleAttackConsumesVulnerability() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        NPC demon = s.spawnNpc(13600);
        s.targetNpc(demon);

        // Demon becomes vulnerable on tick 1
        when(demon.hasSpotAnim(2852)).thenReturn(true);
        s.tick();
        when(demon.hasSpotAnim(2852)).thenReturn(false);

        // Tick 2: attack with 4t slash weapon (wrong style) -> stays 4t, consumes vulnerability
        s.equip(4151, 4)
                .weaponCategoryId(WeaponType.WHIP.ordinal())
                .attackStyleIndex(0) // SLASH
                .playerAnim(AnimationData.MELEE_ABYSSAL_WHIP)
                .tick();
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim().ticks(3);
        assertEquals(0, underTest.attackDelayHoldoffTicks);

        // Tick 6: swap to 7t crush weapon within the same 10t window -> must NOT be punished
        s.equip(4718, 7)
                .weaponCategoryId(WeaponType.UNARMED.ordinal())
                .attackStyleIndex(0) // CRUSH
                .playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH)
                .tick();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(7, underTest.tickPeriod);
    }

    @Test
    public void attackOnVulnerabilityStartTickDoesNotConsumeOrTriggerPunish() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        NPC demon = s.spawnNpc(13600);
        s.targetNpc(demon);

        // Tick 1: spotanim 2852 begins on the exact same tick as a 4t non-punish attack (e.g. Scorching bow).
        // Server processes player attack before NPC action, so this must NOT consume vulnerability.
        when(demon.hasSpotAnim(2852)).thenReturn(true);
        s.equip(ItemID.SCORCHING_BOW, 5)
                .weaponCategory(WeaponType.BOW.ordinal(), "Accurate", "Ranging", "Longrange")
                .attackStyleIndex(1) // RAPID -> 4t
                .playerAnim(AnimationData.RANGED_SHORTBOW)
                .tick();
        assertEquals(4, underTest.tickPeriod);
        // Same-tick recomputation inside inPreAttackWindow() must also not consume vulnerability
        s.fakeXp(Skill.HITPOINTS, 40);
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Tick 2: spotanim continues, then ends on tick 3; wait for cooldown to finish (ticks 3, 4, 5)
        s.tick();
        s.markRendered();
        when(demon.hasSpotAnim(2852)).thenReturn(false);
        s.ticks(3);
        assertEquals(0, underTest.attackDelayHoldoffTicks);

        // Tick 6: swap to 7t Dharok's greataxe (crush) -> vulnerability is still unconsumed, gets 4t punish
        s.equip(4718, 7)
                .weaponCategoryId(WeaponType.UNARMED.ordinal())
                .attackStyleIndex(0) // CRUSH
                .playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH)
                .tick();
        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Tick 10 (still inside 2 + 10 = 12): 2nd Dharok's swing in same window must NOT get a 2nd punish
        s.ticks(3);
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Wait past cooldown + expiry, then swing a 7t crush weapon on the exact tick a new 2852 starts:
        // must stay 7t (no premature punish on the start tick) and not consume the new window.
        s.ticks(10);
        when(demon.hasSpotAnim(2852)).thenReturn(true);
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim();

        when(demon.hasSpotAnim(2852)).thenReturn(false);
        s.ticks(6); // wait out 7t cooldown (still inside 10t window)
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
    }

    @Test
    public void bindChatMessageAppliesVulnerabilityAtNextTickOnlyToActiveDemon() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        NPC activeDemon = s.spawnNpc(13600);
        NPC nearbyDemon = s.spawnNpc(13599);
        s.targetNpc(activeDemon);
        s.equip(4718, 7)
                .weaponCategoryId(WeaponType.UNARMED.ordinal())
                .attackStyleIndex(0); // CRUSH

        // Public chat containing "spell binds you" must be ignored
        underTest.onChatMessage(new ChatMessage(null, ChatMessageType.PUBLICCHAT, "OtherPlayer",
                "The demon's spell binds you!", "", 0));
        s.ticks(2);
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim().ticks(7);

        // Real game message arrives before onGameTick (tickCount == T) when spotanim 2852 never displays;
        // schedules vulnerability starting at T + 1 ONLY on activeDemon.
        s.chat("The demon's spell binds you!");
        // Unrelated chat message must not disturb the scheduled vulnerability
        s.chat("Some other game message");

        // Tick T + 1: attack on the exact start tick (with hasSpotAnim(2852) == false) must stay 7t
        // and NOT consume vulnerability.
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Wait out 7t cooldown (now at T + 8, still inside T + 1 + 10 = T + 11):
        // activeDemon MUST still be unconsumed and grant 4t punish without any second bind!
        s.ticks(6);
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // 2nd attack inside the same chat-triggered window (wait 3t -> now T + 12 would be expired,
        // so verify nearbyDemon + 2nd attack on a fresh SPAM bind window below).
        s.ticks(4);

        // Bind activeDemon via SPAM chat message; verify nearbyDemon stays non-vulnerable (7t),
        // then activeDemon gets 4t, and a 2nd attack on activeDemon inside the same window gets 7t.
        underTest.onChatMessage(new ChatMessage(null, ChatMessageType.SPAM, "",
                "The demon's spell binds you!", "", 0));
        s.tick(); // T_new + 1 (start tick, no attack)

        // Attack nearbyDemon -> must NOT have become vulnerable from activeDemon's bind message
        s.targetNpc(nearbyDemon).playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Wait out 7t cooldown (T_new + 9, still inside T_new + 1 + 10 = T_new + 11) -> activeDemon gets 4t
        s.ticks(6);
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        s.targetNpc(activeDemon).playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Fresh SPAM bind -> immediate punish at T + 2 (4t) -> 2nd attack at T + 6 inside window must be 7t
        s.ticks(4);
        underTest.onChatMessage(new ChatMessage(null, ChatMessageType.SPAM, "",
                "The demon's spell binds you!", "", 0));
        s.tick(); // start tick
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim().ticks(3);
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        s.playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(7, underTest.tickPeriod);
    }

    @Test
    public void bindChatMessageFallsBackToInteractingDemonWhenPlayerNotTargeting() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        NPC attackingDemon = s.spawnNpc(13600);
        NPC idleDemon = s.spawnNpc(13599);
        when(attackingDemon.getInteracting()).thenReturn(s.player);

        // Player clicked ground to move/dodge -> no current player target when bind chat message arrives
        s.noTarget();
        s.chat("The demon's spell binds you!");
        s.tick(); // start tick (T + 1)

        // Attack idleDemon -> not vulnerable (7t)
        s.equip(4718, 7)
                .weaponCategoryId(WeaponType.UNARMED.ordinal())
                .attackStyleIndex(0) // CRUSH
                .targetNpc(idleDemon)
                .playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH)
                .tick();
        assertEquals(7, underTest.tickPeriod);
        s.markRendered().clearAnim().ticks(6);

        // Attack attackingDemon (still within T + 1 + 10) -> receives 4t punish
        assertEquals(0, underTest.attackDelayHoldoffTicks);
        s.targetNpc(attackingDemon).playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH).tick();
        assertEquals(4, underTest.tickPeriod);
    }

    @Test
    public void bindChatMessageFollowedByAnimationAlignsWindowAndResetsPriorAnim() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        NPC demon = s.spawnNpc(13600);
        s.targetNpc(demon);

        // Prior spotanim 2852 is active and consumed on tick 2, and STILL active when bind arrives at tick 5
        when(demon.hasSpotAnim(2852)).thenReturn(true);
        s.tick(); // tick 1: prior anim starts
        s.equip(4151, 4)
                .weaponCategoryId(WeaponType.WHIP.ordinal())
                .attackStyleIndex(0) // SLASH
                .playerAnim(AnimationData.MELEE_ABYSSAL_WHIP)
                .tick(); // tick 2: consumes prior window
        s.markRendered().clearAnim().ticks(3); // ticks 3, 4, 5: cooldown reaches 0, prior anim still active
        assertEquals(0, underTest.attackDelayHoldoffTicks);

        // Bind chat message arrives before tick 6 -> starts fresh window at tick 6 (resets attacked = -1)
        s.chat("The demon's spell binds you!");
        // Tick 6: spotanim 2852 is active AND player swings 4t whip on exact start tick -> must NOT consume
        s.playerAnim(AnimationData.MELEE_ABYSSAL_WHIP).tick();
        assertEquals(4, underTest.tickPeriod);
        s.markRendered().clearAnim();

        // Tick 7: spotanim continues, ends on tick 8; wait out whip cooldown (ticks 7, 8, 9)
        s.tick();
        when(demon.hasSpotAnim(2852)).thenReturn(false);
        s.ticks(2);
        assertEquals(0, underTest.attackDelayHoldoffTicks);

        // Tick 10: swap to 7t Dharok's greataxe -> gets 4t punish from the bind window
        s.equip(4718, 7)
                .weaponCategoryId(WeaponType.UNARMED.ordinal())
                .attackStyleIndex(0) // CRUSH
                .playerAnim(AnimationData.MELEE_DHAROKS_GREATAXE_CRUSH)
                .tick();
        assertEquals(4, underTest.tickPeriod);
    }

    private void runTest(String testName, int aspeed, int EQUIPPED_WEAPON_TYPE, int ATTACK_STYLE, int expected)
            throws Exception
    {
        when(mockedItemManager.getItemStats(-1))
                .thenReturn(new ItemStats(true, 0, 0, ItemEquipmentStats.builder().aspeed(aspeed).build()));
        // Use weapon style specified by the test
        when(mockedClient.getVarbitValue(Varbits.EQUIPPED_WEAPON_TYPE)).thenReturn(EQUIPPED_WEAPON_TYPE);
        when(mockedClient.getVarpValue(VarPlayer.ATTACK_STYLE)).thenReturn(ATTACK_STYLE);
        // -- Attack Styles
        EnumComposition mockedWeaponEnum = mock(EnumComposition.class);
        when(mockedClient.getEnum(EnumID.WEAPON_STYLES)).thenReturn(mockedWeaponEnum);
        when(mockedWeaponEnum.getIntValue(0)).thenReturn(-1);

        Player player = pluginMockSetup();

        ByteArrayDataOutput channel = ByteStreams.newDataOutput();
        underTest.writeState(channel);

        // Trigger the td spot animation so the next punish attack should be 4 ticks
        when(td.hasSpotAnim(2852)).thenReturn(true);
        // Tell the client a tick has occurred
        onGameTick(channel);
        assertSame(AttackState.NOT_ATTACKING, underTest.attackState);
        // reset the animation (it does last longer than a tick but a tick should be all the client needs)
        when(td.hasSpotAnim(2852)).thenReturn(false);
        // finally "do an attack" and see if the plugin correctly noticed that this is a punish
        when(player.getAnimation()).thenReturn(AnimationData.MELEE_GENERIC_SLASH.animationId);
        onGameTick(channel);

        assertSame(AttackState.DELAYED_FIRST_TICK, underTest.attackState);
        assertEquals(expected, underTest.attackDelayHoldoffTicks);

        performStateVerificationOrUpdate(channel, Paths.get(TESTDATA + testName + ".txt"));
    }

    @Override
    public Player pluginMockSetup() throws Exception
    {
        // Create player
        Player mockedPlayer = mock(Player.class);
        when(mockedPlayer.getAnimation()).thenReturn(-1);

        // Create the tormented demon
        td = mock(NPC.class);
        int mockedNpcId = 13600;
        setNPCMock(td, mockedNpcId);

        // set the player as "attacking" the NPC
        when(mockedClient.getLocalPlayer()).thenReturn(mockedPlayer);
        when(mockedPlayer.getInteracting()).thenReturn(td);

        // need some extra mocks to stop the plugin running into an exception on the
        // client APIs
        // -- Mock World
        WorldView mockedWorldView = mock(WorldView.class);
        int mockedPlane = 0;
        LocalPoint localPoint = new LocalPoint(0, 0, mockedPlane);
        when(mockedPlayer.getLocalLocation()).thenReturn(localPoint);
        when(mockedClient.getTopLevelWorldView()).thenReturn(mockedWorldView);
        when(mockedClient.getWorldView(0)).thenReturn(mockedWorldView);
        when(mockedWorldView.getPlane()).thenReturn(mockedPlane);
        // -- NPCs

        // Finally turn the plugin "on" (startUp resets all instance state)
        underTest.startUp();

        // Only spawn the demon once the plugin is on.
        underTest.onNpcSpawned(new NpcSpawned(td));
        return mockedPlayer;
    }

    protected NPC td;
}
