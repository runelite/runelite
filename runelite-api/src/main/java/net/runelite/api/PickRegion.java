/*
 * Copyright (c) 2026, TheHolyWaffle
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
package net.runelite.api;

import java.awt.Rectangle;
import java.util.Arrays;

/**
 * Reproduces the client's own mouse-pick test for a model, so the clickbox is the set of
 * canvas pixels at which the client would actually add the object to the menu.
 * <p>
 * The client tests a pixel in two stages:
 * <ol>
 * <li>a segment from the near to the far plane under the cursor is tested against the model's
 * axis-aligned box (separating axis test, integer maths). The segment endpoints are rounded to whole units
 * relative to a pick camera; with GPU on, the top level pick camera is the scene's integer camera, which is not the
 * camera the scene is drawn from.</li>
 * <li>unless the model uses its bounding box only, some face's screen-space bounding box,
 * padded by 5 pixels on each side (inclusive), must contain the cursor.</li>
 * </ol>
 * There are four variants (GPU or software renderer, top level or sub world view), each with its own rounding; all
 * are reproduced here. The software renderer also culls whole models against the view frustum before it tests
 * anything, and both renderers have fixed size buffers that models must fit in.
 * <p>
 * The client only picks while the cursor is inside the viewport. The region is computed a little beyond the
 * viewport, so an outline drawn from it continues past the edge instead of closing along it, but the returned
 * shape only contains pixels inside the viewport.
 */
final class PickRegion
{
	static final int FACE_PAD = 5;
	static final int NEAR = 50;
	static final int GPU_FAR = 13312;
	// software renderer far plane: 210 units per tile of its draw distance, which is 25 tiles unless changed with
	// the ::setdrawdistance command, and the client does not expose it
	static final int DEFAULT_DRAW_DISTANCE = 25;
	static final int CPU_FAR = DEFAULT_DRAW_DISTANCE * 210;
	// fq.ap etc.: static per-vertex buffers both renderers project into; the GPU pick skips larger models and the
	// software renderer throws on them
	static final int MAX_VERTICES = 6500;
	// software renderer per-face buffers; it throws at the first face past them, after testing the ones before
	static final int MAX_FACES = 6500;
	// software renderer depth buckets: models with a larger diameter are neither drawn nor picked
	static final int MAX_DIAMETER = 6000;
	// how far past the viewport the region is computed, so outlines do not close along the viewport edge
	static final int MARGIN = 16;

	static final int TOP_GPU = 0, TOP_CPU = 1, SUB_GPU = 2, SUB_CPU = 3;

	private PickRegion()
	{
	}

	/**
	 * Camera and viewport parameters of one frame's pick test.
	 */
	static final class View
	{
		int mode;
		// top level: integer camera (x, height, north) and its trig
		int camX, camY, camZ;
		float pitchSin, pitchCos, yawSin, yawCos;
		// sub world view: projection matrix (FloatProjection order)
		float[] matrix;
		// viewport size and offset, zoom
		int vpX, vpY, vpW, vpH, zoom;
		// software renderer far plane
		int far = CPU_FAR;
		// projection the GPU face test projects vertices with
		Projection projection;

		// derived by prepare()
		int centerX, centerY;
		// software renderer, top level: integer pitch/yaw trig for its frustum cull, or valid = false if unknown
		boolean intTrig;
		int pitchSinI, pitchCosI, yawSinI, yawCosI;
		// sub world view: the client's inverse of the matrix and the pick camera (inverse * origin)
		float[] inverse;
		float camXf, camYf, camZf;
		int camXi, camYi, camZi;

		boolean gpu()
		{
			return mode == TOP_GPU || mode == SUB_GPU;
		}

		View prepare()
		{
			centerX = vpW / 2;
			centerY = vpH / 2;
			if (mode == TOP_CPU)
			{
				int pitch = angle(pitchSin, pitchCos), yaw = angle(yawSin, yawCos);
				intTrig = pitch >= 0 && yaw >= 0;
				if (intTrig)
				{
					pitchSinI = Perspective.SINE14[pitch];
					pitchCosI = Perspective.COSINE14[pitch];
					yawSinI = Perspective.SINE14[yaw];
					yawCosI = Perspective.COSINE14[yaw];
				}
			}
			else if (mode == SUB_GPU || mode == SUB_CPU)
			{
				inverse = PickMath.invert(matrix);
				camXf = PickMath.tx(inverse, 0.0F, 0.0F, 0.0F);
				camYf = PickMath.ty(inverse, 0.0F, 0.0F, 0.0F);
				camZf = PickMath.tz(inverse, 0.0F, 0.0F, 0.0F);
				camXi = (int) camXf;
				camYi = (int) camYf;
				camZi = (int) camZf;
			}
			return this;
		}

		/**
		 * @return the view for picking in {@code wv}, or null if the projection is not one the client picks with
		 */
		static View of(Client client, WorldView wv, Projection proj)
		{
			View v = new View();
			boolean gpu = client.isGpu();
			if (wv.isTopLevel())
			{
				if (!(proj instanceof IntProjection))
				{
					return null;
				}
				IntProjection ip = (IntProjection) proj;
				v.mode = gpu ? TOP_GPU : TOP_CPU;
				v.camX = ip.getCameraX();
				v.camY = ip.getCameraY();
				v.camZ = ip.getCameraZ();
				v.pitchSin = ip.getPitchSin();
				v.pitchCos = ip.getPitchCos();
				v.yawSin = ip.getYawSin();
				v.yawCos = ip.getYawCos();
			}
			else
			{
				if (!(proj instanceof FloatProjection))
				{
					return null;
				}
				v.mode = gpu ? SUB_GPU : SUB_CPU;
				v.matrix = ((FloatProjection) proj).getProjection().clone();
			}
			v.projection = proj;
			v.vpX = client.getViewportXOffset();
			v.vpY = client.getViewportYOffset();
			v.vpW = client.getViewportWidth();
			v.vpH = client.getViewportHeight();
			v.zoom = client.getScale();
			return v.prepare();
		}
	}

