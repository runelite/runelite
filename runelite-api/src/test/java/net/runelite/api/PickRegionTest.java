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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.awt.Rectangle;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;
import org.junit.Test;

/**
 * Checks {@link PickRegion} against masks of the client's own pick test: "fx-" fixtures were captured in game, "ox-"
 * fixtures were produced by running the client's pick code offline, for cases that are hard to set up in game.
 */
public class PickRegionTest
{
	static final String[] FIXTURES = {
		// normal and max zoom, both renderers, bounding box and per-face models
		"fx-z250-gpu-2", "fx-z250-cpu-2", "fx-z896-gpu-0", "fx-z896-cpu-1",
		// sub world views (boats)
		"ox-boat-gpu-2", "ox-boat-cpu-1",
		// buffer limits
		"ox-cap-vertices-6501-gpu", "ox-cap-vertices-6600-bbox-gpu", "ox-cap-diameter-cpu", "ox-cap-faces-cpu",
		// software renderer draw distance
		"ox-far-15-distant",
		// viewport edge and the software renderer's frustum cull
		"ox-edge-right-cpu", "ox-cull-right-cpu",
	};

	static final class Fixture
	{
		String name;
		PickRegion.View view;
		Model model;
		int x, y, z, orient;
		int rx, ry, rw, rh;
		String[] oracle;
	}

