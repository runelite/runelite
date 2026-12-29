/*
 * Copyright (c) 2026, Evan J <https://github.com/defevan>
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

import com.google.common.primitives.Ints;
import java.awt.Dimension;
import net.runelite.api.Constants;

final class FixedAspectResize
{
	private Dimension lastRequest;
	private Dimension lastTarget;
	private Dimension sidebarSize;
	private boolean preserveWidth = true;

	void reset()
	{
		lastRequest = null;
		lastTarget = null;
		sidebarSize = null;
		preserveWidth = true;
	}

	void sidebarChanged(Dimension size)
	{
		reset();
		sidebarSize = size;
		lastRequest = size;
		lastTarget = size;
	}

	Dimension constrain(Dimension requested, Dimension minimum, Dimension maximum)
	{
		if (requested.equals(sidebarSize))
		{
			return requested;
		}
		sidebarSize = null;

		if (lastRequest != null)
		{
			// A native drag can continue from either the requested or the corrected size.
			double widthChange = Math.min(change(requested.width, lastRequest.width), change(requested.width, lastTarget.width));
			double heightChange = Math.min(change(requested.height, lastRequest.height), change(requested.height, lastTarget.height));
			if (widthChange != 0 || heightChange != 0)
			{
				preserveWidth = widthChange >= heightChange;
			}
		}

		Dimension target = fit(requested, minimum, maximum);
		// Keep the last input when Swing reports our own correction as a resize.
		if (!requested.equals(lastTarget) || !requested.equals(target))
		{
			lastRequest = requested;
			lastTarget = target;
		}
		return target;
	}

	private static double change(int size, int previous)
	{
		return Math.abs((double) size / previous - 1);
	}

	private Dimension fit(Dimension requested, Dimension minimum, Dimension maximum)
	{
		double aspect = Constants.GAME_FIXED_ASPECT_RATIO;
		int minHeight = Math.max(Constants.GAME_FIXED_HEIGHT, minimum.height);
		// Account for rounding to the nearest height pixel when deriving the width limits.
		int minWidth = Math.max(Math.max(Constants.GAME_FIXED_WIDTH, minimum.width),
			(int) Math.ceil((minHeight - 0.5) * aspect));
		int maxWidth = (int) Math.min(maximum.width, Math.ceil((maximum.height + 0.5) * aspect) - 1);
		if (minWidth > maxWidth)
		{
			return requested;
		}

		// Either axis may have been used to calculate the other on a previous resize.
		if (requested.width >= minWidth && requested.width <= maxWidth
			&& requested.height >= minHeight && requested.height <= maximum.height
			&& (Math.round(requested.width / aspect) == requested.height
				|| Math.round(requested.height * aspect) == requested.width))
		{
			return requested;
		}

		int width = preserveWidth ? requested.width : (int) Math.round(requested.height * aspect);
		width = Ints.constrainToRange(width, minWidth, maxWidth);
		return new Dimension(width, (int) Math.round(width / aspect));
	}
}
