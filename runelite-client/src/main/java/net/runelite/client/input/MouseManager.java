/*
 * Copyright (c) 2018, Adam <Adam@sigterm.info>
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
package net.runelite.client.input;

import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.RuneLiteConfig;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import net.runelite.client.config.Keybind;

@Singleton
public class MouseManager
{
	private final List<MouseListener> mouseListeners = new CopyOnWriteArrayList<>();
	private final List<MouseWheelListener> mouseWheelListeners = new CopyOnWriteArrayList<>();

	private final RuneLiteConfig runeLiteConfig;

	@Inject
	private MouseManager(RuneLiteConfig runeLiteConfig)
	{
		this.runeLiteConfig = runeLiteConfig;
	}

	public void registerMouseListener(MouseListener mouseListener)
	{
		if (!mouseListeners.contains(mouseListener))
		{
			mouseListeners.add(mouseListener);
		}
	}

	public void registerMouseListener(int position, MouseListener mouseListener)
	{
		mouseListeners.add(position, mouseListener);
	}

	public void unregisterMouseListener(MouseListener mouseListener)
	{
		mouseListeners.remove(mouseListener);
	}

	public void registerMouseWheelListener(MouseWheelListener mouseWheelListener)
	{
		if (!mouseWheelListeners.contains(mouseWheelListener))
		{
			mouseWheelListeners.add(mouseWheelListener);
		}
	}

	public void registerMouseWheelListener(int position, MouseWheelListener mouseWheelListener)
	{
		mouseWheelListeners.add(position, mouseWheelListener);
	}

	public void unregisterMouseWheelListener(MouseWheelListener mouseWheelListener)
	{
		mouseWheelListeners.remove(mouseWheelListener);
	}

	public MouseEvent processMousePressed(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		checkExtraMouseButtons(mouseEvent);
		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mousePressed(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	public MouseEvent processMouseReleased(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		checkExtraMouseButtons(mouseEvent);
		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mouseReleased(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	public MouseEvent processMouseClicked(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		checkExtraMouseButtons(mouseEvent);
		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mouseClicked(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	private void checkExtraMouseButtons(MouseEvent mouseEvent)
	{
		// Prevent extra mouse buttons from being passed into the client if they are blocked
		// Otherwise, consumes event and generates synthetic key event in its place
		int button = mouseEvent.getButton();
		if (button < Keybind.FIRST_EXTRA_MOUSE_BUTTON || !runeLiteConfig.blockExtraMouseButtons())
		{
			return;
		}
		mouseEvent.consume();

		// Selects correct KeyEvent ID based on press/release
		int keyEventId;
		switch (mouseEvent.getID())
		{
			case MouseEvent.MOUSE_PRESSED:
				keyEventId = KeyEvent.KEY_PRESSED;
				break;
			case MouseEvent.MOUSE_RELEASED:
				keyEventId = KeyEvent.KEY_RELEASED;
			default:
				return;
		}

		Component canvas = mouseEvent.getComponent();
		if (!canvas.isFocusOwner())
		{
			return;
		}

		// Gathers modifiers to insert into synthetic key event
		int modifiers = mouseEvent.getModifiersEx() & (
				InputEvent.SHIFT_DOWN_MASK | InputEvent.CTRL_DOWN_MASK
						| InputEvent.ALT_DOWN_MASK | InputEvent.META_DOWN_MASK
						| InputEvent.ALT_GRAPH_DOWN_MASK);
		int keyCode = Keybind.MOUSE_BUTTON_KEY_CODE_BASE + button;

		//Builds key event
		KeyEvent keyEvent = new KeyEvent(
				canvas, keyEventId, mouseEvent.getWhen(), modifiers,
				keyCode, KeyEvent.CHAR_UNDEFINED)
		{
			@Override
			public int getExtendedKeyCode()
			{
				return keyCode;
			}
		};

		// Dispatches synthetic key event
		KeyboardFocusManager.getCurrentKeyboardFocusManager()
				.redispatchEvent(canvas, keyEvent);
	}

	public MouseEvent processMouseEntered(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mouseEntered(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	public MouseEvent processMouseExited(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mouseExited(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	public MouseEvent processMouseDragged(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mouseDragged(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	public MouseEvent processMouseMoved(MouseEvent mouseEvent)
	{
		if (mouseEvent.isConsumed())
		{
			return mouseEvent;
		}

		for (MouseListener mouseListener : mouseListeners)
		{
			mouseEvent = mouseListener.mouseMoved(mouseEvent);
			if (mouseEvent.isConsumed())
			{
				break;
			}
		}
		return mouseEvent;
	}

	public MouseWheelEvent processMouseWheelMoved(MouseWheelEvent mouseWheelEvent)
	{
		if (mouseWheelEvent.isConsumed())
		{
			return mouseWheelEvent;
		}

		for (MouseWheelListener mouseWheelListener : mouseWheelListeners)
		{
			mouseWheelEvent = mouseWheelListener.mouseWheelMoved(mouseWheelEvent);
			if (mouseWheelEvent.isConsumed())
			{
				break;
			}
		}
		return mouseWheelEvent;
	}
}