	/**
	 * The 14 bit angle whose table sin and cos are exactly (sin, cos), or -1.
	 */
	static int angle(float sin, float cos)
	{
		int a = (int) Math.round(Math.atan2(sin, cos) * (8192 / Math.PI));
		for (int d = 0; d <= 4; d++)
		{
			for (int s = -1; s <= 1; s += 2)
			{
				int i = (a + s * d) & 16383;
				if (Perspective.SINEF14[i] == sin && Perspective.COSINEF14[i] == cos)
				{
					return i;
				}
			}
		}
		for (int i = 0; i < 16384; i++)
		{
			if (Perspective.SINEF14[i] == sin && Perspective.COSINEF14[i] == cos)
			{
				return i;
			}
		}
		return -1;
	}

	/**
	 * Evaluates the client's pick test pixel by pixel, one row at a time. Each endpoint coordinate of the segment is a
	 * sum of a term that only depends on the row and one that only depends on the column; both are computed once
	 * (columns lazily, in a cache) and combined with exactly the operations the client performs for one cursor position,
	 * in its order, so the results are bit-identical to its test.
	 * <p>
	 * {@link #test} is kept small and free of per-mode branches so the JIT inlines it into the walks: in a sub world
	 * view, both renderers compute each coordinate as {@code (int) ((((row + column) + k) + t) - q) - i} (float
	 * addition is commutative, and adding or subtracting 0 does not change a value that is then truncated), with
	 * {@code q} = 0 for the software renderer and {@code i} = 0 for GPU.
	 */
	static final class Tester
	{
		private final View v;
		private final int mode;
		private final boolean top;
		final int bcx, bcy, bcz, ex, ey, ez;
		// column cache, direct mapped by column - base; tag is column - base + 1, so 0 (the initial value) is empty.
		// Only columns from base on may be tested.
		private final int base, columns, mask, shift;
		private final int[] tag;
		private final float[] col;
		// sub world view constants of the near (n) and far (f) endpoint coordinates: k (z term), t (translation),
		// q and i (pick camera, float or int)
		private final float knx, kny, knz, kfx, kfy, kfz, tx, ty, tz, qx, qy, qz;
		private final int ix, iy, iz;
		// row terms
		private int nearY, farY;
		// top level: the y parts of the test, which only depend on the row (rowHit false if no pixel of the row can
		// pass), and the products of the box extents with |hy|
		private boolean rowHit;
		private int rowHy, rowDy, ezAy, exAy;
		private float r0, r1, r2, r3, r4, r5;
		int py;
		Tester(View v, int bcx, int bcy, int bcz, int ex, int ey, int ez)
		{
			this(v, bcx, bcy, bcz, ex, ey, ez, Integer.MIN_VALUE / 2, 1 << 16);
		}

		/**
		 * @param base    lowest column that will be tested
		 * @param columns number of columns that will be tested, which sizes the column cache
		 */
		Tester(View v, int bcx, int bcy, int bcz, int ex, int ey, int ez, int base, int columns)
		{
			this.v = v;
			this.mode = v.mode;
			this.top = mode == TOP_GPU || mode == TOP_CPU;
			this.bcx = bcx;
			this.bcy = bcy;
			this.bcz = bcz;
			this.ex = ex;
			this.ey = ey;
			this.ez = ez;
			this.base = base;
			this.columns = columns;
			final int size = Integer.highestOneBit(Math.max(Math.min(columns, 512), 32) * 2 - 1);
			mask = size - 1;
			shift = top ? 2 : 3;
			tag = new int[size];
			col = new float[size << shift];
			if (top)
			{
				knx = kny = knz = kfx = kfy = kfz = tx = ty = tz = qx = qy = qz = 0;
				ix = iy = iz = 0;
			}
			else
			{
				final float[] m = v.inverse;
				final float near = NEAR, far = mode == SUB_GPU ? GPU_FAR : v.far;
				knx = near * m[8];
				kny = near * m[9];
				knz = near * m[10];
				kfx = far * m[8];
				kfy = far * m[9];
				kfz = far * m[10];
				tx = m[12];
				ty = m[13];
				tz = m[14];
				final boolean gpu = mode == SUB_GPU;
				qx = gpu ? v.camXf : 0;
				qy = gpu ? v.camYf : 0;
				qz = gpu ? v.camZf : 0;
				ix = gpu ? 0 : v.camXi;
				iy = gpu ? 0 : v.camYi;
				iz = gpu ? 0 : v.camZi;
			}
		}

