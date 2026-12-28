package com.attacktimer.VariableSpeed;

/*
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

import com.attacktimer.AnimationData;
import com.attacktimer.AttackProcedure;
import com.attacktimer.AttackType;
import com.attacktimer.ClientUtils.Utils;
import com.attacktimer.Spellbook;
import com.attacktimer.VariableSpeed.State.TickCount;
import com.attacktimer.WeaponType;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.SpotanimID;

/**
 * TormentedDemons is the variable speed implementation for the "punish" attack a player can do against a
 * demon.
 *
 * https://oldschool.runescape.wiki/w/Tormented_Demon/Strategies#Fire_bombs_and_shield
 * > Within this moment of vulnerability, attacking the demon using crush weapons, heavy ranged weapons
 * > (crossbows and ballistae), or casting a spell (not from a powered staff) increases all damage dealt by
 * > X2−16, where X is the weapon's attack speed. The attack speed for this one attack is set to 4 ticks
 * > (2.4s); if multiple demons are attacking, the attack speed decreases by one tick per additional demon
 * > that is fighting the player.
 *
 * This class works by keeping a map which tracks every demon that the client is provided, then if any demon
 * triggers a spot animation matching the vulnerability animation then we store this in the map. Every attack
 * the parent {@see VariableSpeed} will call apply, in which if we are attacking a vulnerable demon we can do
 * extra checks and compute the new attack speed and show the correct tick countdown.
 */
public class TormentedDemons implements IVariableSpeed
{
    private static final String BIND_CHAT_MESSAGE = "spell binds you";

    private TickCount tickCount;

    TormentedDemons(TickCount tc)
    {
        this.tickCount = tc;
    }

    public int apply(final Client client, final AnimationData curAnimation, final AttackProcedure atkType,
            final Spellbook spellbook, final int damageDealt, final int lastSpecDelta, final int specChangedTick,
            final int baseSpeed, final int curSpeed)
    {
        final int targetId = Utils.getTargetId(client);
        if (!isTormentedDemon(targetId))
        {
            return curSpeed;
        }
        final NPC target = Utils.getTargetNPC(client);
        if (!tormentedDemons.containsKey(target))
        {
            // This doesn't feel very likely but this is more graceful than throwing.
            return curSpeed;
        }
        final DemonData targetDemon = tormentedDemons.get(target);
        if (!targetDemon.isVulnerable(tickCount.get()))
        {
            return curSpeed;
        }
        // The demon is vulnerable! However if it's already been attacked in a previous tick then the
        // vulnerability is moot.
        if (targetDemon.vulnConsumed(tickCount.get()))
        {
            return curSpeed;
        }

        // Finally the last checks, only certain attack styles and weapons can trigger the effect.
        switch (atkType)
        {
            case POWERED_STAVE:
                // Powered staves cannot trigger the effect
                // TODO edge case with harm?
                return curSpeed;
            case MANUAL_AUTO_CAST:
                break;
            case MELEE_OR_RANGE:
                final WeaponType wep = Utils.getWeaponType(client);
                final AttackType attkType = Utils.getAttackType(client);
                if (wep != WeaponType.HEAVY_RANGED && attkType != AttackType.CRUSH)
                {
                    // This weapon is not a heavy ranged weapon or a melee weapon set to crush
                    // so it wont trigger the shorter cooldown.
                    return curSpeed;
                }
                break;
        }
        // All checks passed this is consuming the vulnerability, change our speed.
        //
        // TODO implement more than 1 demon cases
        if (curSpeed > 4)
        {
            return 4;
        }
        else
        {
            return curSpeed;
        }
    }

    private static boolean isTormentedDemon(int targetId)
    {
        return targetId == NpcID.TORMENTED_DEMON_1 || targetId == NpcID.TORMENTED_DEMON_2;
    }

    private Map<NPC, DemonData> tormentedDemons = new HashMap<NPC, DemonData>();

    @Override
    public void onGameTick(Client client, GameTick tick)
    {
        for (final Entry<NPC, DemonData> td : tormentedDemons.entrySet())
        {
            final boolean isVulnerable = td.getKey().hasSpotAnim(SpotanimID.LUC2_UNDEAD_DEMON_EXPLOSION_FIRE_SPOT);
            td.getValue().update(tickCount.get(), isVulnerable);
        }
    }

    @Override
    public void onChatMessage(final Client client, final ChatMessage event)
    {
        final ChatMessageType type = event.getType();
        if (type != ChatMessageType.GAMEMESSAGE && type != ChatMessageType.SPAM)
        {
            return;
        }
        final String message = event.getMessage();
        if (message == null || !message.contains(BIND_CHAT_MESSAGE))
        {
            return;
        }

        final DemonData activeDemon = findActiveDemon(client);
        if (activeDemon != null)
        {
            // The bind message arrives 1 tick before the vulnerability animation begins.
            activeDemon.startVulnerability(tickCount.get() + 1);
        }
    }

