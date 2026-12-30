/*
 * Copyright (c) 2017, Adam <Adam@sigterm.info>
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
package net.runelite.client.plugins.prayer;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

class PrayerFlickOverlay extends Overlay
{
	private final Client client;
	private final PrayerConfig config;
	private final PrayerPlugin plugin;

	@Inject
	private PrayerFlickOverlay(Client client, PrayerConfig config, PrayerPlugin plugin)
	{
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		this.client = client;
		this.config = config;
		this.plugin = plugin;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		// If there are no prayers active or flick location is set to the prayer bar we don't require the flick helper
		if ((!plugin.isPrayersActive() && !config.prayerFlickAlwaysOn())
			|| config.prayerFlickLocation().equals(PrayerFlickLocation.NONE)
			|| config.prayerFlickLocation().equals(PrayerFlickLocation.PRAYER_BAR))
		{
			return null;
		}

		Widget prayerIndicator = client.getWidget(InterfaceID.Orbs.PRAYER_INDICATOR);
		if (prayerIndicator == null || prayerIndicator.isHidden())
		{
			prayerIndicator = client.getWidget(InterfaceID.OrbsNomap.PRAYER_INDICATOR);
		}
		if (prayerIndicator == null || prayerIndicator.isHidden())
		{
			return null;
		}

		Rectangle bounds = prayerIndicator.getBounds();
		if (bounds.getX() <= 0)
		{
			return null;
		}

		double t = plugin.getTickProgress();

		int xOffset = (int) (-Math.cos(t) * bounds.width / 2) + bounds.width / 2;
		int indicatorHeight = (int) (Math.sin(t) * bounds.height);

		int yOffset = (bounds.height / 2) - (indicatorHeight / 2);

		graphics.setColor(config.prayerFlickColor());
		graphics.fillRect(bounds.x + xOffset, bounds.y + yOffset, 1, indicatorHeight);
		return null;
	}
}