		void row(int py)
		{
			this.py = py;
			final View v = this.v;
			final int dy = py - v.centerY;
			switch (mode)
			{
				case TOP_GPU:
				{
					final float ps = v.pitchSin, pc = v.pitchCos, ys = v.yawSin, yc = v.yawCos;
					int nY = dy * NEAR / v.zoom;
					int fY = dy * GPU_FAR / v.zoom;
					nearY = (int) ((float) nY * pc + ps * (float) NEAR);
					float nearD = pc * (float) NEAR - ps * (float) nY;
					farY = (int) ((float) fY * pc + ps * (float) GPU_FAR);
					float farD = pc * (float) GPU_FAR - ps * (float) fY;
					r0 = ys * nearD;
					r1 = yc * nearD;
					r2 = ys * farD;
					r3 = yc * farD;
					break;
				}
				case TOP_CPU:
				{
					final float ps = v.pitchSin, pc = v.pitchCos, ys = v.yawSin, yc = v.yawCos;
					float near = NEAR, far = v.far;
					float nY = (float) dy * near / (float) v.zoom;
					float fY = (float) dy * far / (float) v.zoom;
					nearY = (int) (nY * pc + near * ps);
					float nearD = pc * near - nY * ps;
					farY = (int) (fY * pc + far * ps);
					float farD = far * pc - ps * fY;
					r0 = ys * nearD;
					r1 = nearD * yc;
					r2 = ys * farD;
					r3 = farD * yc;
					break;
				}
				default:
				{
					// PickMath.tx/ty/tz with the y term per row
					final float[] m = v.inverse;
					float nY = dy * NEAR / v.zoom, fY = dy * (mode == SUB_GPU ? GPU_FAR : v.far) / v.zoom;
					r0 = nY * m[4];
					r1 = m[5] * nY;
					r2 = nY * m[6];
					r3 = fY * m[4];
					r4 = m[5] * fY;
					r5 = fY * m[6];
					break;
				}
			}
			if (top)
			{
				rowHy = (farY - nearY) / 2;
				rowDy = (nearY + farY) / 2 - bcy;
				final int ay = Math.abs(rowHy);
				rowHit = Math.abs(rowDy) <= ey + ay;
				ezAy = ez * ay;
				exAy = ex * ay;
			}
		}

		// computes column px's terms into cache slot s
		private void fill(int px, int s)
		{
			tag[s] = px - base + 1;
			final int o = s << shift;
			final View v = this.v;
			final float[] c = col;
			final int dx = px - v.centerX;
			switch (mode)
			{
				case TOP_GPU:
				{
					float nX = dx * NEAR / v.zoom, fX = dx * GPU_FAR / v.zoom;
					c[o] = nX * v.yawCos;
					c[o + 1] = v.yawSin * nX;
					c[o + 2] = fX * v.yawCos;
					c[o + 3] = v.yawSin * fX;
					break;
				}
				case TOP_CPU:
				{
					float nX = (float) dx * (float) NEAR / (float) v.zoom;
					float fX = (float) v.far * (float) dx / (float) v.zoom;
					c[o] = nX * v.yawCos;
					c[o + 1] = nX * v.yawSin;
					c[o + 2] = fX * v.yawCos;
					c[o + 3] = fX * v.yawSin;
					break;
				}
				default:
				{
					final float[] m = v.inverse;
					float nX = dx * NEAR / v.zoom;
					float fX = (mode == SUB_GPU ? dx * GPU_FAR : v.far * dx) / v.zoom;
					c[o] = nX * m[0];
					c[o + 1] = nX * m[1];
					c[o + 2] = nX * m[2];
					c[o + 3] = fX * m[0];
					c[o + 4] = fX * m[1];
					c[o + 5] = fX * m[2];
					break;
				}
			}
		}

		// offset of column px's terms in the cache
		private int column(int px)
		{
			final int s = (px - base) & mask;
			if (tag[s] != px - base + 1)
			{
				fill(px, s);
			}
			return s << shift;
		}

		/**
		 * The segment endpoints of pixel px on the current row, relative to the pick camera: near x, y, z, far x, y, z.
		 */
		void segment(int px, int[] out)
		{
			final int o = column(px);
			final float[] c = col;
			if (top)
			{
				out[0] = (int) (c[o] - r0);
				out[1] = nearY;
				out[2] = (int) (c[o + 1] + r1);
				out[3] = (int) (c[o + 2] - r2);
				out[4] = farY;
				out[5] = (int) (c[o + 3] + r3);
			}
			else
			{
				out[0] = (int) ((((r0 + c[o]) + knx) + tx) - qx) - ix;
				out[1] = (int) ((((r1 + c[o + 1]) + kny) + ty) - qy) - iy;
				out[2] = (int) ((((r2 + c[o + 2]) + knz) + tz) - qz) - iz;
				out[3] = (int) ((((r3 + c[o + 3]) + kfx) + tx) - qx) - ix;
				out[4] = (int) ((((r4 + c[o + 4]) + kfy) + ty) - qy) - iy;
				out[5] = (int) ((((r5 + c[o + 5]) + kfz) + tz) - qz) - iz;
			}
		}

		/**
		 * Whether pixel px of the current row passes stage 1.
		 */
		boolean test(int px)
		{
			final int o = column(px);
			return top ? testTop(o) : testSub(o);
		}

		// hits with the row's y terms precomputed
		private boolean testTop(int o)
		{
			if (!rowHit)
			{
				return false;
			}
			final float[] c = col;
			final int nx = (int) (c[o] - r0), nz = (int) (c[o + 1] + r1), fx = (int) (c[o + 2] - r2), fz = (int) (c[o + 3] + r3);
			final int hx = (fx - nx) / 2, hz = (fz - nz) / 2;
			final int ax = Math.abs(hx), az = Math.abs(hz);
			final int dx = (nx + fx) / 2 - bcx, dz = (nz + fz) / 2 - bcz;
			final int ex = this.ex, ey = this.ey, ez = this.ez, hy = rowHy, dy = rowDy;
			return Math.abs(dx) <= ex + ax
				&& Math.abs(dz) <= ez + az
				&& Math.abs(dz * hy - dy * hz) <= ey * az + ezAy
				&& Math.abs(dx * hz - dz * hx) <= ez * ax + ex * az
				&& Math.abs(dy * hx - dx * hy) <= ey * ax + exAy;
		}

