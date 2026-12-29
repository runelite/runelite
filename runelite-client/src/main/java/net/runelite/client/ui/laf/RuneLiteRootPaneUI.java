/*
 * Copyright (c) 2023 Adam <Adam@sigterm.info>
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
package net.runelite.client.ui.laf;

import com.formdev.flatlaf.ui.FlatRootPaneUI;
import com.formdev.flatlaf.ui.FlatWindowResizer;
import java.awt.Rectangle;
import java.beans.PropertyChangeEvent;
import javax.swing.JComponent;
import javax.swing.plaf.ComponentUI;

public class RuneLiteRootPaneUI extends FlatRootPaneUI
{
	public static final String PROP_RUNELITE_TITLEBAR = "runelite.titleBar";
	public static final String PROP_RESIZE_BEGIN = "runelite.resizeBegin";
	public static final String PROP_RESIZE_UPDATE = "runelite.resizeUpdate";
	public static final String PROP_RESIZE_END = "runelite.resizeEnd";

	private FlatWindowResizer aspectResizer;

	public static ComponentUI createUI(JComponent c)
	{
		return new RuneLiteRootPaneUI();
	}

	public void setAspectResizeEnabled(boolean enabled)
	{
		if (enabled && windowResizer == null && aspectResizer == null)
		{
			// Native decorations own the outer border. Use FlatLaf's resize handles
			// inside the window so we receive the mouse release on those platforms.
			aspectResizer = createWindowResizer();
			aspectResizer.doLayout();
		}
		else if (!enabled && aspectResizer != null)
		{
			aspectResizer.uninstall();
			aspectResizer = null;
		}
	}

	@Override
	public void uninstallUI(JComponent c)
	{
		setAspectResizeEnabled(false);
		super.uninstallUI(c);
	}

	@Override
	protected FlatWindowResizer createWindowResizer()
	{
		return new FlatWindowResizer.WindowResizer(rootPane)
		{
			@Override
			protected void beginResizing(int resizeDir)
			{
				super.beginResizing(resizeDir);
				resizeEvent(PROP_RESIZE_BEGIN);
			}

			@Override
			protected void setWindowBounds(Rectangle bounds)
			{
				Rectangle previous = getWindowBounds();
				super.setWindowBounds(bounds);
				if (previous.width != bounds.width || previous.height != bounds.height)
				{
					resizeEvent(PROP_RESIZE_UPDATE);
				}
			}

			@Override
			protected void endResizing()
			{
				super.endResizing();
				resizeEvent(PROP_RESIZE_END);
			}
		};
	}

	private void resizeEvent(String key)
	{
		Object listener = rootPane.getClientProperty(key);
		if (listener instanceof Runnable)
		{
			((Runnable) listener).run();
		}
	}

	@Override
	public void propertyChange(PropertyChangeEvent e)
	{
		super.propertyChange(e);

		if (e.getPropertyName().equals(PROP_RUNELITE_TITLEBAR))
		{
			boolean titleBar = rootPane.getClientProperty(PROP_RUNELITE_TITLEBAR) == Boolean.TRUE;
			if (!titleBar)
			{
				throw new IllegalStateException();
			}

			setTitlePane(createTitlePane());

			rootPane.setLayout(createRootLayout());
		}
	}
}
