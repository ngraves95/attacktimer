package com.attacktimer;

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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import net.runelite.client.config.ConfigItem;
import org.junit.Ignore;
import org.junit.Test;
import org.slf4j.helpers.MessageFormatter;

public class EnumTests
{
    @Test
    public void runtimeCheck()
    {
        // Ensures every enum has no duplicate values
        System.out.println("===== Animation Data =====");
        for (AnimationData a : AnimationData.values())
        {
            System.out.print(a.toString() + ", ");
        }
        System.out.println("\n===== Powered Staves =====");
        for (PoweredStaves a : PoweredStaves.values())
        {
            System.out.print(a.toString() + ", ");
        }
        System.out.println("\n===== Casting Sound Data =====");
        for (CastingSoundData a : CastingSoundData.values())
        {
            System.out.print(a.toString() + ", ");
        }
        System.out.println("\n===== Weapon Type =====");
        for (WeaponType a : WeaponType.values())
        {
            System.out.print(a.toString() + ", ");
        }
        System.out.println("\n===== Spellbook =====");
        for (Spellbook s : Spellbook.values())
        {
            System.out.print(s.toString() + ", ");
        }
    }

    @Test
    public void spellbookAndSoundDataLookups()
    {
        assertEquals(Spellbook.STANDARD, Spellbook.fromVarbit(0));
        assertEquals(Spellbook.ANCIENT, Spellbook.fromVarbit(1));
        assertEquals(Spellbook.LUNAR, Spellbook.fromVarbit(2));
        assertEquals(Spellbook.ARCEUUS, Spellbook.fromVarbit(3));
        assertNull(Spellbook.fromVarbit(99));

        assertTrue(CastingSoundData.isCastingSound(171));
        assertEquals(Spellbook.ANCIENT, CastingSoundData.getSpellBookFromId(171));
        assertFalse(CastingSoundData.isCastingSound(-1));
        assertNull(CastingSoundData.getSpellBookFromId(-1));
    }

    @Test
    public void animationDataMetadataAndBlocklistConsistency()
    {
        assertTrue(AnimationData.RANGED_SHORTBOW.isStandardBowAttack());
        assertTrue(AnimationData.RANGED_VENATOR_BOW.isStandardBowAttack());
        assertFalse(AnimationData.RANGED_RUNE_CROSSBOW.isStandardBowAttack());

        assertTrue(AnimationData.EAT_FOOD_OR_POTION.isBlockListAnimation());
        assertTrue(AnimationData.isBlockListAnimation(AnimationData.HIGH_ALCH.animationId));
        assertFalse(AnimationData.MELEE_ABYSSAL_WHIP.isBlockListAnimation());

        assertTrue(AnimationData.isManualCasting(AnimationData.MAGIC_STANDARD_SURGE));
        assertFalse(AnimationData.isManualCasting(AnimationData.MAGIC_EYE_OF_AYAK));
        assertFalse(AnimationData.isManualCasting(null));
    }

    @Test
    public void pluginVersionInPropertiesMatchesConfigPanel() throws Exception
    {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(Paths.get("runelite-plugin.properties")))
        {
            props.load(in);
        }
        String propertiesVersion = props.getProperty("version");
        Method versionMethod = AttackTimerMetronomeConfig.class.getMethod("version");
        ConfigItem item = versionMethod.getAnnotation(ConfigItem.class);
        assertTrue("Config version label '" + item.name() + "' should end with v" + propertiesVersion,
                item.name().endsWith("v" + propertiesVersion));
    }

    @Ignore("Only for reporting purposes")
    @Test
    public void missingIdReport()
    {
        boolean failed = false;
        String fails = new String();
        for (PoweredStaves staff : PoweredStaves.values())
        {
            for (int id : staff.getIds())
            {
                boolean containsKey = PoweredStaves.POWERED_STAVES.get(id).containsKey(PoweredStaves.UNKNOWN_SPELL);
                if (containsKey)
                {
                    failed = true;
                    fails += MessageFormatter
                            .format("Staff | {} IDs:{} doesn't have a spell associated\n", staff, staff.getIds())
                            .getMessage();
                }
                break;
            }
        }

        if (failed)
        {
            fail(fails);
        }
    }
}