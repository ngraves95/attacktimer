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

import net.runelite.api.Client;
import org.junit.Test;

public class ManualCastingTest
{
    @Test
    public void detectsManualCastFromAnimation()
    {
        Client client = mock(Client.class);
        when(client.getTickCount()).thenReturn(10);

        assertTrue(ManualCasting.is(client, AnimationData.MAGIC_STANDARD_SURGE_STAFF, -1, -1));
        assertTrue(ManualCasting.is(client, AnimationData.MAGIC_ANCIENT_MULTI_TARGET, -1, -1));
        assertTrue(ManualCasting.is(client, AnimationData.MAGIC_ARCEUUS_DEMONBANE, -1, -1));
    }

    @Test
    public void detectsManualCastFromMatchingTickCastingSound()
    {
        Client client = mock(Client.class);
        when(client.getTickCount()).thenReturn(42);

        // Ice barrage sound (171) played on same tick detects manual cast when player has no animation
        assertTrue(ManualCasting.is(client, null, 42, 171));
    }

    @Test
    public void rejectsStaleSoundOrNonCastingSoundOrPoweredStaffAnimation()
    {
        Client client = mock(Client.class);
        when(client.getTickCount()).thenReturn(42);

        // Sound from previous tick
        assertFalse(ManualCasting.is(client, null, 41, 171));
        // Unknown sound ID
        assertFalse(ManualCasting.is(client, null, 42, 99999));
        // Powered staff animation with null spellbook
        assertFalse(ManualCasting.is(client, AnimationData.MAGIC_TUMEKENS_SHADOW, -1, -1));
        assertFalse(ManualCasting.is(client, AnimationData.MAGIC_EYE_OF_AYAK, -1, -1));
    }
}