		private boolean testSub(int o)
		{
			final float[] c = col;
			return hits(
				(int) ((((r0 + c[o]) + knx) + tx) - qx) - ix,
				(int) ((((r1 + c[o + 1]) + kny) + ty) - qy) - iy,
				(int) ((((r2 + c[o + 2]) + knz) + tz) - qz) - iz,
				(int) ((((r3 + c[o + 3]) + kfx) + tx) - qx) - ix,
				(int) ((((r4 + c[o + 4]) + kfy) + ty) - qy) - iy,
				(int) ((((r5 + c[o + 5]) + kfz) + tz) - qz) - iz);
		}

		// the client's separating axis test of the segment against the box, which is centred on (bcx, bcy, bcz)
		private boolean hits(int nx, int ny, int nz, int fx, int fy, int fz)
		{
			final int hx = (fx - nx) / 2, hy = (fy - ny) / 2, hz = (fz - nz) / 2;
			final int ax = Math.abs(hx), ay = Math.abs(hy), az = Math.abs(hz);
			final int dx = (nx + fx) / 2 - bcx, dy = (ny + fy) / 2 - bcy, dz = (nz + fz) / 2 - bcz;
			final int ex = this.ex, ey = this.ey, ez = this.ez;
			return Math.abs(dx) <= ex + ax
				&& Math.abs(dy) <= ey + ay
				&& Math.abs(dz) <= ez + az
				&& Math.abs(dz * hy - dy * hz) <= ey * az + ez * ay
				&& Math.abs(dx * hz - dz * hx) <= ez * ax + ex * az
				&& Math.abs(dy * hx - dx * hy) <= ey * ax + ex * ay;
		}

	}

	/**
	 * The client's bounds of a model (fq.ag): bottom, height, xz radius, radius and diameter.
	 */
	static int[] bounds(Model m)
	{
		final int vc = m.getVerticesCount();
		final float[] vx = m.getVerticesX(), vy = m.getVerticesY(), vz = m.getVerticesZ();
		float up = 0.0F, down = 0.0F, xz = 0.0F;
		for (int i = 0; i < vc; i++)
		{
			float x = vx[i], y = vy[i], z = vz[i];
			if (-y > up)
			{
				up = -y;
			}
			if (y > down)
			{
				down = y;
			}
			float d = x * x + z * z;
			if (d > xz)
			{
				xz = d;
			}
		}
		int bottom = (int) Math.ceil((double) down);
		int height = (int) Math.ceil((double) up);
		int xzMag = (int) Math.ceil(Math.sqrt((double) xz));
		int radius = (int) Math.ceil(Math.sqrt((double) (xzMag * xzMag + height * height)));
		int diameter = radius + (int) Math.ceil(Math.sqrt((double) (xzMag * xzMag + bottom * bottom)));
		return new int[]{bottom, height, xzMag, radius, diameter};
	}

	/**
	 * The software renderer's frustum cull of a top level model (fq.bu), from the model's bounds.
	 *
	 * @param rx model position relative to the camera
	 * @param ry height relative to the camera
	 * @param rz north relative to the camera
	 */
	static boolean culled(View v, int[] b, int rx, int ry, int rz)
	{
		if (!v.intTrig)
		{
			return false;
		}
		final int bottom = b[0], height = b[1], xzMag = b[2];
		final int ps = v.pitchSinI, pc = v.pitchCosI, ys = v.yawSinI, yc = v.yawCosI;
		final int zoom = v.zoom;
		final int clipL = -v.centerX, clipR = v.vpW - v.centerX, clipT = -v.centerY, clipB = v.vpH - v.centerY;
		int i17 = rz * yc - rx * ys >> 16;
		int i18 = ry * ps + i17 * pc >> 16;
		int i19 = xzMag * pc >> 16;
		int i20 = i18 + i19;
		if (i20 <= NEAR || i18 >= v.far)
		{
			return true;
		}
		int i21 = rz * ys + rx * yc >> 16;
		if ((i21 - xzMag) * zoom / i20 >= clipR)
		{
			return true;
		}
		if ((i21 + xzMag) * zoom / i20 <= clipL)
		{
			return true;
		}
		int i24 = ry * pc - i17 * ps >> 16;
		int i25 = xzMag * ps >> 16;
		int i26 = i25 + (bottom * pc >> 16);
		if ((i24 + i26) * zoom / i20 <= clipT)
		{
			return true;
		}
		int i28 = i25 + (height * pc >> 16);
		return (i24 - i28) * zoom / i20 >= clipB;
	}

