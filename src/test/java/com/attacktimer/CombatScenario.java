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

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ParamID;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.StructComposition;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.FakeXpDrop;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.SoundEffectPlayed;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import net.runelite.client.game.NPCManager;

/**
 * Fluent helper for configuring mocked RuneLite client/world state and driving
 * {@link AttackTimerMetronomePlugin} ticks and events in scenario tests.
 */
final class CombatScenario
{
    static final int NO_ANIMATION = -1;

    final Client client;
    final ItemManager itemManager;
    final NPCManager npcManager;
    final AttackTimerMetronomePlugin plugin;
    final Player player;
    final WorldView worldView;
    final ItemContainer equipment;
    final EnumComposition weaponStylesEnum;

    private int tick = 0;

    CombatScenario(final Client client, final ItemManager itemManager, final NPCManager npcManager,
            final AttackTimerMetronomePlugin plugin) throws Exception
    {
        this.client = client;
        this.itemManager = itemManager;
        this.npcManager = npcManager;
        this.plugin = plugin;

        this.player = mock(Player.class);
        this.worldView = mock(WorldView.class);
        this.equipment = mock(ItemContainer.class);
        this.weaponStylesEnum = mock(EnumComposition.class);

        lenient().when(client.getLocalPlayer()).thenReturn(player);
        lenient().when(client.getTopLevelWorldView()).thenReturn(worldView);
        lenient().when(client.getWorldView(0)).thenReturn(worldView);
        lenient().when(client.getItemContainer(InventoryID.WORN)).thenReturn(equipment);
        lenient().when(client.getEnum(EnumID.WEAPON_STYLES)).thenReturn(weaponStylesEnum);
        lenient().when(weaponStylesEnum.getIntValue(0)).thenReturn(-1);
        lenient().when(client.getTickCount()).thenReturn(0);

        lenient().when(player.getAnimation()).thenReturn(NO_ANIMATION);
        lenient().when(player.getWorldView()).thenReturn(worldView);
        lenient().when(worldView.getPlane()).thenReturn(0);
        lenient().when(worldView.isInstance()).thenReturn(false);

        playerLocation(new WorldPoint(3200, 3200, 0));
        targetNpc(mockNpc(0xFFFF, "Target"));

        plugin.startUp();
    }

    CombatScenario equip(final int itemId)
    {
        when(equipment.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(itemId, 1));
        return this;
    }

    CombatScenario equip(final int itemId, final int aspeed)
    {
        equip(itemId);
        lenient().when(itemManager.getItemStats(itemId))
                .thenReturn(new ItemStats(true, 0, 0, ItemEquipmentStats.builder().aspeed(aspeed).build()));
        return this;
    }

    CombatScenario unequipWeapon()
    {
        when(equipment.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(null);
        return this;
    }

    CombatScenario weaponCategoryId(final int categoryId)
    {
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(categoryId);
        lenient().when(weaponStylesEnum.getIntValue(categoryId)).thenReturn(-1);
        return this;
    }

    CombatScenario weaponCategory(final int categoryId, final String... styleNames)
    {
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(categoryId);
        final int enumId = 10000 + categoryId;
        when(weaponStylesEnum.getIntValue(categoryId)).thenReturn(enumId);
        final EnumComposition styleEnum = mock(EnumComposition.class);
        final int[] structIds = new int[styleNames.length];
        for (int i = 0; i < styleNames.length; i++)
        {
            final int structId = enumId * 10 + i;
            structIds[i] = structId;
            final StructComposition struct = mock(StructComposition.class);
            when(struct.getStringValue(ParamID.ATTACK_STYLE_NAME)).thenReturn(styleNames[i]);
            when(client.getStructComposition(structId)).thenReturn(struct);
        }
        when(styleEnum.getIntVals()).thenReturn(structIds);
        when(client.getEnum(enumId)).thenReturn(styleEnum);
        return this;
    }

    CombatScenario attackStyleIndex(final int comMode)
    {
        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(comMode);
        return this;
    }

    CombatScenario defensiveCastMode(final int mode)
    {
        when(client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE)).thenReturn(mode);
        return this;
    }

    CombatScenario spellbook(final int spellbookVarbitValue)
    {
        when(client.getVarbitValue(VarbitID.SPELLBOOK)).thenReturn(spellbookVarbitValue);
        return this;
    }

    CombatScenario specEnergy(final int value)
    {
        final VarbitChanged event = new VarbitChanged();
        event.setVarpId(VarPlayerID.SA_ENERGY);
        event.setValue(value);
        plugin.onVarbitChanged(event);
        return this;
    }

