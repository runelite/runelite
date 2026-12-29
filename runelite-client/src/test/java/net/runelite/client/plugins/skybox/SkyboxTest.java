/*
 * Copyright (c) 2019 Abex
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
package net.runelite.client.plugins.skybox;

import com.google.common.base.Strings;
import com.google.common.io.CharSource;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.TextureProvider;
import net.runelite.api.WorldView;
import net.runelite.api.events.BeforeRender;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.mockito.ArgumentMatchers.intThat;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.MockitoJUnitRunner;

@Slf4j
@RunWith(MockitoJUnitRunner.class)
public class SkyboxTest
{
	@Mock
	private Client client;
	@Mock
	private WorldView top;
	@Mock
	private SkyboxPluginConfig config;
	@Mock
	private Skybox skybox;
	@InjectMocks
	private SkyboxPlugin plugin;

	private void setUpCamera()
	{
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getTopLevelWorldView()).thenReturn(top);
		when(client.getWorldView(WorldView.TOPLEVEL)).thenReturn(top);
		when(client.getTextureProvider()).thenReturn(mock(TextureProvider.class));
	}

	@Test
	public void testInstanceSkyColor() throws IOException
	{
		plugin.startUp();
		setUpCamera();
		when(config.customOtherColor()).thenReturn(Color.BLACK);
		when(top.isInstance()).thenReturn(true);
		when(top.getBaseY()).thenReturn(9600);
		when(client.getBaseY()).thenReturn(9600);
		// The focal chunk is missing, but the adjacent chunk maps to Lumbridge.
		int[][][] chunks = {{{-1, (3232 / 8 << 14) | (3232 / 8 << 3)}}};
		when(top.getInstanceTemplateChunks()).thenReturn(chunks);
		when(client.getInstanceTemplateChunks()).thenReturn(chunks);

		plugin.onBeforeRender(new BeforeRender());
		verify(client).setSkyboxColor(0);
		verifyNoInteractions(config);

		when(client.getCameraFocalPointZ()).thenReturn(8 * 128f);
		plugin.onBeforeRender(new BeforeRender());
		verify(client).setSkyboxColor(intThat(rgb -> rgb != 0));

		// Prifddinas maps to the surface, even though its template is above the Y cutoff.
		when(config.customOverworldColor()).thenReturn(Color.BLUE);
		chunks[0][0][1] = (3200 / 8 << 14) | (6016 / 8 << 3);
		plugin.onBeforeRender(new BeforeRender());
		verify(client).setSkyboxColor(Color.BLUE.getRGB());

		chunks[0][0][1] = (3200 / 8 << 14) | (4160 / 8 << 3);
		plugin.onBeforeRender(new BeforeRender());
		verify(client).setSkyboxColor(Color.BLACK.getRGB());
	}

	@Test
	public void testCameraFocalPoint()
	{
		// While sailing, both the override and the skybox sample use the top-level focal point.
		setUpCamera();
		when(top.getBaseY()).thenReturn(4152);
		when(client.getCameraFocalPointX()).thenReturn(640f);
		when(client.getCameraFocalPointZ()).thenReturn(7 * 128f);
		when(config.customOverworldColor()).thenReturn(Color.BLUE);
		plugin.onBeforeRender(new BeforeRender());
		verify(client).setSkyboxColor(Color.BLUE.getRGB());

		when(config.customOverworldColor()).thenReturn(null);
		plugin.onBeforeRender(new BeforeRender());
		verify(skybox).getColorForPoint(7.5, 4162.5, 5, 4159, 0, 0, null);
	}

	@Test
	public void testLoadSimple() throws IOException
	{
		Skybox skybox = new Skybox(CharSource.wrap("bounds 0 0 100 100 #00F // R 0 0 100 100\r\nr 99 99").openStream(), "simple");
		Assert.assertEquals(0, skybox.getColorForPoint(0, 0, 0, 0, 0, 1, null));
		int x = (99 * 64) + 32;
		int y = (99 * 64) + 32;
		Assert.assertEquals(0x0000FF, skybox.getColorForPoint(x, y, x, y, 0, 1, null));
	}

	@Test
	public void testLoadActual() throws IOException
	{
		long start;
		Skybox skybox;
		try (InputStream in = SkyboxPlugin.class.getResourceAsStream("skybox.txt"))
		{
			start = System.nanoTime();
			skybox = new Skybox(in, "skybox.txt");
		}
		log.info("Parse took {}ms", (System.nanoTime() - start) / 1_000_000);

		String skyboxFile = System.getProperty("skyboxExport");
		if (!Strings.isNullOrEmpty(skyboxFile))
		{
			start = System.nanoTime();
			BufferedImage img = skybox.render(1f, 0, 0, null);
			long time = System.nanoTime() - start;
			log.info("Map render took {}ms", time / 1_000_000);
			log.info("Single render takes ~{}ns/frame", time / (img.getWidth() * img.getHeight()));
			ImageIO.write(img, "png", new File(skyboxFile));
		}

		Assert.assertNotEquals(skybox.getColorForPoint(3232, 3232, 3232, 3232, 0, .9, null), 0); // Lumbridge will never be black
	}
}