	/**
	 * Compute the pick region of a model.
	 *
	 * @param x local x
	 * @param y local y (north)
	 * @param z height
	 */
	static PixelShape compute(View v, Model model, int orientation, int x, int y, int z)
	{
		final boolean bbox = model.useBoundingBox();
		if (!bbox && model.getVerticesCount() > MAX_VERTICES)
		{
			return null;
		}
		if (!v.gpu())
		{
			int[] b = bounds(model);
			if (!bbox && b[4] >= MAX_DIAMETER)
			{
				return null;
			}
			if (v.mode == TOP_CPU && culled(v, b, x - v.camX, z - v.camY, y - v.camZ))
			{
				return null;
			}
		}

		// search area: the viewport plus a margin, viewport relative
		final int areaX0 = -MARGIN, areaY0 = -MARGIN, areaX1 = v.vpW - 1 + MARGIN, areaY1 = v.vpH - 1 + MARGIN;
		// faces first: they bound the search area and are needed for the result anyway
		int[] faces = null; // x0, y0, x1, y1 inclusive, viewport relative
		int nFaces = 0;
		int rowLo = areaY0, rowHi = areaY1, colLo = areaX0, colHi = areaX1;
		if (!bbox)
		{
			final Faces fb = faceBoxes(v, model, orientation, x, y, z);
			faces = fb.box;
			nFaces = fb.n;
			if (nFaces == 0)
			{
				return null;
			}
			rowLo = Math.max(rowLo, fb.minY);
			rowHi = Math.min(rowHi, fb.maxY);
			colLo = Math.max(colLo, fb.minX);
			colHi = Math.min(colHi, fb.maxX);
		}
		if (rowLo > rowHi || colLo > colHi)
		{
			return null;
		}

		// stage 1: per-row span of pixels whose segment hits the box
		final Tester t = tester(v, model, orientation, x, y, z, colLo, colHi);
		int[] start = startPixel(v, t, rowLo, rowHi, colLo, colHi);
		if (start == null)
		{
			return null;
		}
		final int nRows = rowHi - rowLo + 1;
		final int[] left = new int[nRows], right = new int[nRows];
		Arrays.fill(left, 1);
		// right stays 0: empty unless set
		int sr = start[1] - rowLo;
		t.row(start[1]);
		left[sr] = walk(t, start[0], -1, colLo);
		right[sr] = walk(t, start[0], 1, colHi);
		int first = sr, last = sr;
		for (int dir = -1; dir <= 1; dir += 2)
		{
			int pl = left[sr], pr = right[sr];
			for (int r = sr + dir; r >= 0 && r < nRows; r += dir)
			{
				t.row(rowLo + r);
				final int a = Math.min(Math.max(pl, colLo), colHi), b = Math.min(Math.max(pr, colLo), colHi);
				int l, rr;
				if (t.test(a))
				{
					// common case: the previous left edge still hits
					l = walk(t, a, -1, colLo);
					rr = rightEdge(t, a, b, colHi);
				}
				else
				{
					int p = findInRow(t, a, b, colLo, colHi);
					if (p == NONE)
					{
						break;
					}
					if (p < a)
					{
						l = walk(t, p, -1, colLo);
						rr = walk(t, p, 1, colHi);
					}
					else
					{
						// first hit right of a; a misses, so walk inwards
						l = a;
						while (!t.test(++l))
						{
							// p hits, so this terminates
						}
						rr = rightEdge(t, p, b, colHi);
					}
				}
				left[r] = l;
				right[r] = rr;
				pl = left[r];
				pr = right[r];
				if (dir < 0)
				{
					first = r;
				}
				else
				{
					last = r;
				}
			}
		}

		final int outRows = last - first + 1;
		final int top = rowLo + first;
		final Rectangle clip = new Rectangle(v.vpX, v.vpY, v.vpW, v.vpH);
		int[] rowStart = new int[outRows + 1];
		int n = 0;
		int[] spans;
		if (faces == null)
		{
			spans = new int[outRows * 2];
			for (int r = 0; r < outRows; r++)
			{
				rowStart[r] = n;
				int l = left[first + r], rr = right[first + r];
				if (l <= rr)
				{
					spans[n++] = l + v.vpX;
					spans[n++] = rr + 1 + v.vpX;
				}
			}
			rowStart[outRows] = n;
			return result(new PixelShape(top + v.vpY, outRows, rowStart, spans, clip));
		}

		// stage 2: intersect with the union of padded face boxes, rasterised into a bitset over the stage 1 bounds,
		// then cut each row's stage 1 span to the set bits. The bitset is stored word-major (the rows of one 64 column
		// word are contiguous), so a face sets a contiguous run per word.
		int c0 = Integer.MAX_VALUE, c1 = Integer.MIN_VALUE;
		for (int r = first; r <= last; r++)
		{
			if (left[r] <= right[r])
			{
				c0 = Math.min(c0, left[r]);
				c1 = Math.max(c1, right[r]);
			}
		}
		if (c0 > c1)
		{
			return null;
		}
		final int words = ((c1 - c0) >> 6) + 1;
		final long[] bits = new long[words * outRows];
		for (int f = 0; f < nFaces; f++)
		{
			int fy0 = Math.max(faces[f * 4 + 1], top) - top, fy1 = Math.min(faces[f * 4 + 3], top + outRows - 1) - top;
			int fx0 = Math.max(faces[f * 4], c0) - c0, fx1 = Math.min(faces[f * 4 + 2], c1) - c0;
			if (fx0 > fx1 || fy0 > fy1)
			{
				continue;
			}
			final int w0 = fx0 >> 6, w1 = fx1 >> 6, h = fy1 - fy0 + 1;
			final long m0 = -1L << (fx0 & 63), m1 = -1L >>> (63 - (fx1 & 63));
			if (w0 == w1)
			{
				or(bits, w0 * outRows + fy0, h, m0 & m1);
			}
			else
			{
				or(bits, w0 * outRows + fy0, h, m0);
				for (int k = w0 + 1; k < w1; k++)
				{
					Arrays.fill(bits, k * outRows + fy0, k * outRows + fy0 + h, -1L);
				}
				or(bits, w1 * outRows + fy0, h, m1);
			}
		}
		// usually one span per row
		spans = new int[Math.max(16, outRows * 2)];
		for (int r = 0; r < outRows; r++)
		{
			rowStart[r] = n;
			int lo = left[first + r] - c0, hi = right[first + r] - c0;
			if (lo > hi)
			{
				continue;
			}
			// runs of set bits in [lo, hi]: a run starts where a bit differs from the one before it and is set, and
			// ends (exclusive) where it differs and is clear. Starts and ends alternate, so the positions of the
			// changes in increasing order are the spans' x0, x1 pairs.
			final int kl = lo >> 6, kh = hi >> 6, sx = c0 + v.vpX;
			if (n + (kh - kl + 1) * 64 + 2 > spans.length)
			{
				spans = Arrays.copyOf(spans, Math.max(spans.length * 2, n + (kh - kl + 1) * 64 + 2));
			}
			long carry = 0;
			for (int k = kl; k <= kh; k++)
			{
				long w = bits[k * outRows + r];
				if (k == kl)
				{
					w &= -1L << (lo & 63);
				}
				if (k == kh)
				{
					w &= -1L >>> (63 - (hi & 63));
				}
				// bit i: whether pixel i differs from pixel i - 1
				long edges = w ^ (w << 1 | carry);
				carry = w >>> 63;
				while (edges != 0)
				{
					spans[n++] = (k << 6) + Long.numberOfTrailingZeros(edges) + sx;
					edges &= edges - 1;
				}
			}
			if (carry != 0)
			{
				// a run reaching the end of the last word, which is then hi
				spans[n++] = hi + 1 + sx;
			}
		}
		rowStart[outRows] = n;
		return result(new PixelShape(top + v.vpY, outRows, rowStart, spans, clip));
	}