    CombatScenario regions(final int... regionIds)
    {
        when(worldView.getMapRegions()).thenReturn(regionIds);
        return this;
    }

    CombatScenario playerLocation(final WorldPoint wp)
    {
        final int baseX = wp.getX() - 30;
        final int baseY = wp.getY() - 30;
        lenient().when(worldView.getBaseX()).thenReturn(baseX);
        lenient().when(worldView.getBaseY()).thenReturn(baseY);
        lenient().when(worldView.getPlane()).thenReturn(wp.getPlane());
        lenient().when(worldView.getSizeX()).thenReturn(104);
        lenient().when(worldView.getSizeY()).thenReturn(104);
        final LocalPoint lp = LocalPoint.fromScene(30, 30, worldView);
        lenient().when(player.getLocalLocation()).thenReturn(lp);
        lenient().when(player.getWorldLocation()).thenReturn(wp);
        return this;
    }

    NPC mockNpc(final int npcId, final String name)
    {
        final NPC npc = mock(NPC.class);
        final NPCComposition comp = mock(NPCComposition.class);
        lenient().when(npc.getId()).thenReturn(npcId);
        lenient().when(npc.getName()).thenReturn(name);
        lenient().when(npc.getComposition()).thenReturn(comp);
        lenient().when(comp.getActions()).thenReturn(new String[]{
            "Attack", "Examine",
        });
        lenient().when(npcManager.getHealth(npcId)).thenReturn(100);
        lenient().when(npc.getCombatLevel()).thenReturn(50);
        return npc;
    }

    CombatScenario targetNpc(final NPC npc)
    {
        lenient().when(player.getInteracting()).thenReturn(npc);
        return this;
    }

    CombatScenario targetNpc(final int npcId)
    {
        return targetNpc(mockNpc(npcId, "npc-" + npcId));
    }

    CombatScenario noTarget()
    {
        when(player.getInteracting()).thenReturn(null);
        return this;
    }

    NPC spawnNpc(final int npcId)
    {
        final NPC npc = mockNpc(npcId, "npc-" + npcId);
        plugin.onNpcSpawned(new NpcSpawned(npc));
        return npc;
    }

    CombatScenario spawnNpc(final NPC npc)
    {
        plugin.onNpcSpawned(new NpcSpawned(npc));
        return this;
    }

    CombatScenario despawnNpc(final NPC npc)
    {
        plugin.onNpcDespawned(new NpcDespawned(npc));
        return this;
    }

    CombatScenario playerAnim(final int animId)
    {
        when(player.getAnimation()).thenReturn(animId);
        return this;
    }

    CombatScenario playerAnim(final AnimationData anim)
    {
        return playerAnim(anim.animationId);
    }

    CombatScenario clearAnim()
    {
        return playerAnim(NO_ANIMATION);
    }

    CombatScenario playerSpotAnim(final int spotAnimId, final boolean active)
    {
        when(player.hasSpotAnim(spotAnimId)).thenReturn(active);
        return this;
    }

    CombatScenario chat(final String message)
    {
        return chat(ChatMessageType.GAMEMESSAGE, message);
    }

    CombatScenario chat(final ChatMessageType type, final String message)
    {
        plugin.onChatMessage(new ChatMessage(null, type, "", message, "", 0));
        return this;
    }

    CombatScenario sound(final int soundId)
    {
        final SoundEffectPlayed event = new SoundEffectPlayed(null);
        event.setSoundId(soundId);
        plugin.onSoundEffectPlayed(event);
        return this;
    }

    CombatScenario fakeXp(final Skill skill, final int xp)
    {
        plugin.onFakeXpDrop(new FakeXpDrop(skill, xp));
        return this;
    }

    CombatScenario statXp(final Skill skill, final int xp)
    {
        plugin.onStatChanged(new StatChanged(skill, xp, 99, 99));
        return this;
    }

    CombatScenario tick()
    {
        tick++;
        lenient().when(client.getTickCount()).thenReturn(tick);
        plugin.onGameTick(new GameTick());
        return this;
    }

    CombatScenario ticks(final int count)
    {
        for (int i = 0; i < count; i++)
        {
            tick();
        }
        return this;
    }

    CombatScenario render()
    {
        plugin.onRender();
        return this;
    }

    CombatScenario markRendered()
    {
        plugin.renderedState = plugin.attackState;
        return this;
    }
}
