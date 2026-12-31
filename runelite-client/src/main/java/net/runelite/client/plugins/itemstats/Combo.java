/*
 * Copyright (c) 2016-2018, Adam <Adam@sigterm.info>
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
package net.runelite.client.plugins.itemstats;

import lombok.AllArgsConstructor;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;

@AllArgsConstructor
public class Combo implements Effect
{
	private final Effect[] calcs;

	@Override
	public StatsChanges calculate(Client client)
	{
		List<StatChange> changes = new ArrayList<>();
		Positivity positivity = Positivity.NO_CHANGE;
		for (Effect calc : calcs)
		{
			StatsChanges calculated = calc.calculate(client);
			if (positivity.ordinal() < calculated.getPositivity().ordinal())
			{
				positivity = calculated.getPositivity();
			}
			for (StatChange change : calculated.getStatChanges())
			{
				changes.add(change);
			}
		}
		StatsChanges out = new StatsChanges(changes.size());
		out.setStatChanges(changes.toArray(new StatChange[0]));
		out.setPositivity(positivity);
		return out;
	}

}
