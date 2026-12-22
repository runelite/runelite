/*
 * Copyright (c) 2018, SomeoneWithAnInternetConnection
 * Copyright (c) 2018, oplosthee <https://github.com/oplosthee>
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
package net.runelite.client.plugins.metronome;

import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Preferences;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.SoundEffectID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.HotkeyListener;

@PluginDescriptor(
	name = "Metronome",
	description = "Play a sound on a specified tick to aid in efficient skilling",
	tags = {"skilling", "tick", "timers"},
	enabledByDefault = false
)
public class MetronomePlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private KeyManager keyManager;

	@Inject
	private MetronomePluginConfiguration config;

	private int tickCounter = 0;
	private boolean shouldTock = false;
	private boolean paused = false;

	private final HotkeyListener toggleHotkeyListener = new HotkeyListener(() -> config.toggleHotkey())
	{
		@Override
		public void hotkeyPressed()
		{
			// key events arrive on the AWT thread, but the tick state is used on the client thread
			clientThread.invoke(MetronomePlugin.this::togglePaused);
		}
	};

	@Provides
	MetronomePluginConfiguration provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(MetronomePluginConfiguration.class);
	}

	@Override
	protected void startUp()
	{
		paused = false;
		keyManager.registerKeyListener(toggleHotkeyListener);
	}

	@Override
	protected void shutDown()
	{
		keyManager.unregisterKeyListener(toggleHotkeyListener);
		resetTicks();
	}

	private void togglePaused()
	{
		paused = !paused;
		resetTicks();
	}

	private void resetTicks()
	{
		tickCounter = 0;
		shouldTock = false;
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (paused || config.tickCount() == 0)
		{
			return;
		}

		if (++tickCounter % config.tickCount() == 0)
		{
			// As playSoundEffect only uses the volume argument when the in-game volume isn't muted, sound effect volume
			// needs to be set to the value desired for ticks or tocks and afterwards reset to the previous value.
			Preferences preferences = client.getPreferences();
			int previousVolume = preferences.getSoundEffectVolume();

			if (shouldTock && config.tockVolume() > 0)
			{
				preferences.setSoundEffectVolume(config.tockVolume());
				client.playSoundEffect(SoundEffectID.GE_DOWN_AMOUNT, config.tockVolume());
			}
			else if (config.tickVolume() > 0)
			{
				preferences.setSoundEffectVolume(config.tickVolume());
				client.playSoundEffect(SoundEffectID.GE_UP_AMOUNT, config.tickVolume());
			}

			preferences.setSoundEffectVolume(previousVolume);

			shouldTock = !shouldTock;
		}
	}
}
