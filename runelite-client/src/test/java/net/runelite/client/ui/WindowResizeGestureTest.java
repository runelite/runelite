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

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WindowResizeGestureTest
{
	private final WindowResizeGesture gesture = new WindowResizeGesture();

	@Test
	public void aResizeIsCompletedExactlyOnceOnRelease()
	{
		gesture.begin();
		gesture.resized();
		gesture.resized();
		assertTrue(gesture.isActive());
		assertTrue(gesture.end());
		assertFalse(gesture.isActive());
		assertFalse(gesture.end());
	}

	@Test
	public void aPressWithoutAResizeDoesNotTriggerCorrection()
	{
		gesture.begin();
		assertFalse(gesture.end());
	}

	@Test
	public void anUnobservedOrCancelledResizeDoesNotTriggerCorrection()
	{
		gesture.resized();
		assertFalse(gesture.end());
		gesture.begin();
		gesture.resized();
		gesture.cancel();
		assertFalse(gesture.end());
	}
}
