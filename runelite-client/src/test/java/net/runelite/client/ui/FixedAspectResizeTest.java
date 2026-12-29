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

import java.awt.Dimension;
import net.runelite.api.Constants;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class FixedAspectResizeTest
{
	private static final Dimension FIXED = Constants.GAME_FIXED_SIZE;
	private static final Dimension UNBOUNDED = new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);

	@Test
	public void preservesResizeAxis()
	{
		Dimension doubleSize = new Dimension(1530, 1006);
		assertEquals(doubleSize, FixedAspectResize.constrain(new Dimension(1530, 503), FIXED, FIXED, UNBOUNDED));
		assertEquals(doubleSize, FixedAspectResize.constrain(new Dimension(765, 1006), FIXED, FIXED, UNBOUNDED));
	}

	@Test
	public void respectsMinimumGameSize()
	{
		assertEquals(FIXED, FixedAspectResize.constrain(new Dimension(600, 300), FIXED, FIXED, UNBOUNDED));
		assertEquals(new Dimension(1004, 660), FixedAspectResize.constrain(
			new Dimension(830, 660), null, new Dimension(765, 660), UNBOUNDED));
	}

	@Test
	public void fitsWithinMaximumGameSize()
	{
		assertEquals(new Dimension(1217, 800), FixedAspectResize.constrain(
			new Dimension(1600, 750), FIXED, FIXED, new Dimension(1600, 800)));
		assertEquals(new Dimension(1100, 723), FixedAspectResize.constrain(
			new Dimension(765, 900), FIXED, FIXED, new Dimension(1100, 900)));
	}

	@Test
	public void preservesSizeWhenConstraintCannotFit()
	{
		Dimension requested = new Dimension(900, 600);
		assertEquals(requested, FixedAspectResize.constrain(requested, null,
			new Dimension(765, 600), new Dimension(900, 700)));
	}

	@Test
	public void roundedSizesAreStable()
	{
		Dimension fromWidth = FixedAspectResize.constrain(new Dimension(1000, 800), null, FIXED, UNBOUNDED);
		Dimension fromHeight = FixedAspectResize.constrain(new Dimension(765, 666), FIXED, FIXED, UNBOUNDED);
		assertEquals(new Dimension(1000, 658), fromWidth);
		assertEquals(new Dimension(1013, 666), fromHeight);
		assertEquals(fromWidth, FixedAspectResize.constrain(fromWidth, fromWidth, FIXED, UNBOUNDED));
		assertEquals(fromHeight, FixedAspectResize.constrain(fromHeight, fromHeight, FIXED, UNBOUNDED));
	}
}
