/*
 * Copyright (c) 2026, DataHoarder6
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
package net.runelite.client.plugins.gpu;

import java.nio.IntBuffer;
import net.runelite.api.Model;
import net.runelite.api.Projection;
import static org.junit.Assert.assertEquals;
import org.junit.Before;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ModelUploaderTest
{
	private static final int FACE_INTS = (VAO.VERT_SIZE >> 2) * 3;
	private static final float PROJECTION_DEPTH = 1000f;

	private static final Projection PROJECTION = new Projection()
	{
		@Override
		public float[] project(float x, float y, float z)
		{
			return project(x, y, z, new float[3]);
		}

		@Override
		public float[] project(float x, float y, float z, float[] out)
		{
			out[0] = x;
			out[1] = y;
			out[2] = z + PROJECTION_DEPTH;
			return out;
		}
	};

	private ModelUploader uploader;
	private GpuPlugin.RenderThread renderThread;

	@Before
	public void before()
	{
		uploader = new ModelUploader();
		renderThread = new GpuPlugin.RenderThread();
		renderThread.modelUploader = uploader;
	}

	@Test
	public void clampsDistanceAtModelDiameter()
	{
		// radius 28, diameter 55, and all vertices 27 units in front of the origin:
		// distance = 28 + 27 = 55, which is outside the [0, 55) sort buckets.
		Model model = model(28, 55, faces(new int[]{0x111}, new float[][]{{27, 27, 27}}));

		IntBuffer opaque = IntBuffer.allocate(FACE_INTS * 4);
		IntBuffer alpha = IntBuffer.allocate(FACE_INTS * 4);
		uploadSortedModel(model, opaque, alpha);

		assertEquals(FACE_INTS, opaque.position() + alpha.position());
	}

	@Test
	public void clampsDistanceBeforeSorting()
	{
		// face 0 is beyond the far bucket limit, face 1 is within bounds; the clamped
		// face sorts first (farthest) and the in-range face follows it.
		Model model = model(28, 55, faces(
			new int[]{0x111, 0x222},
			new float[][]{{27, 27, 27}, {0, 0, 0}}));

		IntBuffer opaque = IntBuffer.allocate(FACE_INTS * 4);
		IntBuffer alpha = IntBuffer.allocate(FACE_INTS * 4);
		uploadSortedModel(model, opaque, alpha);

		assertEquals(FACE_INTS * 2, opaque.position() + alpha.position());
		IntBuffer output = alpha.position() > 0 ? alpha : opaque;
		assertEquals(0xff000000 | 0x111, output.get(3));
		assertEquals(0xff000000 | 0x222, output.get(FACE_INTS + 3));
	}

	@Test
	public void clampsNegativeDistance()
	{
		// radius 5 with vertices 6 units behind the origin: distance = 5 - 6 = -1.
		Model model = model(5, 10, faces(new int[]{0x111}, new float[][]{{-6, -6, -6}}));

		IntBuffer opaque = IntBuffer.allocate(FACE_INTS * 4);
		IntBuffer alpha = IntBuffer.allocate(FACE_INTS * 4);
		uploadSortedModel(model, opaque, alpha);

		assertEquals(FACE_INTS, opaque.position() + alpha.position());
	}

	@Test
	public void zeroDiameterDoesNotReuseStaleBuckets()
	{
		// First model leaves face 1 in the first sort bucket.
		Model first = model(5, 10, faces(
			new int[]{0x111, 0x222},
			new float[][]{{0, 0, 0}, {-5, -5, -5}}));
		IntBuffer opaque = IntBuffer.allocate(FACE_INTS * 4);
		IntBuffer alpha = IntBuffer.allocate(FACE_INTS * 4);
		uploadSortedModel(first, opaque, alpha);
		assertEquals(FACE_INTS * 2, opaque.position() + alpha.position());

		// A model with no bounds must not emit the previous model's bucket contents.
		opaque.clear();
		alpha.clear();
		Model empty = model(0, 0, faces(new int[]{0x333}, new float[][]{{0, 0, 0}}));
		uploadSortedModel(empty, opaque, alpha);

		assertEquals(0, opaque.position() + alpha.position());
	}

	private void uploadSortedModel(Model model, IntBuffer opaque, IntBuffer alpha)
	{
		uploader.uploadSortedModel(renderThread, PROJECTION, model, 0, 0, 0, 0,
			0, 0, 0, opaque, alpha, false);
	}

	private static Model model(int radius, int diameter, FaceData faces)
	{
		Model model = mock(Model.class);
		when(model.getVerticesCount()).thenReturn(faces.x.length);
		when(model.getVerticesX()).thenReturn(faces.x);
		when(model.getVerticesY()).thenReturn(faces.y);
		when(model.getVerticesZ()).thenReturn(faces.z);
		when(model.getFaceCount()).thenReturn(faces.colors.length);
		when(model.getFaceIndices1()).thenReturn(faces.i1);
		when(model.getFaceIndices2()).thenReturn(faces.i2);
		when(model.getFaceIndices3()).thenReturn(faces.i3);
		when(model.getFaceColors1()).thenReturn(faces.colors);
		when(model.getFaceColors2()).thenReturn(faces.colors);
		when(model.getFaceColors3()).thenReturn(faces.colors);
		when(model.getTransparency()).thenReturn((byte) -1);
		when(model.getRadius()).thenReturn(radius);
		when(model.getDiameter()).thenReturn(diameter);
		return model;
	}

	private static FaceData faces(int[] colors, float[][] zByFace)
	{
		int n = colors.length;
		float[] x = new float[n * 3];
		float[] y = new float[n * 3];
		float[] z = new float[n * 3];
		int[] i1 = new int[n];
		int[] i2 = new int[n];
		int[] i3 = new int[n];
		for (int f = 0; f < n; f++)
		{
			int v = f * 3;
			i1[f] = v;
			i2[f] = v + 1;
			i3[f] = v + 2;
			x[v] = -10;
			y[v] = 10;
			z[v] = zByFace[f][0];
			x[v + 1] = 10;
			y[v + 1] = 10;
			z[v + 1] = zByFace[f][1];
			x[v + 2] = 0;
			y[v + 2] = -10;
			z[v + 2] = zByFace[f][2];
		}
		return new FaceData(x, y, z, i1, i2, i3, colors);
	}

	private static final class FaceData
	{
		final float[] x, y, z;
		final int[] i1, i2, i3, colors;

		FaceData(float[] x, float[] y, float[] z, int[] i1, int[] i2, int[] i3, int[] colors)
		{
			this.x = x;
			this.y = y;
			this.z = z;
			this.i1 = i1;
			this.i2 = i2;
			this.i3 = i3;
			this.colors = colors;
		}
	}
}
