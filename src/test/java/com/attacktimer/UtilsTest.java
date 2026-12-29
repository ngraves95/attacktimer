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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.attacktimer.ClientUtils.Utils;
import java.util.ArrayDeque;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.ParamID;
import net.runelite.api.StructComposition;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import org.junit.Test;
import org.slf4j.Logger;

public class UtilsTest
{
    @Test
    public void getItemIdFromContainerHandlesNullsAndItems()
    {
        assertEquals(-1, Utils.getItemIdFromContainer(null, 0));

        ItemContainer container = mock(ItemContainer.class);
        when(container.getItem(3)).thenReturn(null);
        assertEquals(-1, Utils.getItemIdFromContainer(container, 3));

        when(container.getItem(3)).thenReturn(new Item(ItemID.ABYSSAL_WHIP, 1));
        assertEquals(ItemID.ABYSSAL_WHIP, Utils.getItemIdFromContainer(container, 3));
    }

    @Test
    public void getWeaponIdMapsVenatorBowOrnamentWorkaround()
    {
        Client client = mock(Client.class);
        ItemContainer worn = mock(ItemContainer.class);
        when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
        when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx()))
                .thenReturn(new Item(ItemID.VENATOR_BOW_ORNAMENT, 1));

        assertEquals(ItemID.VENATOR_BOW_ORNAMENT, Utils.getWeaponIdRaw(client));
        assertEquals(ItemID.VENATOR_BOW, Utils.getWeaponId(client));

        // Mapped weapon ID queries ItemManager with VENATOR_BOW
        ItemManager itemManager = mock(ItemManager.class);
        Logger log = mock(Logger.class);
        when(itemManager.getItemStats(ItemID.VENATOR_BOW))
                .thenReturn(new ItemStats(true, 0, 0, ItemEquipmentStats.builder().aspeed(5).build()));
        assertEquals(5, Utils.getWeaponSpeed(client, itemManager, Utils.getWeaponId(client), log, false));
    }

    @Test
    public void getWeaponSpeedUsesLiveStatsCacheFallbackAndBarehandedDefault()
    {
        Client client = mock(Client.class);
        ItemManager itemManager = mock(ItemManager.class);
        Logger log = mock(Logger.class);

        // Live itemManager stats are used directly without querying client cache
        when(itemManager.getItemStats(ItemID.ABYSSAL_WHIP))
                .thenReturn(new ItemStats(true, 0, 0, ItemEquipmentStats.builder().aspeed(4).build()));
        assertEquals(4, Utils.getWeaponSpeed(client, itemManager, ItemID.ABYSSAL_WHIP, log, false));
        verify(client, never()).getItemDefinition(ItemID.ABYSSAL_WHIP);

        // Null live stats -> falls back to client game cache param 14 (non-4 speed logs debug only when debugLogs=true)
        when(itemManager.getItemStats(ItemID.TWISTED_BOW)).thenReturn(null);
        ItemComposition tbowDef = mock(ItemComposition.class);
        when(client.getItemDefinition(ItemID.TWISTED_BOW)).thenReturn(tbowDef);
        when(tbowDef.getIntValue(14)).thenReturn(6);
        assertEquals(6, Utils.getWeaponSpeed(client, itemManager, ItemID.TWISTED_BOW, log, false));
        verifyNoInteractions(log);
        assertEquals(6, Utils.getWeaponSpeed(client, itemManager, ItemID.TWISTED_BOW, log, true));
        verify(log).debug(anyString(), eq(ItemID.TWISTED_BOW), eq(6));

        // Null live stats + cache speed == 4 -> returns 4 and logs warning
        Logger warnLog = mock(Logger.class);
        when(itemManager.getItemStats(ItemID.GHRAZI_RAPIER)).thenReturn(null);
        ItemComposition rapierDef = mock(ItemComposition.class);
        when(client.getItemDefinition(ItemID.GHRAZI_RAPIER)).thenReturn(rapierDef);
        when(rapierDef.getIntValue(14)).thenReturn(4);
        assertEquals(4, Utils.getWeaponSpeed(client, itemManager, ItemID.GHRAZI_RAPIER, warnLog, false));
        verify(warnLog).warn(anyString(), eq(ItemID.GHRAZI_RAPIER), eq(4));

        // Null live stats + non-positive cache stats -> logs warning and defaults to bare-handed 4t
        Logger missingLog = mock(Logger.class);
        when(itemManager.getItemStats(99999)).thenReturn(null);
        ItemComposition emptyDef = mock(ItemComposition.class);
        when(client.getItemDefinition(99999)).thenReturn(emptyDef);
        when(emptyDef.getIntValue(14)).thenReturn(0);
        assertNull(Utils.getWeaponStats(client, itemManager, 99999));
        assertEquals(4, Utils.getWeaponSpeed(client, itemManager, 99999, missingLog, false));
        verify(missingLog).warn(anyString(), eq(99999), eq(0));

        // Bare-handed (-1) -> defaults to 4t without querying cache or logging
        Logger barehandLog = mock(Logger.class);
        when(itemManager.getItemStats(-1)).thenReturn(null);
        assertNull(Utils.getWeaponStats(client, itemManager, -1));
        assertEquals(4, Utils.getWeaponSpeed(client, itemManager, -1, barehandLog, false));
        verify(client, never()).getItemDefinition(-1);
        verifyNoInteractions(barehandLog);
    }

    @Test
    public void getAttackStyleResolvesClientStylesAndDefensiveCastingAndFallbacks()
    {
        Client client = mock(Client.class);
        EnumComposition weaponStyles = mock(EnumComposition.class);
        when(client.getEnum(EnumID.WEAPON_STYLES)).thenReturn(weaponStyles);

        // Staff category (18) with 6 styles, index 5 is Defensive -> DEFENSIVE_CASTING
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(18);
        when(weaponStyles.getIntValue(18)).thenReturn(500);
        EnumComposition staffEnum = mock(EnumComposition.class);
        when(client.getEnum(500)).thenReturn(staffEnum);
        when(staffEnum.getIntVals()).thenReturn(new int[]{
            1, 2, 3, 4, 5, 6,
        });
        String[] names = {
            "Accurate", "Aggressive", "Other", "Defensive", "Casting", "Defensive",
        };
        for (int i = 0; i < names.length; i++)
        {
            StructComposition struct = mock(StructComposition.class);
            when(struct.getStringValue(ParamID.ATTACK_STYLE_NAME)).thenReturn(names[i]);
            when(client.getStructComposition(i + 1)).thenReturn(struct);
        }

        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(4);
        when(client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE)).thenReturn(0);
        assertEquals(AttackStyle.CASTING, Utils.getAttackStyle(client));

        when(client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE)).thenReturn(1);
        assertEquals(AttackStyle.DEFENSIVE_CASTING, Utils.getAttackStyle(client));

        // "Other" slot (index 2) is null -> falls back to ACCURATE
        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(2);
        assertEquals(AttackStyle.ACCURATE, Utils.getAttackStyle(client));

        // Blue moon spear hardcoded fallback (category 22, enumId -1)
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(22);
        when(weaponStyles.getIntValue(22)).thenReturn(-1);
        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(4);
        when(client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE)).thenReturn(1);
        assertEquals(AttackStyle.DEFENSIVE_CASTING, Utils.getAttackStyle(client));

        // Partisan hardcoded fallback (category 30, enumId -1)
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(30);
        when(weaponStyles.getIntValue(30)).thenReturn(-1);
        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(3);
        assertEquals(AttackStyle.DEFENSIVE, Utils.getAttackStyle(client));
    }

    @Test
    public void getAttackTypeHandlesKnownAndUnknownCategories()
    {
        Client client = mock(Client.class);
        // Unarmed (0): CRUSH, CRUSH, null, CRUSH
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(0);
        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(0);
        assertEquals(AttackType.CRUSH, Utils.getAttackType(client));

        // Out-of-bounds style index returns null
        when(client.getVarpValue(VarPlayerID.COM_MODE)).thenReturn(99);
        assertNull(Utils.getAttackType(client));

        // Unknown category returns null
        when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(999);
        assertNull(Utils.getAttackType(client));
    }

    @Test
    public void isInRegionIdChecksSingleAndSetAndNullWorldView()
    {
        Client client = mock(Client.class);
        when(client.getTopLevelWorldView()).thenReturn(null);
        assertFalse(Utils.isInRegionId(client, 6045));
        assertFalse(Utils.isInRegionId(client, Set.of(6045)));

        WorldView wv = mock(WorldView.class);
        when(client.getTopLevelWorldView()).thenReturn(wv);
        when(wv.getMapRegions()).thenReturn(new int[]{
            1234, 6045,
        });
        assertTrue(Utils.isInRegionId(client, 6045));
        assertFalse(Utils.isInRegionId(client, 9999));
        assertTrue(Utils.isInRegionId(client, Set.of(9999, 6045)));
        assertFalse(Utils.isInRegionId(client, Set.of(9999, 8888)));
    }

    @Test
    public void getLastDeltaComputesTailDifferenceWithoutMutatingDeque()
    {
        ArrayDeque<Integer> events = new ArrayDeque<>();
        assertEquals(0, Utils.getLastDelta(events));

        events.addLast(1000);
        assertEquals(1001, Utils.getLastDelta(events));

        events.addLast(750);
        assertEquals(-250, Utils.getLastDelta(events));

        events.addLast(500);
        assertEquals(-250, Utils.getLastDelta(events));
        assertEquals(3, events.size());
    }
}
