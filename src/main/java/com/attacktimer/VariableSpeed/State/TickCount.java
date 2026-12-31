package com.attacktimer.VariableSpeed.State;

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

import com.google.common.annotations.VisibleForTesting;
import net.runelite.api.Client;
import net.runelite.api.events.GameTick;

/**
 * TickCount increments on each game tick. Due to 6 hour logs this cannot overflow or wrap around.
 */
public class TickCount implements IStateTracker
{
    private int tickCount = 0;
    // the client.getGameCycle() (20ms each, 30 per tick) at which the last game tick happened
    private int lastTickCycle = 0;

    public int get()
    {
        return tickCount;
    }

    @Override
    public void onGameTick(Client client, GameTick tick)
    {
        tickCount++;
        lastTickCycle = client.getGameCycle();
    }

    /**
     * cyclesSinceTick returns how many client cycles (20ms each, 30 per tick) have passed since the last game tick.
     */
    public int cyclesSinceTick(final Client client)
    {
        return client.getGameCycle() - lastTickCycle;
    }

    /**
     * isWithinNTicks returns true if the current game tick count is within N ticks of the argument
     * `toCheckAgainst`
     *
     * @param toCheckAgainst some fixed point that occurred in the past (in game ticks)
     * @param N              the number of ticks of generosity
     * @return true if the current counter is N or less ticks away from `toCheckAgainst`
     */
    public boolean isWithinNTicks(int toCheckAgainst, int N)
    {
        if (toCheckAgainst < 0)
        {
            return false;
        }
        return this.tickCount <= toCheckAgainst + N && this.tickCount >= toCheckAgainst;
    }

    @VisibleForTesting
    public void reset()
    {
        tickCount = 0;
        lastTickCycle = 0;
    }
}
