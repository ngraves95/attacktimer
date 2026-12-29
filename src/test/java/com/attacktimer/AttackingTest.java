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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.attacktimer.Attacking.Attacking;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Animation;
import net.runelite.api.DynamicObject;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Tile;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.SpotanimID;
import org.junit.Test;

public class AttackingTest extends IntegrationTests
{
    @Test
    public void blocklistAnimationsReturnFalseUnlessZoryaSpotAnimActive() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.playerAnim(AnimationData.EAT_FOOD_OR_POTION);
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        s.playerAnim(AnimationData.SUMMON_THRALL);
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        // Zorya tome does not overwrite thrall/death-charge animations, uses spotanim instead
        s.playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_STANDARD_SPOTANIM, true);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));
    }

    @Test
    public void noTargetOnlyTriggersForObligatorAnimations() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.noTarget();

        s.playerAnim(AnimationData.MELEE_GENERIC_SLASH);
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        s.playerAnim(AnimationData.MAGIC_ARCEUUS_DEMONBANE);
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        s.playerAnim(AnimationData.MELEE_OBLIGATOR);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        s.playerAnim(AnimationData.MELEE_OBLIGATOR_MULTIHIT_FEMALE);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));
    }

    @Test
    public void spotAnimAttacksWorkWithoutPlayerAnimation() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.clearAnim();
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        // Salamander attack has no animation, uses FIREBREATH spotanim
        s.playerSpotAnim(SpotanimID.FIREBREATH, true);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));
        s.playerSpotAnim(SpotanimID.FIREBREATH, false);

        // Zorya spec spotanim
        s.playerSpotAnim(SpotanimID.VFX_ZORYA_TOME_SPEC_SPOTANIM_FEMALE, true);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));
    }

    @Test
    public void pvpPlayerTargetRequiresNonIdleAnimation() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        Player opponent = mock(Player.class);
        when(s.player.getInteracting()).thenReturn(opponent);

        s.clearAnim();
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        s.playerAnim(AnimationData.MELEE_ABYSSAL_WHIP);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));
    }

    @Test
    public void specialNpcsAndNonAttackableNpcsAreDistinguished() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        s.playerAnim(AnimationData.MELEE_GENERIC_SLASH);

        // Non-attackable NPC (no Attack option, no health/combat level)
        NPC banker = mock(NPC.class);
        NPCComposition bankerComp = mock(NPCComposition.class);
        when(banker.getId()).thenReturn(12345);
        when(banker.getComposition()).thenReturn(bankerComp);
        when(bankerComp.getActions()).thenReturn(new String[]{
            "Talk-to", "Bank",
        });
        when(mockedNpcManager.getHealth(12345)).thenReturn(null);
        s.targetNpc(banker);
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        // Combat dummy (no health, but in SPECIAL_NPCS)
        NPC dummy = mock(NPC.class);
        NPCComposition dummyComp = mock(NPCComposition.class);
        when(dummy.getId()).thenReturn(NpcID.POH_COMBAT_DUMMY_UPGRADED_NPC);
        when(dummy.getComposition()).thenReturn(dummyComp);
        when(dummyComp.getActions()).thenReturn(new String[]{
            "Examine",
        });
        when(mockedNpcManager.getHealth(NpcID.POH_COMBAT_DUMMY_UPGRADED_NPC)).thenReturn(null);
        s.targetNpc(dummy);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));

        // Nightmare totem
        NPC totem = mock(NPC.class);
        NPCComposition totemComp = mock(NPCComposition.class);
        when(totem.getId()).thenReturn(NpcID.NIGHTMARE_TOTEM_1_READY);
        when(totem.getComposition()).thenReturn(totemComp);
        when(totemComp.getActions()).thenReturn(new String[]{
            "Charge",
        });
        when(mockedNpcManager.getHealth(NpcID.NIGHTMARE_TOTEM_1_READY)).thenReturn(null);
        s.targetNpc(totem);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, Collections.emptyMap()));
    }

    @Test
    public void sailingCannonRequiresAdjacentAttackingDynamicObject() throws Exception
    {
        CombatScenario s = new CombatScenario(mockedClient, mockedItemManager, mockedNpcManager, underTest);
        WorldPoint playerPos = new WorldPoint(3000, 3000, 0);
        s.playerLocation(playerPos).noTarget().playerAnim(AnimationData.SAILING_CANNON_ATTACK);

        GameObject adjacentCannon = mock(GameObject.class);
        DynamicObject dynObj = mock(DynamicObject.class);
        Animation cannonAnim = mock(Animation.class);
        Tile adjacentTile = mock(Tile.class);
        when(adjacentCannon.getId()).thenReturn(ObjectID.SAILING_DRAGON_CANNON);
        when(adjacentCannon.getRenderable()).thenReturn(dynObj);
        when(dynObj.getAnimation()).thenReturn(cannonAnim);
        when(adjacentTile.getWorldLocation()).thenReturn(playerPos.dx(1));

        Map<GameObject, Tile> cannons = new HashMap<>();
        cannons.put(adjacentCannon, adjacentTile);

        // Idle cannon animation -> false
        when(cannonAnim.getId()).thenReturn(-1);
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, cannons));

        // Attacking cannon animation + adjacent -> true
        when(cannonAnim.getId()).thenReturn(AnimationID.SAILING_CANNON01_SMALL01_ATTACK01);
        assertTrue(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, cannons));

        // Crewmate cannon (2 tiles away) -> false
        when(adjacentTile.getWorldLocation()).thenReturn(playerPos.dx(2));
        assertFalse(Attacking.isPlayerAttacking(mockedClient, mockedNpcManager, cannons));

        // End-to-end through plugin GameObjectSpawned / GameObjectDespawned -> 7t cooldown
        when(adjacentTile.getWorldLocation()).thenReturn(playerPos.dy(1));
        GameObjectSpawned spawned = new GameObjectSpawned();
        spawned.setGameObject(adjacentCannon);
        spawned.setTile(adjacentTile);
        underTest.onGameObjectSpawned(spawned);
        s.tick();
        assertTrue(underTest.attackState == AttackTimerMetronomePlugin.AttackState.DELAYED_FIRST_TICK);
        assertTrue(underTest.tickPeriod == 7);

        GameObjectDespawned despawned = new GameObjectDespawned();
        despawned.setGameObject(adjacentCannon);
        despawned.setTile(adjacentTile);
        underTest.onGameObjectDespawned(despawned);
        s.ticks(7);
        // Cannon despawned so lingering player animation no longer re-triggers attack
        assertTrue(underTest.attackState == AttackTimerMetronomePlugin.AttackState.NOT_ATTACKING);
    }
}
