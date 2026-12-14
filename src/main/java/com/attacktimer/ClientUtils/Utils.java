package com.attacktimer.ClientUtils;

/*
 * Copyright (c) 2022, Nick Graves <https://github.com/ngraves95>
 * Copyright (c) 2024-2026, Lexer747 <https://github.com/Lexer747>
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

import com.attacktimer.AttackStyle;
import com.attacktimer.AttackType;
import com.attacktimer.WeaponType;
import com.google.common.collect.ImmutableMap;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.game.ItemEquipmentStats;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import org.apache.commons.lang3.ArrayUtils;
import org.slf4j.Logger;

public class Utils
{
    private static int NOT_FOUND = -1;
    public static int getItemIdFromContainer(final ItemContainer container, final int slotID)
    {
        if (container == null)
        {
            return NOT_FOUND;
        }
        final Item item = container.getItem(slotID);
        return (item != null) ? item.getId() : NOT_FOUND;
    }

    public static int getWeaponIdRaw(final Client client)
    {
        return getItemIdFromContainer(client.getItemContainer(InventoryID.WORN),
                EquipmentInventorySlot.WEAPON.getSlotIdx());
    }

    // getLocation will return the current world point of the player accounting for instances.
    //
    // For computing tile based distances you probably don't want this and instead should use
    // client.getLocalPlayer().getWorldLocation().
    public static WorldPoint getLocalLocation(final Client client)
    {
        final LocalPoint localPoint = client.getLocalPlayer().getLocalLocation();
        return WorldPoint.fromLocalInstance(client, localPoint);
    }

    // returns ACCURATE for unknown weapons/styles
    public static AttackStyle getAttackStyle(final Client client)
    {
        // Use the raw category rather than WeaponType so that categories newer than WeaponType still work,
        // like RuneLite's AttackStylesPlugin.
        final int weaponType = client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY);
        final AttackStyle[] attackStyles = WeaponType.getAttackStyles(client, weaponType);
        int currentAttackStyleVarbit = client.getVarpValue(VarPlayerID.COM_MODE);
        final int castingMode = client.getVarbitValue(VarbitID.AUTOCAST_DEFMODE);
        // from script4525
        // Even though the client has 5 attack styles for Staffs, only attack styles 0-4 are used, with an additional
        // casting mode set for defensive casting
        if (currentAttackStyleVarbit == 4)
        {
            currentAttackStyleVarbit += castingMode;
        }
        if (currentAttackStyleVarbit >= 0 && currentAttackStyleVarbit < attackStyles.length
                && attackStyles[currentAttackStyleVarbit] != null)
        {
            return attackStyles[currentAttackStyleVarbit];
        }

        return AttackStyle.ACCURATE;
    }

    // returns null for unknown weapons
    public static WeaponType getWeaponType(final Client client)
    {
        final int currentEquippedWeaponTypeVarbit = client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY);
        return WeaponType.getWeaponType(currentEquippedWeaponTypeVarbit);
    }

    // returns null for unknown weapons
    public static AttackType getAttackType(final Client client)
    {
        final WeaponType weaponType = getWeaponType(client);
        if (weaponType == null)
        {
            return null;
        }
        final int currentAttackStyleVarbit = client.getVarpValue(VarPlayerID.COM_MODE);
        if (currentAttackStyleVarbit < weaponType.getAttackTypes().length)
        {
            return weaponType.getAttackTypes()[currentAttackStyleVarbit];
        }
        return null;
    }

    // returns zero for no target
    public static int getTargetId(final Client client)
    {
        final NPC target = getTargetNPC(client);
        int targetId = 0;
        if (target != null)
        {
            targetId = target.getId();
        }
        return targetId;
    }

    // returns null for no target
    public static NPC getTargetNPC(final Client client)
    {
        final Actor target = client.getLocalPlayer().getInteracting();
        if (target != null && (target instanceof NPC))
        {
            final NPC npc = (NPC) target;
            return npc;
        }
        return null;
    }

    // returns true if the client is in the region specified by the id
    public static boolean isInRegionId(final Client client, final int id)
    {
        final int[] regions = regions(client);
        if (regions == null || regions.length == 0)
        {
            return false;
        }

        return ArrayUtils.contains(regions, id);
    }
    // returns true if the client is in the region specified by the id
    public static boolean isInRegionId(final Client client, final Set<Integer> ids)
    {
        final int[] regions = regions(client);
        if (regions == null || regions.length == 0)
        {
            return false;
        }

        for (final int id : regions)
        {
            if (ids.contains(id))
            {
                return true;
            }
        }
        return false;
    }
    private static int[] regions(final Client client)
    {
        final WorldView wv = client.getTopLevelWorldView();
        if (wv == null)
        {
            return null;
        }
        return wv.getMapRegions();
    }

    // getLastDelta gets the last two elements and returns the delta between the two items. It does not modify
    // the queue. Returns 0 if theres no items in the queue, returns <element> + 1 if there's only 1 item in
    // the queue.
    public static int getLastDelta(final ArrayDeque<Integer> events)
    {
        int i = 0, last = -1, secondLast = -1;
        final var it = events.descendingIterator();
        while (it.hasNext())
        {
            if (i == 0)
                last = it.next();
            else if (i == 1)
                secondLast = it.next();
            else
                break;
            i++;
        }
        var delta = last - secondLast;
        return delta;
    }

    // Map of problematic itemIds to equivalent working ones.
    // The Echo Venator Bow's ItemStats are returning null, so use the regular bow instead.
    private static final Map<Integer, Integer> WEAPON_ID_MAPPING_WORKAROUNDS = new ImmutableMap.Builder<Integer, Integer>()
            .put(ItemID.VENATOR_BOW_ORNAMENT, ItemID.VENATOR_BOW)
            .build();

    // Add other weapons here if in the Runelite dev shell this prints a different value to it's actual
    // speed:
    //
    // var itemManager = inject(ItemManager.class);
    // log.info("Speed {}", itemManager.getItemStats(<id_to_test>).getEquipment().getAspeed());
    private static final Map<Integer, Integer> NON_STANDARD_ATTACK_SPEEDS = new ImmutableMap.Builder<Integer, Integer>()
            .build();

    public static int getWeaponId(final Client client)
    {
        final int weaponId = Utils.getWeaponIdRaw(client);
        return WEAPON_ID_MAPPING_WORKAROUNDS.getOrDefault(weaponId, weaponId);
    }

    public static ItemStats getWeaponStats(final Client client, final ItemManager itemManager, final int weaponId)
    {
        if (NON_STANDARD_ATTACK_SPEEDS.containsKey(weaponId))
        {
            return new ItemStats(true, -1, -1,
                    ItemEquipmentStats.builder().aspeed(NON_STANDARD_ATTACK_SPEEDS.get(weaponId)).build());
        }
        return itemManager.getItemStats(weaponId);
    }


    /**
     * CACHE_PARAM_ATTACK_SPEED is inferred as index of the attack speed stat in the game cache based on a few
     * cs2 scripts (8165 and 8166), however the most obvious to me is:
     *
     * https://github.com/runelite/cs2-scripts/blob/7a1673b4089b8ec053b515f34bf8ac4e39bea4b8/scripts/%5Bproc%2Cleague_area_details_echo_item%5D.cs2#L88
     * ```
     * def_string $string15 = "<tostring(oc_param($namedobj0, param_14))> ticks (0.6s per)";
     *      8 = "Attack speed",
     *      8 = $string15,
     * ```
     * As well as the cache viewer e.g. https://abextm.github.io/cache2/#/viewer/item/31113 params[14]
     */
    private static final int CACHE_PARAM_ATTACK_SPEED = 14;

    public static int getWeaponSpeed(final Client client, final ItemManager itemManager, final int weaponId, final Logger log, final boolean debugLogs)
    {
        final ItemStats weaponStats = getWeaponStats(client, itemManager, weaponId);
        if (weaponStats == null)
        {
            // bare-hand would be NOT_FOUND so don't spam logs in that case.
            if (weaponId != NOT_FOUND)
            {
                // Unsure what causes this, we want to just trust the runelite itemManager to be giving us
                // correct stats, however users have reported [1] [2] [3] that occasionally something glitches
                // out and the item manager just returns `null` for every look up:
                // > Weapon id 31113 didn't have any stats
                // > Weapon id 20997 didn't have any stats
                // > Weapon id 11806 didn't have any stats
                //
                // That's a tbow, sgs and eye, all of which definitely have stats.
                //
                // So as a fall back we can query the game cache "directly" rather than going through the item
                // manager. To me this is unlikely to fix anything but it's relatively risk free.
                //
                // - [1]: https://github.com/ngraves95/attacktimer/issues/207
                // - [2]: https://github.com/ngraves95/attacktimer/issues/208
                // - [3]: https://github.com/ngraves95/attacktimer/issues/210
                final int cacheSpeed = client.getItemDefinition(weaponId).getIntValue(CACHE_PARAM_ATTACK_SPEED);
                if (cacheSpeed > 0)
                {
                    // warn for `4` because that's the unarmed speed which is suspicious
                    if (cacheSpeed == 4)
                    {
                        log.warn("Weapon id {} didn't have any stats, but found cache stats: {}", weaponId, cacheSpeed);
                    }
                    else if (debugLogs)
                    {
                        // presumably a happy path so only debug
                        log.debug("Weapon id {} didn't have any stats, but found cache stats: {}", weaponId, cacheSpeed);
                    }
                    return cacheSpeed;
                }
                log.warn("Weapon id {} didn't have any stats, cache stats are not positive: {}", weaponId, cacheSpeed);
            }
            // Assume bare-handed
            return 4;
        }
        return weaponStats.getEquipment().getAspeed();
    }
}
