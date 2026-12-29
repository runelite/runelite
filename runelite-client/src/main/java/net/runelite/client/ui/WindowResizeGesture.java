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

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.platform.unix.X11;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.ptr.IntByReference;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import javax.annotation.Nullable;
import net.runelite.client.util.OSType;

final class WindowResizeGesture
{
	private static final int EDGE_TOLERANCE = 16;
	private static final int LEFT = 1;
	private static final int TOP = 2;
	private static final int RIGHT = 4;
	private static final int BOTTOM = 8;
	private static final boolean WAYLAND_SESSION = "wayland".equals(System.getenv("XDG_SESSION_TYPE"))
		|| System.getenv("WAYLAND_DISPLAY") != null;

	enum Buttons
	{
		PRESSED,
		RELEASED,
		UNKNOWN
	}

	private Rectangle bounds;
	private int edges;
	@Nullable
	private Point lastEdgePointer;

	void reset(Rectangle bounds)
	{
		this.bounds = bounds;
		edges = 0;
		lastEdgePointer = null;
	}

	void moved(Rectangle current)
	{
		if (current.width == bounds.width && current.height == bounds.height)
		{
			bounds = current;
		}
	}

	void resized(Rectangle current, @Nullable Point pointer)
	{
		int changingEdges = 0;
		if (current.width != bounds.width)
		{
			changingEdges |= current.x != bounds.x ? LEFT : RIGHT;
		}
		if (current.height != bounds.height)
		{
			changingEdges |= current.y != bounds.y ? TOP : BOTTOM;
		}

		if (pointer != null)
		{
			int movingEdges = changingEdges & (nearEdges(bounds, pointer) | nearEdges(current, pointer));
			if (movingEdges != 0)
			{
				edges = movingEdges;
				lastEdgePointer = pointer;
			}
		}
		bounds = current;
	}

	boolean isActive(Buttons buttons, @Nullable Point pointer)
	{
		if (buttons != Buttons.UNKNOWN)
		{
			return buttons == Buttons.PRESSED;
		}

		// A compositor grab can hide the release from XWayland. In that case,
		// wait for the pointer to move away from the edge that was being dragged.
		return pointer != null && ((edges & nearEdges(bounds, pointer)) != 0 || pointer.equals(lastEdgePointer));
	}

	private static int nearEdges(Rectangle area, Point pointer)
	{
		int near = 0;
		if (pointer.y >= area.y - EDGE_TOLERANCE && pointer.y <= area.y + area.height + EDGE_TOLERANCE)
		{
			if (Math.abs(pointer.x - area.x) <= EDGE_TOLERANCE)
			{
				near |= LEFT;
			}
			if (Math.abs(pointer.x - (area.x + area.width)) <= EDGE_TOLERANCE)
			{
				near |= RIGHT;
			}
		}
		if (pointer.x >= area.x - EDGE_TOLERANCE && pointer.x <= area.x + area.width + EDGE_TOLERANCE)
		{
			if (Math.abs(pointer.y - area.y) <= EDGE_TOLERANCE)
			{
				near |= TOP;
			}
			if (Math.abs(pointer.y - (area.y + area.height)) <= EDGE_TOLERANCE)
			{
				near |= BOTTOM;
			}
		}
		return near;
	}

	@Nullable
	static Point pointerLocation()
	{
		PointerInfo pointer = MouseInfo.getPointerInfo();
		return pointer == null ? null : pointer.getLocation();
	}

	static Buttons mouseButtons()
	{
		try
		{
			switch (OSType.getOSType())
			{
				case Windows:
					// GetAsyncKeyState returns the current physical button state in the high bit.
					User32 user32 = User32.INSTANCE;
					return user32.GetAsyncKeyState(0x01) < 0 || user32.GetAsyncKeyState(0x02) < 0
						|| user32.GetAsyncKeyState(0x04) < 0 ? Buttons.PRESSED : Buttons.RELEASED;
				case MacOS:
					return MacMouse.INSTANCE.CGEventSourceButtonState(0, 0) != 0
						|| MacMouse.INSTANCE.CGEventSourceButtonState(0, 1) != 0
						|| MacMouse.INSTANCE.CGEventSourceButtonState(0, 2) != 0 ? Buttons.PRESSED : Buttons.RELEASED;
				case Linux:
					return x11MouseButtons();
				default:
					return Buttons.UNKNOWN;
			}
		}
		catch (LinkageError ignored)
		{
			return Buttons.UNKNOWN;
		}
	}

	private static Buttons x11MouseButtons()
	{
		X11 x11 = X11.INSTANCE;
		X11.Display display = x11.XOpenDisplay(null);
		if (display == null)
		{
			return Buttons.UNKNOWN;
		}

		try
		{
			IntByReference mask = new IntByReference();
			if (!x11.XQueryPointer(display, x11.XDefaultRootWindow(display), new X11.WindowByReference(),
				new X11.WindowByReference(), new IntByReference(), new IntByReference(), new IntByReference(),
				new IntByReference(), mask))
			{
				return Buttons.UNKNOWN;
			}
			if ((mask.getValue() & (X11.Button1Mask | X11.Button2Mask | X11.Button3Mask)) != 0)
			{
				return Buttons.PRESSED;
			}
			return WAYLAND_SESSION ? Buttons.UNKNOWN : Buttons.RELEASED;
		}
		finally
		{
			x11.XCloseDisplay(display);
		}
	}

	interface MacMouse extends Library
	{
		MacMouse INSTANCE = Native.load("ApplicationServices", MacMouse.class);

		// Quartz combined session state (0), with left, right and middle buttons (0–2).
		byte CGEventSourceButtonState(int sourceState, int button);
	}
}