    private DemonData findActiveDemon(final Client client)
    {
        final Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null)
        {
            return null;
        }

        final NPC target = Utils.getTargetNPC(client);
        if (target != null && isTormentedDemon(target.getId()))
        {
            final DemonData targetDemon = tormentedDemons.get(target);
            if (targetDemon != null)
            {
                return targetDemon;
            }
        }

        for (final Entry<NPC, DemonData> td : tormentedDemons.entrySet())
        {
            if (localPlayer.equals(td.getKey().getInteracting()))
            {
                return td.getValue();
            }
        }
        return null;
    }

    @Override
    public void onNpcSpawned(final Client client, final NpcSpawned npcSpawned)
    {
        final NPC npc = npcSpawned.getNpc();
        maybeInsertDemon(npc);
    }

    private void maybeInsertDemon(final NPC npc)
    {
        if (isTormentedDemon(npc.getId()))
        {
            final boolean isVulnerable = npc.hasSpotAnim(SpotanimID.LUC2_UNDEAD_DEMON_EXPLOSION_FIRE_SPOT);
            tormentedDemons.put(npc, new DemonData(tickCount.get(), isVulnerable));
        }
    }

    @Override
    public void onNpcDespawned(final Client client, final NpcDespawned npcDespawned)
    {
        final NPC npc = npcDespawned.getNpc();
        if (isTormentedDemon(npc.getId()))
        {
            tormentedDemons.remove(npc);
        }
    }

    /**
     * DemonData is an internal helper class containing the last ticks in which a demon was noticed by the
     * client, the tick it was vulnerable (if ever) and the tick in which it was attacked while vulnerable.
     */
    class DemonData
    {
        // VulTicksAfterEnd is just a guess the wiki isn't clear how long this period is, from testing 10
        // ticks feels about right.
        private static final int VULN_TICKS_AFTER_END = 10;
        private Integer vulnerableAnimStart;
        private Integer vulnerableAnimFinish;
        private int attacked;

        DemonData(int tick, boolean vuln)
        {
            this.attacked = -1;
            this.update(tick, vuln);
        }

        void startVulnerability(int startTick)
        {
            this.vulnerableAnimStart = Integer.valueOf(startTick);
            this.vulnerableAnimFinish = Integer.valueOf(startTick);
            // A new vulnerability window starts unconsumed
            this.attacked = -1;
        }

        void update(int tick, boolean vuln)
        {
            if (vuln && this.vulnerableAnimStart == null)
            {
                this.startVulnerability(tick);
            }
            else if (vuln && this.vulnerableAnimStart != null)
            {
                if (this.vulnerableAnimFinish == null || tick > this.vulnerableAnimFinish.intValue())
                {
                    this.vulnerableAnimFinish = Integer.valueOf(tick);
                }
            }

            if (!vuln && this.vulnerableAnimStart != null && this.vulnerableAnimStart.intValue() < tick)
            {
                this.vulnerableAnimStart = null;
            }
            if (this.attacked != -1 && !isVulnerable(tick))
            {
                this.attacked = -1;
            }
        }

        boolean isVulnerable(int tick)
        {
            if (this.vulnerableAnimFinish == null)
            {
                return false;
            }
            // On the server, player actions execute before NPC actions on the same game tick.
            // Because onGameTick() updates DemonData before performAttack(), an attack on (or before)
            // the tick the vulnerability spotanim begins happened before the demon became vulnerable.
            if (this.vulnerableAnimStart != null && tick <= this.vulnerableAnimStart.intValue())
            {
                return false;
            }
            return (this.vulnerableAnimFinish + VULN_TICKS_AFTER_END) > tick;
        }

        // vulnConsumed returns true if the demon was already attacked during this vulnerability window,
        // false if not (or if recomputing the same attack on the same tick) and marks it consumed.
        boolean vulnConsumed(int tick)
        {
            if (this.attacked == tick || this.attacked == -1)
            {
                this.consumeVuln(tick);
                return false;
            }
            return true;
        }

        void consumeVuln(int tick)
        {
            this.attacked = tick;
        }

        @Override
        public String toString()
        {
            return "vulnerableAnimStart: " + String.valueOf(this.vulnerableAnimStart)
                    + " vulnerableAnimFinish: " + String.valueOf(this.vulnerableAnimFinish);
        }
    }

}
