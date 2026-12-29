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

import java.awt.Point;
import java.awt.Rectangle;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WindowResizeGestureTest
{
	private final WindowResizeGesture gesture = new WindowResizeGesture();

	@Test
	public void pausedCornerDragWaitsForRelease()
	{
		gesture.reset(new Rectangle(100, 100, 800, 530));
		Rectangle widened = new Rectangle(100, 100, 1020, 630);
		Point corner = new Point(1120, 730);
		gesture.resized(widened, corner);
		assertTrue(gesture.isActive(WindowResizeGesture.Buttons.PRESSED, corner));
		assertTrue(gesture.isActive(WindowResizeGesture.Buttons.PRESSED, corner));

		Rectangle reversed = new Rectangle(100, 100, 870, 570);
		Point newCorner = new Point(970, 670);
		gesture.resized(reversed, newCorner);
		assertTrue(gesture.isActive(WindowResizeGesture.Buttons.PRESSED, newCorner));
		assertFalse(gesture.isActive(WindowResizeGesture.Buttons.RELEASED, newCorner));
	}

	@Test
	public void compositorGrabFallsBackToPointerLeavingCorner()
	{
		gesture.reset(new Rectangle(100, 100, 800, 530));
		gesture.resized(new Rectangle(100, 100, 1020, 630), new Point(1120, 730));
		assertTrue(gesture.isActive(WindowResizeGesture.Buttons.UNKNOWN, new Point(1120, 730)));
		gesture.resized(new Rectangle(100, 100, 870, 570), new Point(1120, 730));
		assertTrue(gesture.isActive(WindowResizeGesture.Buttons.UNKNOWN, new Point(1120, 730)));
		assertFalse(gesture.isActive(WindowResizeGesture.Buttons.UNKNOWN, new Point(840, 540)));
	}

	@Test
	public void programmaticResizeDoesNotRequirePointerMovement()
	{
		gesture.reset(new Rectangle(100, 100, 800, 530));
		Point pointer = new Point(550, 450);
		gesture.resized(new Rectangle(100, 100, 1020, 630), pointer);
		assertFalse(gesture.isActive(WindowResizeGesture.Buttons.UNKNOWN, pointer));
	}
}