	static Fixture load(String name) throws IOException
	{
		Map<String, String[]> kv = new HashMap<>();
		try (InputStream in = PickRegionTest.class.getResourceAsStream("pickregion/" + name + ".txt.gz");
			BufferedReader br = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)))
		{
			String line;
			while ((line = br.readLine()) != null)
			{
				String[] t = line.split(" ");
				String[] v = new String[t.length - 1];
				System.arraycopy(t, 1, v, 0, v.length);
				kv.put(t[0], v);
			}
		}
		Fixture f = new Fixture();
		f.name = name;
		PickRegion.View v = new PickRegion.View();
		boolean gpu = kv.get("gpu")[0].equals("1");
		if (kv.containsKey("sub"))
		{
			v.mode = gpu ? PickRegion.SUB_GPU : PickRegion.SUB_CPU;
			v.matrix = floats(kv.get("sub"), 0);
			v.projection = matrixProjection(v.matrix);
		}
		else
		{
			v.mode = gpu ? PickRegion.TOP_GPU : PickRegion.TOP_CPU;
			int[] cam = ints(kv.get("cam"), 0);
			v.camX = cam[0];
			v.camY = cam[1];
			v.camZ = cam[2];
			float[] trig = floats(kv.get("trig"), 0);
			v.pitchSin = trig[0];
			v.pitchCos = trig[1];
			v.yawSin = trig[2];
			v.yawCos = trig[3];
			v.projection = floatCamera(floats(kv.get("fcam"), 0));
		}
		int[] vp = ints(kv.get("viewport"), 0);
		v.vpX = vp[0];
		v.vpY = vp[1];
		v.vpW = vp[2];
		v.vpH = vp[3];
		v.zoom = Integer.parseInt(kv.get("zoom")[0]);
		v.far = kv.containsKey("far") ? Integer.parseInt(kv.get("far")[0]) : PickRegion.CPU_FAR;
		f.view = v.prepare();

		int[] pos = ints(kv.get("pos"), 0);
		f.x = pos[0];
		f.y = pos[1];
		f.z = pos[2];
		f.orient = pos[3];
		int[] rect = ints(kv.get("rect"), 0);
		f.rx = rect[0];
		f.ry = rect[1];
		f.rw = rect[2];
		f.rh = rect[3];
		String[] o = kv.get("oracle");
		f.oracle = new String[Integer.parseInt(o[0])];
		System.arraycopy(o, 1, f.oracle, 0, f.oracle.length);

		float[] vx = floats(kv.get("vx"), 1), vy = floats(kv.get("vy"), 1), vz = floats(kv.get("vz"), 1);
		int[] f1 = ints(kv.get("f1"), 1), f2 = ints(kv.get("f2"), 1), f3 = ints(kv.get("f3"), 1), c3 = ints(kv.get("c3"), 1);
		boolean bbox = kv.get("bbox")[0].equals("1");
		int[] ab = ints(kv.get("aabb"), 0);
		AABB aabb = new AABB()
		{
			public int getCenterX()
			{
				return ab[0];
			}

			public int getCenterY()
			{
				return ab[1];
			}

			public int getCenterZ()
			{
				return ab[2];
			}

			public int getExtremeX()
			{
				return ab[3];
			}

			public int getExtremeY()
			{
				return ab[4];
			}

			public int getExtremeZ()
			{
				return ab[5];
			}
		};
		// only what PickRegion reads
		f.model = (Model) Proxy.newProxyInstance(Model.class.getClassLoader(), new Class<?>[]{Model.class}, (proxy, m, args) ->
		{
			switch (m.getName())
			{
				case "getVerticesCount":
					return vx.length;
				case "getVerticesX":
					return vx;
				case "getVerticesY":
					return vy;
				case "getVerticesZ":
					return vz;
				case "getFaceCount":
					return f1.length;
				case "getFaceIndices1":
					return f1;
				case "getFaceIndices2":
					return f2;
				case "getFaceIndices3":
					return f3;
				case "getFaceColors3":
					return c3;
				case "useBoundingBox":
					return bbox;
				case "getAABB":
					return aabb;
				default:
					throw new UnsupportedOperationException(m.getName());
			}
		});
		return f;
	}

	/**
	 * A sub world view projection: the matrix applied as the client applies it.
	 */
	static Projection matrixProjection(float[] m)
	{
		return new Projection()
		{
			public float[] project(float x, float y, float z)
			{
				return project(x, y, z, new float[3]);
			}

			public float[] project(float x, float y, float z, float[] out)
			{
				out[0] = PickMath.tx(m, x, y, z);
				out[1] = PickMath.ty(m, x, y, z);
				out[2] = PickMath.tz(m, x, y, z);
				return out;
			}
		};
	}

	/**
	 * The float camera projection the client uses for its GPU face test.
	 */
	static Projection floatCamera(float[] c)
	{
		final float cx = c[0], cy = c[1], cz = c[2], pitchSin = c[3], pitchCos = c[4], yawSin = c[5], yawCos = c[6];
		return new Projection()
		{
			public float[] project(float x, float y, float z)
			{
				return project(x, y, z, new float[3]);
			}

			public float[] project(float x, float y, float z, float[] out)
			{
				x -= cx;
				y -= cy;
				z -= cz;
				float a = x * yawCos + z * yawSin;
				float b = z * yawCos - x * yawSin;
				float d = y * pitchCos - b * pitchSin;
				float e = b * pitchCos + y * pitchSin;
				out[0] = a;
				out[1] = d;
				out[2] = e;
				return out;
			}
		};
	}

	private static int[] ints(String[] s, int from)
	{
		int[] r = new int[s.length - from];
		for (int i = 0; i < r.length; i++)
		{
			r[i] = Integer.parseInt(s[i + from]);
		}
		return r;
	}

	private static float[] floats(String[] s, int from)
	{
		float[] r = new float[s.length - from];
		for (int i = 0; i < r.length; i++)
		{
			r[i] = Float.parseFloat(s[i + from]);
		}
		return r;
	}

	/*
	 * The client's pick test for one cursor position, transcribed as directly as possible: the reference that
	 * PickRegion.Tester, which evaluates it a row at a time, must match.
	 */

	/**
	 * The segment for one cursor position, as the client stores it: midpoint, signed half-length and its
	 * absolute value, all relative to the pick camera.
	 */
	static final class Ray
	{
		int mx, my, mz;
		int hx, hy, hz;
		int ax, ay, az;

		void set(int nx, int ny, int nz, int fx, int fy, int fz)
		{
			mx = (nx + fx) / 2;
			my = (ny + fy) / 2;
			mz = (nz + fz) / 2;
			hx = (fx - nx) / 2;
			hy = (fy - ny) / 2;
			hz = (fz - nz) / 2;
			ax = Math.abs(hx);
			ay = Math.abs(hy);
			az = Math.abs(hz);
		}
	}

	/**
	 * Build the pick segment for the viewport-relative cursor (mouseX, mouseY).
	 */
	static void ray(PickRegion.View v, int mouseX, int mouseY, Ray out)
	{
		final float ps = v.pitchSin, pc = v.pitchCos, ys = v.yawSin, yc = v.yawCos;
		final int dx = mouseX - v.centerX, dy = mouseY - v.centerY;
		switch (v.mode)
		{
			case PickRegion.TOP_GPU:
			{
				// client.lu
				int nX = dx * PickRegion.NEAR / v.zoom;
				int nY = dy * PickRegion.NEAR / v.zoom;
				int fX = dx * PickRegion.GPU_FAR / v.zoom;
				int fY = dy * PickRegion.GPU_FAR / v.zoom;
				int nearY = (int) ((float) nY * pc + ps * (float) PickRegion.NEAR);
				float nearD = pc * (float) PickRegion.NEAR - ps * (float) nY;
				int farY = (int) ((float) fY * pc + ps * (float) PickRegion.GPU_FAR);
				float farD = pc * (float) PickRegion.GPU_FAR - ps * (float) fY;
				int nearX = (int) ((float) nX * yc - ys * nearD);
				int nearZ = (int) (ys * (float) nX + yc * nearD);
				int farX = (int) ((float) fX * yc - ys * farD);
				int farZ = (int) (ys * (float) fX + yc * farD);
				out.set(nearX, nearY, nearZ, farX, farY, farZ);
				break;
			}
			case PickRegion.TOP_CPU:
			{
				// gd.as
				float near = PickRegion.NEAR, far = v.far;
				float nX = (float) dx * near / (float) v.zoom;
				float nY = (float) dy * near / (float) v.zoom;
				float fX = far * (float) dx / (float) v.zoom;
				float fY = (float) dy * far / (float) v.zoom;
				float nearY = nY * pc + near * ps;
				float nearD = pc * near - nY * ps;
				float farY = fY * pc + far * ps;
				float farD = far * pc - ps * fY;
				float nearX = nX * yc - ys * nearD;
				float nearZ = nX * ys + nearD * yc;
				float farX = fX * yc - ys * farD;
				float farZ = fX * ys + farD * yc;
				out.set((int) nearX, (int) nearY, (int) nearZ, (int) farX, (int) farY, (int) farZ);
				break;
			}
			case PickRegion.SUB_GPU:
			{
				// client.no
				final float[] m = v.inverse;
				float nX = dx * PickRegion.NEAR / v.zoom, nY = dy * PickRegion.NEAR / v.zoom;
				float fX = dx * PickRegion.GPU_FAR / v.zoom, fY = dy * PickRegion.GPU_FAR / v.zoom;
				out.set(
					(int) (PickMath.tx(m, nX, nY, PickRegion.NEAR) - v.camXf),
					(int) (PickMath.ty(m, nX, nY, PickRegion.NEAR) - v.camYf),
					(int) (PickMath.tz(m, nX, nY, PickRegion.NEAR) - v.camZf),
					(int) (PickMath.tx(m, fX, fY, PickRegion.GPU_FAR) - v.camXf),
					(int) (PickMath.ty(m, fX, fY, PickRegion.GPU_FAR) - v.camYf),
					(int) (PickMath.tz(m, fX, fY, PickRegion.GPU_FAR) - v.camZf));
				break;
			}
			case PickRegion.SUB_CPU:
			{
				// zh.an
				final float[] m = v.inverse;
				final int far = v.far;
				float nX = dx * PickRegion.NEAR / v.zoom, nY = dy * PickRegion.NEAR / v.zoom;
				float fX = far * dx / v.zoom, fY = dy * far / v.zoom;
				out.set(
					(int) PickMath.tx(m, nX, nY, PickRegion.NEAR) - v.camXi,
					(int) PickMath.ty(m, nX, nY, PickRegion.NEAR) - v.camYi,
					(int) PickMath.tz(m, nX, nY, PickRegion.NEAR) - v.camZi,
					(int) PickMath.tx(m, fX, fY, far) - v.camXi,
					(int) PickMath.ty(m, fX, fY, far) - v.camYi,
					(int) PickMath.tz(m, fX, fY, far) - v.camZi);
				break;
			}
			default:
				throw new IllegalStateException();
		}
	}

	/**
	 * Separating axis test of the segment against a box centred at (cx, cy, cz) with half sizes (ex, ey, ez),
	 * relative to the pick camera.
	 */
	static boolean hits(Ray r, int cx, int cy, int cz, int ex, int ey, int ez)
	{
		int dx = r.mx - cx;
		int dy = r.my - cy;
		int dz = r.mz - cz;
		if (Math.abs(dx) > ex + r.ax)
		{
			return false;
		}
		if (Math.abs(dy) > ey + r.ay)
		{
			return false;
		}
		if (Math.abs(dz) > ez + r.az)
		{
			return false;
		}
		if (Math.abs(dz * r.hy - dy * r.hz) > ey * r.az + ez * r.ay)
		{
			return false;
		}
		if (Math.abs(dx * r.hz - dz * r.hx) > ez * r.ax + ex * r.az)
		{
			return false;
		}
		return Math.abs(dy * r.hx - dx * r.hy) <= ey * r.ax + ex * r.ay;
	}

	@Test
	public void testRowTesterMatchesRay()
	{
		java.util.Random rnd = new java.util.Random(42);
		for (int iter = 0; iter < 800; iter++)
		{
			PickRegion.View v = new PickRegion.View();
			v.mode = iter % 4;
			if (v.mode >= PickRegion.SUB_GPU)
			{
				v.matrix = new float[16];
				for (int i = 0; i < 16; i++)
				{
					v.matrix[i] = (float) rnd.nextGaussian() * (i >= 12 ? 3000 : 1);
				}
				v.matrix[3] = v.matrix[7] = v.matrix[11] = 0;
				v.matrix[15] = 1;
			}
			int pitch = 128 * 8 + rnd.nextInt(3064 - 1024), yaw = rnd.nextInt(16384);
			v.pitchSin = Perspective.SINEF14[pitch];
			v.pitchCos = Perspective.COSINEF14[pitch];
			v.yawSin = Perspective.SINEF14[yaw];
			v.yawCos = Perspective.COSINEF14[yaw];
			v.vpW = 500 + rnd.nextInt(1500);
			v.vpH = 300 + rnd.nextInt(1000);
			v.zoom = 128 + rnd.nextInt(6000);
			v.far = rnd.nextBoolean() ? PickRegion.CPU_FAR : 210 * (1 + rnd.nextInt(100));
			v.prepare();
			int cx = rnd.nextInt(4000) - 2000, cy = rnd.nextInt(2000) - 1000, cz = rnd.nextInt(4000) - 2000;
			int ex = rnd.nextInt(300), ey = rnd.nextInt(300), ez = rnd.nextInt(300);
			PickRegion.Tester t = new PickRegion.Tester(v, cx, cy, cz, ex, ey, ez);
			Ray ray = new Ray();
			Ray tr = new Ray();
			int[] e = new int[6];
			for (int k = 0; k < 400; k++)
			{
				// revisit columns, so cached column terms are exercised too
				int px = k % 3 == 0 ? rnd.nextInt(v.vpW) : rnd.nextInt(40) - 20 + v.vpW / 2, py = rnd.nextInt(v.vpH);
				t.row(py);
				ray(v, px, py, ray);
				assertEquals(hits(ray, cx, cy, cz, ex, ey, ez), t.test(px));
				t.segment(px, e);
				tr.set(e[0], e[1], e[2], e[3], e[4], e[5]);
				assertEquals(java.util.Arrays.toString(new int[]{ray.mx, ray.my, ray.mz, ray.hx, ray.hy, ray.hz, ray.ax, ray.ay, ray.az}),
					java.util.Arrays.toString(new int[]{tr.mx, tr.my, tr.mz, tr.hx, tr.hy, tr.hz, tr.ax, tr.ay, tr.az}));
			}
		}
	}

	@Test
	public void testMatchesClientPick() throws IOException
	{
		for (String name : FIXTURES)
		{
			Fixture f = load(name);
			PixelShape s = PickRegion.compute(f.view, f.model, f.orient, f.x, f.y, f.z);
			int mismatches = 0, inside = 0;
			// outside the viewport the client never picks
			Rectangle vp = new Rectangle(f.view.vpX, f.view.vpY, f.view.vpW, f.view.vpH);
			StringBuilder first = new StringBuilder();
			for (int j = 0; j < f.rh; j++)
			{
				for (int i = 0; i < f.rw; i++)
				{
					boolean o = f.oracle[j].charAt(i) == '#' && vp.contains(f.rx + i, f.ry + j);
					boolean c = s != null && s.contains(f.rx + i, f.ry + j);
					inside += o ? 1 : 0;
					if (o != c)
					{
						if (mismatches++ < 5)
						{
							first.append(' ').append(f.rx + i).append(',').append(f.ry + j).append(o ? "+" : "-");
						}
					}
				}
			}
			assertEquals(name + " (" + inside + " picked pixels) mismatches:" + first, 0, mismatches);
			if (inside == 0)
			{
				assertNull(name + ": the client picks nowhere", s);
			}
			else
			{
				// nothing outside the viewport, even in the outline margin
				for (int y = vp.y - PickRegion.MARGIN - 1; y <= vp.y + vp.height + PickRegion.MARGIN; y++)
				{
					for (int x = vp.x - PickRegion.MARGIN - 1; x <= vp.x + vp.width + PickRegion.MARGIN; x++)
					{
						if (!vp.contains(x, y) && s.contains(x, y))
						{
							fail(name + ": contains " + x + "," + y + " outside the viewport");
						}
					}
				}
			}
		}
	}
}
