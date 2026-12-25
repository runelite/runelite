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

import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.Random;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PixelShapeTest
{
	private static PixelShape fromMask(boolean[][] m, int ox, int oy)
	{
		int rows = m.length;
		int[] rowStart = new int[rows + 1];
		int[] spans = new int[rows * (m[0].length + 1) * 2];
		int n = 0;
		for (int r = 0; r < rows; r++)
		{
			rowStart[r] = n;
			int w = m[r].length;
			for (int i = 0; i < w; i++)
			{
				if (m[r][i] && (i == 0 || !m[r][i - 1]))
				{
					spans[n++] = ox + i;
				}
				if (m[r][i] && (i == w - 1 || !m[r][i + 1]))
				{
					spans[n++] = ox + i + 1;
				}
			}
		}
		rowStart[rows] = n;
		return new PixelShape(oy, rows, rowStart, spans);
	}

	/**
	 * Whether every pixel within 4 of (i, j) is the same as it: then its centre is at least 3.5 from the boundary,
	 * more than the drawn outline's tolerance plus its half pixel inset.
	 */
	private static boolean deep(boolean[][] m, int i, int j)
	{
		boolean v = at(m, i, j);
		for (int dj = -4; dj <= 4; dj++)
		{
			for (int di = -4; di <= 4; di++)
			{
				if (at(m, i + di, j + dj) != v)
				{
					return false;
				}
			}
		}
		return true;
	}

	private static boolean at(boolean[][] m, int i, int j)
	{
		return j >= 0 && j < m.length && i >= 0 && i < m[j].length && m[j][i];
	}

	@Test
	public void testStrokeCoversOutermostPixels()
	{
		// drawn the way overlays draw clickboxes (OverlayUtil.renderPolygon, antialiased), the solid part of the outline
		// must be on pixels of the shape, on every side: the pixels under it are clickable
		Random rnd = new Random(11);
		for (int iter = 0; iter < 300; iter++)
		{
			// rectangles, and ellipses for stepped edges (a 2 pixel line cannot fit in narrower gaps of any shape); ellipses
			// under 4 tolerances across are drawn exactly, larger ones straightened
			boolean rect = iter % 2 == 0;
			int w = 2 + rnd.nextInt(rect || iter % 4 == 1 ? 40 : 6), h = 2 + rnd.nextInt(rect || iter % 4 == 1 ? 40 : 6);
			boolean straightened = !rect && Math.min(w, h) > 4 * PixelShape.OUTLINE_TOLERANCE;
			boolean[][] m = new boolean[h][w];
			for (int j = 0; j < h; j++)
			{
				for (int i = 0; i < w; i++)
				{
					double ex = (i + 0.5) / w * 2 - 1, ey = (j + 0.5) / h * 2 - 1;
					m[j][i] = rect || ex * ex + ey * ey <= 1;
				}
			}
			int ox = 20 + rnd.nextInt(10), oy = 20 + rnd.nextInt(10);
			PixelShape s = fromMask(m, ox, oy);
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(100, 100, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = img.createGraphics();
			g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			g.setStroke(new java.awt.BasicStroke(2));
			g.setColor(java.awt.Color.YELLOW);
			g.draw(s);
			g.dispose();
			for (int y = 0; y < 100; y++)
			{
				for (int x = 0; x < 100; x++)
				{
					int alpha = img.getRGB(x, y) >>> 24;
					if (alpha == 255 && !s.containsPixel(x, y))
					{
						// straightened outlines may be off by the tolerance, exact ones not at all
						int r = straightened ? (int) PixelShape.OUTLINE_TOLERANCE : 0;
						boolean near = false;
						for (int dy = -r; dy <= r && !near; dy++)
						{
							for (int dx = -r; dx <= r && !near; dx++)
							{
								near = s.containsPixel(x + dx, y + dy);
							}
						}
						assertTrue("iter " + iter + ": solid outline at " + x + "," + y + " outside the shape", near);
					}
					if (rect && (x == ox || y == oy || x == ox + w - 1 || y == oy + h - 1) && s.containsPixel(x, y))
					{
						// and a rectangle's outline runs along all of its outermost pixels
						assertEquals("iter " + iter + ": outermost pixel " + x + "," + y, 255, alpha);
					}
				}
			}
		}
	}

	@Test
	public void testStraighten()
	{
		Random rnd = new Random(7);
		for (int iter = 0; iter < 300; iter++)
		{
			// a staircase loop: down a random slope in steps, then straight back
			int steps = 2 + rnd.nextInt(400);
			float slope = 0.05f + rnd.nextFloat() * 6;
			Path2D.Float p = new Path2D.Float();
			java.util.List<float[]> pts = new java.util.ArrayList<>();
			pts.add(new float[]{0, 0});
			int x = 0;
			for (int y = 0; y < steps; y++)
			{
				int nx = Math.round((y + 1) * slope);
				pts.add(new float[]{x, y + 1});
				if (nx != x)
				{
					pts.add(new float[]{nx, y + 1});
				}
				x = nx;
			}
			pts.add(new float[]{x + 500, steps});
			pts.add(new float[]{x + 500, 0});
			p.moveTo(0, 0);
			for (int k = 1; k < pts.size(); k++)
			{
				p.lineTo(pts.get(k)[0], pts.get(k)[1]);
			}
			p.lineTo(0, 0);
			p.closePath();
			Path2D.Float st = PixelShape.straighten(p, PixelShape.OUTLINE_TOLERANCE);
			float tol = PixelShape.OUTLINE_TOLERANCE;
			java.util.List<float[]> out = new java.util.ArrayList<>();
			float[] c = new float[6];
			for (PathIterator it = st.getPathIterator(null); !it.isDone(); it.next())
			{
				if (it.currentSegment(c) != PathIterator.SEG_CLOSE)
				{
					out.add(new float[]{c[0], c[1]});
				}
			}
			// every corner of the staircase is within the tolerance of the straightened loop
			for (float[] q : pts)
			{
				double best = Double.MAX_VALUE;
				for (int k = 0; k + 1 < out.size(); k++)
				{
					best = Math.min(best, new java.awt.geom.Line2D.Float(out.get(k)[0], out.get(k)[1], out.get(k + 1)[0], out.get(k + 1)[1]).ptSegDist(q[0], q[1]));
				}
				assertTrue("iter " + iter + " slope " + slope + ": " + q[0] + "," + q[1] + " is " + best + " away", best <= tol + 1e-4);
			}
			if (steps < 4 * tol)
			{
				// too small to straighten: kept as it is, plus the closing vertex
				assertEquals(pts.size() + 1, out.size());
			}
			else
			{
				// a long straight staircase becomes a few segments
				assertTrue("iter " + iter + " slope " + slope + ": " + out.size() + " vertices from " + pts.size(), out.size() <= 8);
			}
		}
	}

	@Test
	public void testRandomMasks()
	{
		Random rnd = new Random(1234);
		for (int iter = 0; iter < 300; iter++)
		{
			int w = 1 + rnd.nextInt(20), h = 1 + rnd.nextInt(20);
			double p = rnd.nextDouble();
			boolean[][] m = new boolean[h][w];
			for (int j = 0; j < h; j++)
			{
				for (int i = 0; i < w; i++)
				{
					m[j][i] = rnd.nextDouble() < p;
				}
			}
			int ox = rnd.nextInt(200) - 100, oy = rnd.nextInt(200) - 100;
			PixelShape s = fromMask(m, ox, oy);
			Path2D.Float path = new Path2D.Float(Path2D.WIND_EVEN_ODD);
			path.append(s.getPathIterator(null), false);
			Path2D.Float exact = s.traceOutline(0, false);
			for (int j = -2; j < h + 2; j++)
			{
				for (int i = -2; i < w + 2; i++)
				{
					boolean expect = j >= 0 && j < h && i >= 0 && i < w && m[j][i];
					// the exact outline encloses exactly the pixels, holes and pixels touching at a corner included
					assertEquals("iter " + iter + " pixel " + i + "," + j, expect, exact.contains(ox + i + 0.5, oy + j + 0.5));
					assertEquals(expect, s.contains(ox + i, oy + j));
					assertEquals(expect, s.contains(ox + i + 0.7, oy + j + 0.2));
					// the drawn outline may only differ near the pixels' boundary
					if (deep(m, i, j))
					{
						assertEquals("iter " + iter + " pixel " + i + "," + j, expect, path.contains(ox + i + 0.5, oy + j + 0.5));
					}
				}
			}
		}
	}

	@Test
	public void testOneSpanPerRow()
	{
		// the shape of almost every pick region, which has its own outline tracing
		Random rnd = new Random(99);
		for (int iter = 0; iter < 500; iter++)
		{
			int w = 1 + rnd.nextInt(30), h = 1 + rnd.nextInt(30);
			boolean[][] m = new boolean[h][w];
			int a = rnd.nextInt(w), b = a + 1 + rnd.nextInt(w - a);
			// empty rows at either end, and sometimes rows that only touch at a corner
			int r0 = rnd.nextInt(3) == 0 ? rnd.nextInt(h) : 0, r1 = rnd.nextInt(3) == 0 ? r0 + rnd.nextInt(h - r0) : h - 1;
			boolean corners = rnd.nextInt(4) == 0;
			for (int j = r0; j <= r1; j++)
			{
				for (int i = a; i < b; i++)
				{
					m[j][i] = true;
				}
				int na = rnd.nextInt(w), nb = na + 1 + rnd.nextInt(w - na);
				if (!corners && (na >= b || nb <= a))
				{
					// keep the next row overlapping this one
					na = Math.min(na, b - 1);
					nb = Math.max(nb, a + 1);
				}
				a = na;
				b = nb;
			}
			int ox = rnd.nextInt(200) - 100, oy = rnd.nextInt(200) - 100;
			PixelShape s = fromMask(m, ox, oy);
			Path2D.Float path = new Path2D.Float(Path2D.WIND_EVEN_ODD);
			path.append(s.getPathIterator(null), false);
			Path2D.Float exact = s.traceOutline(0, false);
			for (int j = -2; j < h + 2; j++)
			{
				for (int i = -2; i < w + 2; i++)
				{
					boolean expect = j >= 0 && j < h && i >= 0 && i < w && m[j][i];
					assertEquals("iter " + iter + " pixel " + i + "," + j, expect, exact.contains(ox + i + 0.5, oy + j + 0.5));
					if (deep(m, i, j))
					{
						assertEquals("iter " + iter + " pixel " + i + "," + j, expect, path.contains(ox + i + 0.5, oy + j + 0.5));
					}
				}
			}
		}
	}

	@Test
	public void testOutlineIsMerged()
	{
		// a 3x3 square traces as a single 4-vertex loop
		boolean[][] m = {{true, true, true}, {true, true, true}, {true, true, true}};
		PixelShape s = fromMask(m, 10, 20);
		PathIterator it = s.getPathIterator(null);
		int moves = 0, lines = 0;
		float[] c = new float[6];
		while (!it.isDone())
		{
			int t = it.currentSegment(c);
			if (t == PathIterator.SEG_MOVETO)
			{
				moves++;
			}
			else if (t == PathIterator.SEG_LINETO)
			{
				lines++;
			}
			it.next();
		}
		assertEquals(1, moves);
		assertEquals(4, lines);
		assertEquals(new java.awt.Rectangle(10, 20, 3, 3), s.getBounds());
		assertTrue(s.contains(10, 20, 3, 3));
		assertFalse(s.contains(10, 20, 4, 3));
		assertTrue(s.intersects(12.5, 22.5, 5, 5));
		assertFalse(s.intersects(13, 20, 5, 5));
	}
}
