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
import com.attacktimer.Spellbook;
import com.attacktimer.VariableSpeed.State.IStateTracker;
import com.attacktimer.VariableSpeed.State.MarkOfDarkness;
import com.attacktimer.VariableSpeed.State.Teleported;
import com.attacktimer.VariableSpeed.State.TickCount;
import com.attacktimer.VariableSpeed.State.Yama;
import com.google.common.annotations.VisibleForTesting;
import java.time.Clock;
import net.runelite.api.Client;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;

public class VariableSpeed
{
    private final Yama yama;
    private final MarkOfDarkness markOfDarkness;
    private final Teleported teleported;

    // Variable speed that doesn't neatly fit in to the IVariable speed pattern (it's not weapon related
    // but boss related).
    public final ShadowCrash shadowCrash;
    public final MaggotKing maggotKing;
    public final DoomOfMokhaiotl doomOfMokhaiotl;

    private final IStateTracker[] toTrack;
    private final IVariableSpeed[] toApply;

    public VariableSpeed(final TickCount tickCount)
    {
        this.yama = new Yama(tickCount);
        this.markOfDarkness = new MarkOfDarkness();
        this.teleported = new Teleported(tickCount);

        this.shadowCrash = new ShadowCrash(yama, markOfDarkness, tickCount);
        this.maggotKing = new MaggotKing(tickCount);
        this.doomOfMokhaiotl = new DoomOfMokhaiotl(tickCount);

        this.toTrack = new IStateTracker[]{
            // State tracking, these do not contribute themselves to any variable speed weapon/mechanic but
            // provide state tracking which is shared across more than one variable speed weapon/mechanic.
            tickCount,
            yama,
            markOfDarkness,
            teleported,
        };
        this.toApply = new IVariableSpeed[]{
            // Order matters, apply leagues first, then any incremental modifications like rapid, or set
            // effects.
            // Then overriding speeds last, which set a speed.

            // Incremental:
            new BloodMoonSet(),
            new RapidAttackStyle(),
            new RedKerisSpec(),
            new PurgingStaffSpec(yama),
            new EyeOfAyak(),
            new FracturedArchive(tickCount, teleported),
            new TormentedDemons(tickCount),
            new RoyalTitans(),

            // Overriding modifiers:
            new Amoxliatl(),
            new Scurrius(),
            new TombsOfAmascut(),
            doomOfMokhaiotl,
        };
    }

    /**
     * compute will forward the client, animation data and current weapon speed to all the known
     * classes which can affect the base speed of a weapon. See implementations of IVariableSpeed.
     */
    public int compute(final Client client, final AnimationData curAnimation, final AttackProcedure atkType,
            final Spellbook spellbook, final int damageDealt, final int lastSpecDelta, final int specChangedTick,
            final int baseSpeed)
    {
        int newSpeed = baseSpeed;
        for (final IVariableSpeed i : toApply)
        {
            newSpeed = i.apply(client, curAnimation, atkType, spellbook, damageDealt, lastSpecDelta, specChangedTick,
                    baseSpeed, newSpeed);
        }
        return newSpeed;
    }

    public void onGameTick(final Client client, final GameTick tick)
    {
        for (final IStateTracker i : toTrack)
        {
            i.onGameTick(client, tick);
        }
        for (final IStateTracker i : toApply)
        {
            i.onGameTick(client, tick);
        }
    }

    public void onChatMessage(final Client client, final ChatMessage event)
    {
        for (final IStateTracker i : toTrack)
        {
            i.onChatMessage(client, event);
        }
        for (final IStateTracker i : toApply)
        {
            i.onChatMessage(client, event);
        }
    }

    public void onNpcSpawned(final Client client, final NpcSpawned npcSpawned)
    {
        for (final IStateTracker i : toTrack)
        {
            i.onNpcSpawned(client, npcSpawned);
        }
        for (final IStateTracker i : toApply)
        {
            i.onNpcSpawned(client, npcSpawned);
        }
    }

    public void onNpcDespawned(final Client client, final NpcDespawned npcDespawned)
    {
        for (final IStateTracker i : toTrack)
        {
            i.onNpcDespawned(client, npcDespawned);
        }
        for (final IStateTracker i : toApply)
        {
            i.onNpcDespawned(client, npcDespawned);
        }
    }

    @VisibleForTesting
    public void setMarkOfDarknessClock(final Clock clock)
    {
        markOfDarkness.setClock(clock);
    }
}