	private static void or(long[] a, int from, int n, long m)
	{
		for (int i = from, end = from + n; i < end; i++)
		{
			a[i] |= m;
		}
	}


	// null unless some pixel is inside the viewport: the client never picks outside it
	private static PixelShape result(PixelShape s)
	{
		return s.isEmpty() ? null : s;
	}

	/**
	 * The stage 1 tester of a model: its box relative to the pick camera, for columns colLo..colHi.
	 */
	static Tester tester(View v, Model model, int orientation, int x, int y, int z, int colLo, int colHi)
	{
		AABB aabb = model.getAABB(orientation);
		// model position relative to the pick camera
		final int ox, oy, oz;
		switch (v.mode)
		{
			case TOP_GPU:
				// client.jt: (float) position - (float) camera, truncated
				ox = (int) ((float) x - (float) v.camX);
				oy = (int) ((float) z - (float) v.camY);
				oz = (int) ((float) y - (float) v.camZ);
				break;
			case TOP_CPU:
				ox = x - v.camX;
				oy = z - v.camY;
				oz = y - v.camZ;
				break;
			case SUB_GPU:
				ox = (int) ((float) x - v.camXf);
				oy = (int) ((float) z - v.camYf);
				oz = (int) ((float) y - v.camZf);
				break;
			default:
				ox = x - v.camXi;
				oy = z - v.camYi;
				oz = y - v.camZi;
				break;
		}
		final int bcx = ox + aabb.getCenterX();
		final int bcy = oy + aabb.getCenterY();
		final int bcz = oz + aabb.getCenterZ();
		final int ex = aabb.getExtremeX(), ey = aabb.getExtremeY(), ez = aabb.getExtremeZ();
		return new Tester(v, bcx, bcy, bcz, ex, ey, ez, colLo, colHi - colLo + 1);
	}

	/**
	 * Right edge of the run containing the hit pixel p, using the previous row's right edge b as the seed.
	 */
	private static int rightEdge(Tester t, int p, int b, int hi)
	{
		int s = Math.max(p, b);
		if (s == p || t.test(s))
		{
			return walk(t, s, 1, hi);
		}
		int x = s;
		while (!t.test(--x))
		{
			// p hits, so this terminates
		}
		return x;
	}

	/*
	 * The walks test one pixel after the other, which gives the client's result even in rows where its rounding leaves
	 * a hole.
	 */
	private static final int NONE = Integer.MIN_VALUE;

	// from a passing pixel, the last passing pixel in direction dir
	private static int walk(Tester t, int x, int dir, int limit)
	{
		while (x != limit && t.test(x + dir))
		{
			x += dir;
		}
		return x;
	}

	/**
	 * A passing pixel on the current row, searched first in the previous row's span, then outwards from it.
	 */
	private static int findInRow(Tester t, int a, int b, int lo, int hi)
	{
		// a has already been tested and missed
		if (a <= b)
		{
			if (b != a && t.test(b))
			{
				return b;
			}
			// the row's span is an interval that, if it overlaps [a, b], has an edge inside it
			for (int x = a + 1; x < b; x++)
			{
				if (t.test(x))
				{
					return x;
				}
			}
		}
		// shifted entirely to one side
		for (int d = 1; d <= 64; d++)
		{
			int xl = Math.min(a, b + 1) - d, xr = Math.max(b, a - 1) + d;
			boolean any = false;
			if (xl >= lo)
			{
				any = true;
				if (t.test(xl))
				{
					return xl;
				}
			}
			if (xr <= hi)
			{
				any = true;
				if (t.test(xr))
				{
					return xr;
				}
			}
			if (!any)
			{
				break;
			}
		}
		return NONE;
	}

