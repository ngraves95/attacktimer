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

import com.attacktimer.AnimationData.CombatSkill;
import com.attacktimer.ClientUtils.Utils;
import com.attacktimer.VariableSpeed.State.TickCount;
import com.attacktimer.VariableSpeed.VariableSpeed;
import com.google.common.collect.ImmutableMap;
import java.util.ArrayDeque;
import java.util.Map;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.events.FakeXpDrop;
import net.runelite.api.events.SoundEffectPlayed;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemManager;

/**
 *
 * AttackSpeed stores the state specifically for computing the attack speed of a player, not all state is here
 * as individual variable speed implementations may also track their own state. It was refactored out of the
 * main plugin so that other capabilities can compute this.
 */
@Slf4j
public class AttackSpeed
{
    AttackSpeed(final TickCount tc, final VariableSpeed variableSpeed)
    {
        this.tickCount = tc;
        this.variableSpeed = variableSpeed;
    }

    private ArrayDeque<Integer> specialPercentageEvents = new ArrayDeque<Integer>();
    private int specChangedTick = -1;
    private final Damage damage = new Damage();
    @Getter
    private int dmgDealt = -1;
    private final TickCount tickCount;
    private final VariableSpeed variableSpeed;
    @Getter
    private int soundEffectTick = -1;
    @Getter
    private int soundEffectId = -1;
    @Getter
    private boolean isUsingMagic = false;

    /**
     * compute determines from the current client state what attack speed the player has, this includes all
     * variables, weapon speed, unique boss mechanics etc.
     *
     * This is centralised here because there's a large amount of complexity, (e.g. the variable speed
     * implementations).
     *
     * This method is stateful it should only be called when the calling code is certain that a player attack
     * has occurred, it sets the isUsing magic flag on call.
     *
     * @param client the runelite client
     * @param curAnimation the animation currently being done by the player
     * @param spellbook the current spellbook the player is on
     * @param itemManager the runelite item manager
     * @return the attack speed of the player.
     */
    public int compute(final Client client, final AnimationData curAnimation, final Spellbook spellbook, final ItemManager itemManager, final boolean debugLogs)
    {
        final int weaponId = Utils.getWeaponId(client);
        final PoweredStaves stave = PoweredStaves.getPoweredStaves(weaponId, curAnimation);
        final var specDelta = Utils.getLastDelta(specialPercentageEvents);
        dmgDealt = damage.compute(tickCount);
        if (stave != null && (stave.getAnimations() == null || stave.getAnimations().contains(curAnimation)))
        {
            isUsingMagic = true;
            // We are currently dealing with a staves in which case we can make decisions based on the
            // spellbook flag. We can only improve this by using a deprecated API to check the projectile
            // matches the stave rather than a manual spell, but this is good enough for now.
            return variableSpeed.compute(client, curAnimation, AttackProcedure.POWERED_STAVE, spellbook, dmgDealt, specDelta, specChangedTick, 4);
        }

        if (matchesSpellbook(client, curAnimation, spellbook)
                && ManualCasting.is(client, curAnimation, soundEffectTick, soundEffectId))
        {
            isUsingMagic = true;
            // You can cast with anything equipped in which case we shouldn't look to invent for speed.
            return variableSpeed.compute(client, curAnimation, AttackProcedure.MANUAL_AUTO_CAST, spellbook, dmgDealt, specDelta, specChangedTick, getMagicBaseSpeed(weaponId));
        }

        isUsingMagic = false;

        if (curAnimation != null && curAnimation.combatSkill == CombatSkill.SAILING)
        {
            // For now we assume the only sailing specific weapon is
            // https://oldschool.runescape.wiki/w/Cannon_(facility) if they add other facilities which can
            // "attack" that assumption obviously needs re-visiting. The cannons currently are all 7-tick.
            return variableSpeed.compute(client, curAnimation, AttackProcedure.MELEE_OR_RANGE, spellbook, dmgDealt, specDelta, specChangedTick, 7);
        }

        final int aspeed = Utils.getWeaponSpeed(client, itemManager, weaponId, log, debugLogs);
        // Deadline for next available attack.
        return variableSpeed.compute(client, curAnimation, AttackProcedure.MELEE_OR_RANGE, spellbook, dmgDealt, specDelta, specChangedTick, aspeed);
    }

    public void onTick()
    {
        while (specialPercentageEvents.size() > 5)
        {
            specialPercentageEvents.removeFirst();
        }
        damage.onTick();
    }

    public void varbitSpecialAttackChanged(final int value)
    {
        specialPercentageEvents.addLast(value);
        specChangedTick = tickCount.get();
    }

    public boolean onXpDrop(final FakeXpDrop event)
    {
        return damage.onXpDrop(event, tickCount);
    }

    public boolean onXpDrop(final StatChanged event)
    {
        return damage.onXpDrop(event, tickCount);
    }

    public void onSoundEffectPlayed(final Client client, final SoundEffectPlayed event)
    {
        // event.getSource() will be null if the player cast a spell, it's only for area sounds.
        soundEffectTick = client.getTickCount();
        soundEffectId = event.getSoundId();
    }

    private static final Map<Integer, Integer> NON_STANDARD_MAGIC_WEAPON_SPEEDS = new ImmutableMap.Builder<Integer, Integer>()
            .put(ItemID.TWINFLAME_STAFF, 6).build();

    private static int getMagicBaseSpeed(final int weaponId)
    {
        return NON_STANDARD_MAGIC_WEAPON_SPEEDS.getOrDefault(weaponId, 5);
    }

    // matchesSpellbook tries two methods, matching the animation the spell book based on the enum of
    // pre-coded matches, and then the second set of matches against the known sound id of the spell (which
    // unfortunately doesn't work if the player has them disabled).
    private boolean matchesSpellbook(final Client client, final AnimationData curAnimation, final Spellbook currentSpellBook)
    {
        // There's a nasty edge case here: see https://github.com/ngraves95/attacktimer/issues/181,
        // https://github.com/ngraves95/attacktimer/issues/165,
        // https://github.com/ngraves95/attacktimer/issues/126
        //
        // Since we encode some magic animations with a null spell book, they fall through to here and
        // mistakenly match on re-used sound effect. E.g. the eye of ayak, has no spell book to match against
        // (powered stave) but it re-uses the 178 sound effect (shadow spell), if not properly guarded this
        // mistakenly makes the plugin think the player is actually casting a shadow spell instead of using
        // the stave. Fortunately because we have an exact animation which doesn't line up with spell
        // animation we know this must be the ayak attack and therefore cannot match a null spellbook.
        if (curAnimation != null && curAnimation.combatSkill == CombatSkill.MAGIC && curAnimation.getSpellbook() == null)
        {
            return false;
        }
        if (curAnimation != null && curAnimation.matchesSpellbook(currentSpellBook))
        {
            return true;
        }
        if (client.getTickCount() == soundEffectTick)
        {
            return CastingSoundData.getSpellBookFromId(soundEffectId) == currentSpellBook;
        }
        return false;
    }

    public void clearUsingMagic()
    {
        isUsingMagic = false;
    }

    public void reset()
    {
        dmgDealt = -1;
        soundEffectId = -1;
        soundEffectTick = -1;
        isUsingMagic = false;
        specialPercentageEvents.clear();
        specChangedTick = -1;
        damage.reset();
    }
}
