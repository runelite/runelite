/*
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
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
package net.runelite.client.ui;

import java.awt.Dimension;
import net.runelite.api.Constants;

final class FixedAspectResize
{
	private static final double ASPECT = (double) Constants.GAME_FIXED_WIDTH / Constants.GAME_FIXED_HEIGHT;

	private FixedAspectResize()
	{
	}

	static Dimension constrain(Dimension requested, Dimension previous)
	{
		// Either edge can be exact, with the other rounded to a whole pixel.
		if (requested.width >= Constants.GAME_FIXED_WIDTH && requested.height >= Constants.GAME_FIXED_HEIGHT
			&& (Math.round(requested.width / ASPECT) == requested.height
				|| Math.round(requested.height * ASPECT) == requested.width))
		{
			return requested;
		}

		double widthChange = previous == null ? 0 : Math.abs((double) requested.width / previous.width - 1);
		double heightChange = previous == null ? 0 : Math.abs((double) requested.height / previous.height - 1);
		if (widthChange >= heightChange)
		{
			int width = Math.max(Constants.GAME_FIXED_WIDTH, requested.width);
			return new Dimension(width, (int) Math.round(width / ASPECT));
		}

		int height = Math.max(Constants.GAME_FIXED_HEIGHT, requested.height);
		return new Dimension((int) Math.round(height * ASPECT), height);
	}
}