	/**
	 * Some pixel whose segment hits the box, found by projecting the box centre (and corners) and searching around it.
	 * Only a starting point: any hit pixel will do, and the projection need not match the client's.
	 */
	private static int[] startPixel(View v, Tester t, int rowLo, int rowHi, int colLo, int colHi)
	{
		final int bcx = t.bcx, bcy = t.bcy, bcz = t.bcz, ex = t.ex, ey = t.ey, ez = t.ez;
		// project the corners in front of the near plane and the box centre
		float sumX = 0, sumY = 0;
		int cnt = 0;
		float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY, minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
		final boolean sub = v.mode == SUB_GPU || v.mode == SUB_CPU;
		final float cxf = sub ? (v.mode == SUB_GPU ? v.camXf : v.camXi) : 0;
		final float cyf = sub ? (v.mode == SUB_GPU ? v.camYf : v.camYi) : 0;
		final float czf = sub ? (v.mode == SUB_GPU ? v.camZf : v.camZi) : 0;
		for (int i = 0; i < 9; i++)
		{
			float wx = bcx, wy = bcy, wz = bcz;
			if (i < 8)
			{
				wx += (i & 1) == 0 ? -ex : ex;
				wy += (i & 2) == 0 ? -ey : ey;
				wz += (i & 4) == 0 ? -ez : ez;
			}
			float sx, sy, sz;
			if (sub)
			{
				// back to the sub world view's space, then through its matrix
				float px = wx + cxf, py = wy + cyf, pz = wz + czf;
				sx = PickMath.tx(v.matrix, px, py, pz);
				sy = PickMath.ty(v.matrix, px, py, pz);
				sz = PickMath.tz(v.matrix, px, py, pz);
			}
			else
			{
				float d = wz * v.yawCos - wx * v.yawSin;
				sx = wx * v.yawCos + wz * v.yawSin;
				sy = wy * v.pitchCos - d * v.pitchSin;
				sz = wy * v.pitchSin + d * v.pitchCos;
			}
			if (sz < NEAR)
			{
				continue;
			}
			float px = v.centerX + sx * v.zoom / sz, py = v.centerY + sy * v.zoom / sz;
			minX = Math.min(minX, px);
			maxX = Math.max(maxX, px);
			minY = Math.min(minY, py);
			maxY = Math.max(maxY, py);
			sumX += px;
			sumY += py;
			cnt++;
		}
		int cx, cy;
		if (cnt == 0)
		{
			cx = (colLo + colHi) / 2;
			cy = (rowLo + rowHi) / 2;
		}
		else
		{
			cx = (int) (sumX / cnt);
			cy = (int) (sumY / cnt);
		}
		if (cnt < 9)
		{
			// part of the box is behind the near plane, so its projection is unbounded: search the whole allowed area
			minX = colLo;
			maxX = colHi;
			minY = rowLo;
			maxY = rowHi;
		}
		cx = Math.min(Math.max(cx, colLo), colHi);
		cy = Math.min(Math.max(cy, rowLo), rowHi);

		// spiral-ish search: rows outward from cy, pixels outward from cx, within a growing window
		int x0 = Math.max(colLo, (int) Math.floor(minX) - 16), x1 = Math.min(colHi, (int) Math.ceil(maxX) + 16);
		int y0 = Math.max(rowLo, (int) Math.floor(minY) - 16), y1 = Math.min(rowHi, (int) Math.ceil(maxY) + 16);
		if (x0 > x1 || y0 > y1)
		{
			return null;
		}
		for (int step = 8; ; step = step > 1 ? step / 2 : 0)
		{
			for (int dyi = 0; cy - dyi >= y0 || cy + dyi <= y1; dyi += Math.max(step, 1))
			{
				for (int s = -1; s <= 1; s += 2)
				{
					int py = cy + s * dyi;
					if (py < y0 || py > y1 || (dyi == 0 && s > 0))
					{
						continue;
					}
					t.row(py);
					for (int dxi = 0; cx - dxi >= x0 || cx + dxi <= x1; dxi += Math.max(step, 1))
					{
						if (cx - dxi >= x0 && t.test(cx - dxi))
						{
							return new int[]{cx - dxi, py};
						}
						if (dxi > 0 && cx + dxi <= x1 && t.test(cx + dxi))
						{
							return new int[]{cx + dxi, py};
						}
					}
				}
			}
			if (step <= 1)
			{
				return null;
			}
		}
	}

	private static int minus5(int a)
	{
		return a < Integer.MIN_VALUE + FACE_PAD ? Integer.MIN_VALUE : a - FACE_PAD;
	}

	private static int plus5(int a)
	{
		return a > Integer.MAX_VALUE - FACE_PAD ? Integer.MAX_VALUE : a + FACE_PAD;
	}

	/**
	 * Screen-space boxes of a model's pickable faces.
	 */
	static final class Faces
	{
		// x0, y0, x1, y1 per face, inclusive, viewport relative
		int[] box;
		int n;
		// bounds of all boxes
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
	}

	/**
	 * Screen-space boxes of the pickable faces, padded and inclusive, relative to the viewport, projected with the
	 * same rounding as the client; only boxes reaching into the search area are kept.
	 */
	static Faces faceBoxes(View v, Model m, int orientation, int x, int y, int z)
	{
		final int vc = m.getVerticesCount();
		final float[] vx = m.getVerticesX(), vy = m.getVerticesY(), vz = m.getVerticesZ();
		final int[] sx = new int[vc], sy = new int[vc];
		final boolean[] bad = new boolean[vc];
		// whether any vertex is bad; usually none is, and then the faces need not look
		boolean anyBad = false;

		if (v.gpu())
		{
			// client.tt: integer rotation, then the projection; screen position stored as a float, and a vertex at
			// x = -5000 is taken for one behind the near plane
			final int sin = Perspective.SINE[orientation], cos = Perspective.COSINE[orientation];
			final Projection proj = v.projection;
			final float[] out = new float[3];
			for (int i = 0; i < vc; i++)
			{
				int px = (int) vx[i];
				int py = (int) vy[i];
				int pz = (int) vz[i];
				if (orientation != 0)
				{
					int t = pz * sin + px * cos >> 16;
					pz = pz * cos - px * sin >> 16;
					px = t;
				}
				px += x;
				py += z;
				pz += y;
				float[] p = proj.project(px, py, pz, out);
				int qx = (int) p[0], qy = (int) p[1], qz = (int) p[2];
				if (qz >= NEAR)
				{
					sx[i] = (int) (float) (v.centerX + qx * v.zoom / qz);
					sy[i] = (int) (float) (v.centerY + qy * v.zoom / qz);
					bad[i] = sx[i] == -5000;
					anyBad |= bad[i];
				}
				else
				{
					bad[i] = true;
					anyBad = true;
				}
			}
		}
		else
		{
			// fq.bu / fq.ml with fq.bk: float pipeline; a face is skipped if it has a vertex behind the near plane,
			// or, when any vertex of the model is, a vertex projected to exactly x = -5000
			final float[] sxf = new float[vc];
			boolean anyBehind = false;
			final float zoom = v.zoom;
			final float cx = v.centerX, cy = v.centerY;
			if (v.mode == TOP_CPU)
			{
				final float sin = Perspective.SINEF[orientation], cos = Perspective.COSINEF[orientation];
				final float ps = v.pitchSin, pc = v.pitchCos, ys = v.yawSin, yc = v.yawCos;
				final float rx = x - v.camX, ry = z - v.camY, rz = y - v.camZ;
				for (int i = 0; i < vc; i++)
				{
					float px = (int) vx[i];
					float py = (int) vy[i];
					float pz = (int) vz[i];
					if (orientation != 0)
					{
						float t = pz * sin + px * cos;
						pz = pz * cos - px * sin;
						px = t;
					}
					px += rx;
					py += ry;
					pz += rz;
					float qx = pz * ys + px * yc;
					pz = pz * yc - px * ys;
					float qy = py * pc - pz * ps;
					float qz = py * ps + pz * pc;
					if (qz >= NEAR)
					{
						sxf[i] = cx + qx * zoom / qz;
						sx[i] = (int) sxf[i];
						sy[i] = (int) (cy + qy * zoom / qz);
					}
					else
					{
						bad[i] = true;
						anyBehind = true;
					}
				}
			}
			else
			{
				final float[] t = PickMath.modelMatrix(orientation, (float) x, (float) z, (float) y);
				PickMath.multiply(t, v.matrix);
				for (int i = 0; i < vc; i++)
				{
					float px = (int) vx[i];
					float py = (int) vy[i];
					float pz = (int) vz[i];
					float qx = PickMath.tx(t, px, py, pz);
					float qy = PickMath.ty(t, px, py, pz);
					float qz = PickMath.tz(t, px, py, pz);
					if (qz >= NEAR)
					{
						sxf[i] = cx + qx * zoom / qz;
						sx[i] = (int) sxf[i];
						sy[i] = (int) (cy + qy * zoom / qz);
					}
					else
					{
						bad[i] = true;
						anyBehind = true;
					}
				}
			}
			if (anyBehind)
			{
				anyBad = true;
				for (int i = 0; i < vc; i++)
				{
					bad[i] |= sxf[i] == -5000.0F;
				}
			}
		}

		final int fc = v.gpu() ? m.getFaceCount() : Math.min(m.getFaceCount(), MAX_FACES);
		final int[] i1 = m.getFaceIndices1(), i2 = m.getFaceIndices2(), i3 = m.getFaceIndices3();
		final int[] colors3 = m.getFaceColors3();
		final int ax0 = -MARGIN, ay0 = -MARGIN, ax1 = v.vpW - 1 + MARGIN, ay1 = v.vpH - 1 + MARGIN;
		final Faces out = new Faces();
		final int[] box = out.box = new int[fc * 4];
		int n = 0;
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
		for (int f = 0; f < fc; f++)
		{
			if (colors3[f] == -2)
			{
				continue;
			}
			final int a = i1[f], b = i2[f], c = i3[f];
			if (anyBad && (bad[a] || bad[b] || bad[c]))
			{
				continue;
			}
			final int x0 = minus5(Math.min(sx[a], Math.min(sx[b], sx[c])));
			final int x1 = plus5(Math.max(sx[a], Math.max(sx[b], sx[c])));
			final int y0 = minus5(Math.min(sy[a], Math.min(sy[b], sy[c])));
			final int y1 = plus5(Math.max(sy[a], Math.max(sy[b], sy[c])));
			if (x1 < ax0 || y1 < ay0 || x0 > ax1 || y0 > ay1)
			{
				continue;
			}
			box[n] = x0;
			box[n + 1] = y0;
			box[n + 2] = x1;
			box[n + 3] = y1;
			n += 4;
			minX = Math.min(minX, x0);
			minY = Math.min(minY, y0);
			maxX = Math.max(maxX, x1);
			maxY = Math.max(maxY, y1);
		}
		out.n = n / 4;
		out.minX = minX;
		out.minY = minY;
		out.maxX = maxX;
		out.maxY = maxY;
		return out;
	}
}
