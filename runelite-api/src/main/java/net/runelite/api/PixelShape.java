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
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;

/**
 * A set of whole pixels, stored as horizontal runs per row. Pixel (x, y) covers the unit square
 * [x, x+1) x [y, y+1), so {@link #contains(double, double)} with integer mouse coordinates tests
 * exactly that pixel. The outline is traced lazily and filled with the even-odd rule, so holes
 * are represented correctly.
 * <p>
 * The path is for drawing. It runs through the centres of the outermost pixels, half a pixel inside their boundary,
 * because Java2D's default stroke normalization centres lines on pixel centres: a line on the boundary itself would
 * be drawn inside the shape on its top and left edges but outside it on its bottom and right edges. Its staircase
 * edges are straightened, to within {@link #OUTLINE_TOLERANCE} pixels, so that it is about as cheap to stroke and
 * fill as a polygon. The containment, intersection and bounds tests are exact.
 * <p>
 * An optional clip rectangle limits the pixels the shape contains without cutting its outline: the
 * containment and intersection tests only count pixels inside the clip, while the path and bounds
 * cover all runs. This lets an outline continue past an edge it is drawn clipped to anyway.
 */
final class PixelShape implements Shape
{
	private final int top;
	private final int rows;
	// spans of row r are spans[rowStart[r] .. rowStart[r+1]) as pairs (x0, x1) with x1 exclusive
	private final int[] rowStart;
	private final int[] spans;
	private final Rectangle bounds;
	private final Rectangle clip;
	private Path2D.Float path;

	/**
	 * How far, in pixels, the outline returned by {@link #getPathIterator} may be from the centres of the outermost
	 * pixels.
	 */
	static final float OUTLINE_TOLERANCE = 2.0f;

	/**
	 * @param top      y of the first row
	 * @param rows     number of rows
	 * @param rowStart per-row offsets into {@code spans}, length rows + 1
	 * @param spans    x0, x1 (exclusive) pairs; spans of a row must be sorted and non-overlapping
	 */
	PixelShape(int top, int rows, int[] rowStart, int[] spans)
	{
		this(top, rows, rowStart, spans, null);
	}

	/**
	 * @param top      y of the first row
	 * @param rows     number of rows
	 * @param rowStart per-row offsets into {@code spans}, length rows + 1
	 * @param spans    x0, x1 (exclusive) pairs; spans of a row must be sorted and non-overlapping
	 * @param clip     if not null, only pixels inside it are contained
	 */
	PixelShape(int top, int rows, int[] rowStart, int[] spans, Rectangle clip)
	{
		this.top = top;
		this.rows = rows;
		this.rowStart = rowStart;
		this.spans = spans;

		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
		for (int r = 0; r < rows; r++)
		{
			int s = rowStart[r], e = rowStart[r + 1];
			if (s < e)
			{
				minX = Math.min(minX, spans[s]);
				maxX = Math.max(maxX, spans[e - 1]);
				minY = Math.min(minY, top + r);
				maxY = Math.max(maxY, top + r + 1);
			}
		}
		bounds = minX > maxX ? new Rectangle() : new Rectangle(minX, minY, maxX - minX, maxY - minY);
		this.clip = clip == null ? null : new Rectangle(clip);
	}

	/**
	 * @return whether no pixel is contained (inside the clip, if any)
	 */
	boolean isEmpty()
	{
		if (bounds.isEmpty())
		{
			return true;
		}
		if (clip == null)
		{
			return false;
		}
		return !intersectsPixels(clip.x, clip.y, clip.x + clip.width, clip.y + clip.height);
	}

	/**
	 * @return whether pixel (x, y) is in the set
	 */
	boolean containsPixel(int x, int y)
	{
		if (clip != null && !clip.contains(x, y))
		{
			return false;
		}
		int r = y - top;
		if (r < 0 || r >= rows)
		{
			return false;
		}
		for (int i = rowStart[r], e = rowStart[r + 1]; i < e; i += 2)
		{
			if (x < spans[i])
			{
				return false;
			}
			if (x < spans[i + 1])
			{
				return true;
			}
		}
		return false;
	}

	@Override
	public Rectangle getBounds()
	{
		return new Rectangle(bounds);
	}

	@Override
	public Rectangle2D getBounds2D()
	{
		return new Rectangle2D.Float(bounds.x, bounds.y, bounds.width, bounds.height);
	}

	@Override
	public boolean contains(double x, double y)
	{
		return containsPixel((int) Math.floor(x), (int) Math.floor(y));
	}

	@Override
	public boolean contains(Point2D p)
	{
		return contains(p.getX(), p.getY());
	}

	@Override
	public boolean intersects(double x, double y, double w, double h)
	{
		if (w <= 0 || h <= 0)
		{
			return false;
		}
		int x0 = (int) Math.floor(x), x1 = (int) Math.ceil(x + w);
		int y0 = (int) Math.floor(y), y1 = (int) Math.ceil(y + h);
		if (clip != null)
		{
			x0 = Math.max(x0, clip.x);
			y0 = Math.max(y0, clip.y);
			x1 = Math.min(x1, clip.x + clip.width);
			y1 = Math.min(y1, clip.y + clip.height);
		}
		return intersectsPixels(x0, y0, x1, y1);
	}

	// whether any pixel in [x0, x1) x [y0, y1) is in a run, ignoring the clip
	private boolean intersectsPixels(int x0, int y0, int x1, int y1)
	{
		for (int py = Math.max(y0, top); py < Math.min(y1, top + rows); py++)
		{
			int r = py - top;
			for (int i = rowStart[r], e = rowStart[r + 1]; i < e; i += 2)
			{
				if (spans[i] < x1 && spans[i + 1] > x0)
				{
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public boolean intersects(Rectangle2D r)
	{
		return intersects(r.getX(), r.getY(), r.getWidth(), r.getHeight());
	}

	@Override
	public boolean contains(double x, double y, double w, double h)
	{
		if (w <= 0 || h <= 0)
		{
			return false;
		}
		int x0 = (int) Math.floor(x), x1 = (int) Math.ceil(x + w);
		int y0 = (int) Math.floor(y), y1 = (int) Math.ceil(y + h);
		if (clip != null && (x0 < clip.x || y0 < clip.y || x1 > clip.x + clip.width || y1 > clip.y + clip.height))
		{
			return false;
		}
		for (int py = y0; py < y1; py++)
		{
			int r = py - top;
			if (r < 0 || r >= rows)
			{
				return false;
			}
			boolean covered = false;
			for (int i = rowStart[r], e = rowStart[r + 1]; i < e; i += 2)
			{
				if (spans[i] <= x0 && spans[i + 1] >= x1)
				{
					covered = true;
					break;
				}
			}
			if (!covered)
			{
				return false;
			}
		}
		return true;
	}

	@Override
	public boolean contains(Rectangle2D r)
	{
		return contains(r.getX(), r.getY(), r.getWidth(), r.getHeight());
	}

	@Override
	public PathIterator getPathIterator(AffineTransform at)
	{
		return outline().getPathIterator(at);
	}

	@Override
	public PathIterator getPathIterator(AffineTransform at, double flatness)
	{
		return outline().getPathIterator(at, flatness);
	}

	private Path2D.Float outline()
	{
		if (path == null)
		{
			path = traceOutline(OUTLINE_TOLERANCE, true);
		}
		return path;
	}

	/*
	 * Directed boundary edges with the interior on the right (screen coordinates, y down):
	 * top edges run +x, right edges +y, bottom edges -x, left edges -y. Every vertex has equal in and out degree,
	 * so following unused outgoing edges always closes a loop.
	 */
	/**
	 * The outline: the pixels' boundary, or with inset the centres of the outermost pixels, each loop straightened to
	 * within tol (0 for the exact staircase).
	 */
	Path2D.Float traceOutline(float tol, boolean inset)
	{
		Path2D.Float p = new Path2D.Float(Path2D.WIND_EVEN_ODD);
		LoopWriter w = new LoopWriter(p, tol, inset);
		if (bounds.isEmpty() || traceSimple(w))
		{
			return p;
		}

		// collect edges: (sx, sy, ex, ey)
		int cap = 64;
		int[] e = new int[cap * 4];
		int n = 0;

		for (int r = 0; r <= rows; r++)
		{
			int y = top + r;
			// vertical edges of row r
			if (r < rows)
			{
				for (int i = rowStart[r], end = rowStart[r + 1]; i < end; i += 2)
				{
					if (n + 2 > cap)
					{
						cap *= 2;
						e = Arrays.copyOf(e, cap * 4);
					}
					int a = spans[i], b = spans[i + 1];
					// left edge, upwards
					e[n * 4] = a;
					e[n * 4 + 1] = y + 1;
					e[n * 4 + 2] = a;
					e[n * 4 + 3] = y;
					n++;
					// right edge, downwards
					e[n * 4] = b;
					e[n * 4 + 1] = y;
					e[n * 4 + 2] = b;
					e[n * 4 + 3] = y + 1;
					n++;
				}
			}

			// horizontal edges on the line between row r-1 (above) and row r (below)
			int as = r > 0 ? rowStart[r - 1] : 0, ae = r > 0 ? rowStart[r] : 0;
			int bs = r < rows ? rowStart[r] : 0, be = r < rows ? rowStart[r + 1] : 0;
			// sweep both span lists, emitting maximal intervals where exactly one side is covered
			int ia = as, ib = bs;
			int covA = 0, covB = 0;
			int prevX = 0;
			int prevState = 0; // 1 = below only (top edge), -1 = above only (bottom edge)
			while (ia < ae || ib < be)
			{
				int xa = ia < ae ? spans[ia] : Integer.MAX_VALUE;
				int xb = ib < be ? spans[ib] : Integer.MAX_VALUE;
				int x = Math.min(xa, xb);
				// apply all events at x
				while (ia < ae && spans[ia] == x)
				{
					covA ^= 1;
					ia++;
				}
				while (ib < be && spans[ib] == x)
				{
					covB ^= 1;
					ib++;
				}
				int state = covB - covA;
				if (state != prevState)
				{
					if (prevState != 0 && x > prevX)
					{
						if (n + 1 > cap)
						{
							cap *= 2;
							e = Arrays.copyOf(e, cap * 4);
						}
						if (prevState > 0)
						{
							e[n * 4] = prevX;
							e[n * 4 + 2] = x;
						}
						else
						{
							e[n * 4] = x;
							e[n * 4 + 2] = prevX;
						}
						e[n * 4 + 1] = y;
						e[n * 4 + 3] = y;
						n++;
					}
					prevX = x;
					prevState = state;
				}
			}
		}

		// index edges by their start vertex: open addressing on the vertex, edges starting at the same vertex (at most
		// two, where two pixels touch only at a corner) chained through link
		final long[] slotKey = new long[Integer.highestOneBit(Math.max(n, 4) * 2 - 1) * 2];
		final int[] head = new int[slotKey.length];
		final int[] link = new int[n];
		for (int i = 0; i < n; i++)
		{
			final int sl = slot(slotKey, key(e[i * 4], e[i * 4 + 1]));
			// edge indices + 1, so 0 is none
			link[i] = head[sl];
			head[sl] = i + 1;
		}
		final boolean[] used = new boolean[n];

		for (int start = 0; start < n; start++)
		{
			if (used[start])
			{
				continue;
			}
			int cur = start;
			w.add(e[cur * 4], e[cur * 4 + 1]);
			while (true)
			{
				used[cur] = true;
				final int ex = e[cur * 4 + 2], ey = e[cur * 4 + 3];
				final int sl = slot(slotKey, key(ex, ey));
				int h = head[sl];
				while (h != 0 && used[h - 1])
				{
					h = link[h - 1];
				}
				head[sl] = h;
				if (h == 0)
				{
					w.add(ex, ey);
					break;
				}
				final int next = h - 1;
				// a vertex only where the direction changes
				if (Integer.signum(e[next * 4 + 2] - e[next * 4]) != Integer.signum(ex - e[cur * 4])
					|| Integer.signum(e[next * 4 + 3] - e[next * 4 + 1]) != Integer.signum(ey - e[cur * 4 + 1]))
				{
					w.add(ex, ey);
				}
				cur = next;
			}
			w.close();
		}
		return p;
	}

	// the slot of vertex key k in keys (0 is an empty slot; keys are never 0), claiming an empty one if absent
	private static int slot(long[] keys, long k)
	{
		final int mask = keys.length - 1;
		int s = (int) ((k * 0x9E3779B97F4A7C15L) >>> 40) & mask;
		while (keys[s] != 0 && keys[s] != k)
		{
			s = (s + 1) & mask;
		}
		keys[s] = k;
		return s;
	}

	/**
	 * The outline of the common case, one span per row with each span overlapping the next one: down the right ends,
	 * then back up the left ends.
	 *
	 * @return false, having written nothing, if the shape is not of that form
	 */
	private boolean traceSimple(LoopWriter w)
	{
		int r0 = 0, r1 = rows - 1;
		while (rowStart[r0] == rowStart[r0 + 1])
		{
			r0++;
		}
		while (rowStart[r1] == rowStart[r1 + 1])
		{
			r1--;
		}
		for (int r = r0; r <= r1; r++)
		{
			if (rowStart[r + 1] - rowStart[r] != 2)
			{
				return false;
			}
			if (r < r1 && Math.max(spans[rowStart[r]], spans[rowStart[r + 1]]) >= Math.min(spans[rowStart[r] + 1], spans[rowStart[r + 1] + 1]))
			{
				return false;
			}
		}
		w.add(spans[rowStart[r0]], top + r0);
		w.add(spans[rowStart[r0] + 1], top + r0);
		for (int r = r0; r <= r1; r++)
		{
			final int x1 = spans[rowStart[r] + 1];
			if (r == r1 || spans[rowStart[r + 1] + 1] != x1)
			{
				w.add(x1, top + r + 1);
				if (r < r1)
				{
					w.add(spans[rowStart[r + 1] + 1], top + r + 1);
				}
			}
		}
		w.add(spans[rowStart[r1]], top + r1 + 1);
		for (int r = r1; r > r0; r--)
		{
			final int x0 = spans[rowStart[r]];
			if (spans[rowStart[r - 1]] != x0)
			{
				w.add(x0, top + r);
				w.add(spans[rowStart[r - 1]], top + r);
			}
		}
		w.add(spans[rowStart[r0]], top + r0);
		w.close();
		return true;
	}

	/**
	 * Straightens each closed loop of p (Douglas-Peucker): keeps the fewest vertices such that every dropped vertex is
	 * within tol of the loop's new edges. Loops less than 4 tol across are kept as they are.
	 */
	static Path2D.Float straighten(Path2D.Float p, float tol)
	{
		Path2D.Float out = new Path2D.Float(p.getWindingRule());
		LoopWriter w = new LoopWriter(out, tol, false);
		float[] c = new float[6];
		for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next())
		{
			if (it.currentSegment(c) == PathIterator.SEG_CLOSE)
			{
				w.close();
			}
			else
			{
				w.add(c[0], c[1]);
			}
		}
		return out;
	}

	/**
	 * Collects the vertices of one closed loop at a time, and adds each loop to a path, optionally moved half a pixel
	 * inwards, and straightened.
	 */
	private static final class LoopWriter
	{
		private final Path2D.Float out;
		private final float tol;
		private final boolean inset;
		private float[] v = new float[64];
		private float[] u = new float[64];
		private int n;

		LoopWriter(Path2D.Float out, float tol, boolean inset)
		{
			this.out = out;
			this.tol = tol;
			this.inset = inset;
		}

		void add(float x, float y)
		{
			if (n + 2 > v.length)
			{
				v = Arrays.copyOf(v, v.length * 2);
			}
			v[n++] = x;
			v[n++] = y;
		}

		void close()
		{
			if (n >= 4 && v[n - 2] == v[0] && v[n - 1] == v[1])
			{
				// the closing vertex is the start again
				n -= 2;
			}
			if (inset && n >= 6)
			{
				if (u.length < n)
				{
					u = new float[v.length];
				}
				inset(v, n, u);
				straightenLoop(u, n, tol, out);
			}
			else
			{
				straightenLoop(v, n, tol, out);
			}
			n = 0;
		}
	}

	/**
	 * Moves the vertices of an axis-aligned loop half a pixel inwards, onto the centres of its outermost pixels: by
	 * half the inward normal of both edges at a corner (the interior is on the right, y down).
	 */
	private static void inset(float[] v, int n, float[] out)
	{
		final int count = n / 2;
		for (int i = 0; i < count; i++)
		{
			final int a = (i + count - 1) % count, b = (i + 1) % count;
			final float d1x = Math.signum(v[2 * i] - v[2 * a]), d1y = Math.signum(v[2 * i + 1] - v[2 * a + 1]);
			final float d2x = Math.signum(v[2 * b] - v[2 * i]), d2y = Math.signum(v[2 * b + 1] - v[2 * i + 1]);
			// inward normals (-dy, dx); along a straight edge both are the same, so take it once
			float nx = -d1y, ny = d1x;
			if (d2x != d1x || d2y != d1y)
			{
				nx -= d2y;
				ny += d2x;
			}
			out[2 * i] = v[2 * i] + 0.5f * nx;
			out[2 * i + 1] = v[2 * i + 1] + 0.5f * ny;
		}
	}

	private static void straightenLoop(float[] v, int n, float tol, Path2D.Float out)
	{
		if (n >= 4 && v[n - 2] == v[0] && v[n - 1] == v[1])
		{
			// the closing vertex is the start again
			n -= 2;
		}
		final int count = n / 2;
		if (count < 3)
		{
			return;
		}
		// vertex count stands for vertex 0 again, closing the loop
		final boolean[] keep = new boolean[count + 1];
		float minX = v[0], maxX = v[0], minY = v[1], maxY = v[1];
		for (int i = 1; i < count; i++)
		{
			minX = Math.min(minX, v[2 * i]);
			maxX = Math.max(maxX, v[2 * i]);
			minY = Math.min(minY, v[2 * i + 1]);
			maxY = Math.max(maxY, v[2 * i + 1]);
		}
		if (maxX - minX < 4 * tol || maxY - minY < 4 * tol)
		{
			Arrays.fill(keep, true);
		}
		else
		{
			// split the loop at vertex 0 and the vertex farthest from it, then each part recursively
			int far = 1;
			float farD = -1;
			for (int i = 1; i < count; i++)
			{
				final float dx = v[2 * i] - v[0], dy = v[2 * i + 1] - v[1], d = dx * dx + dy * dy;
				if (d > farD)
				{
					farD = d;
					far = i;
				}
			}
			keep[0] = keep[far] = keep[count] = true;
			final float tol2 = tol * tol;
			final int[] stack = new int[2 * count + 4];
			int sp = 0;
			stack[sp++] = 0;
			stack[sp++] = far;
			stack[sp++] = far;
			stack[sp++] = count;
			while (sp > 0)
			{
				final int b = stack[--sp], a = stack[--sp];
				if (b - a < 2)
				{
					continue;
				}
				final int ib = b == count ? 0 : b;
				final float ax = v[2 * a], ay = v[2 * a + 1], dx = v[2 * ib] - ax, dy = v[2 * ib + 1] - ay;
				final float len2 = dx * dx + dy * dy;
				int m = -1;
				float md = tol2;
				for (int i = a + 1; i < b; i++)
				{
					final float px = v[2 * i] - ax, py = v[2 * i + 1] - ay;
					final float t = len2 == 0 ? 0 : (px * dx + py * dy) / len2;
					final float d;
					if (t <= 0)
					{
						d = px * px + py * py;
					}
					else if (t >= 1)
					{
						d = (px - dx) * (px - dx) + (py - dy) * (py - dy);
					}
					else
					{
						final float cr = px * dy - py * dx;
						d = cr * cr / len2;
					}
					if (d > md)
					{
						md = d;
						m = i;
					}
				}
				if (m >= 0)
				{
					keep[m] = true;
					stack[sp++] = a;
					stack[sp++] = m;
					stack[sp++] = m;
					stack[sp++] = b;
				}
			}
		}
		out.moveTo(v[0], v[1]);
		for (int i = 1; i < count; i++)
		{
			if (keep[i])
			{
				out.lineTo(v[2 * i], v[2 * i + 1]);
			}
		}
		out.lineTo(v[0], v[1]);
		out.closePath();
	}

	private static long key(int x, int y)
	{
		// 22 bits each, offset to be positive; ample for canvas coordinates
		return ((long) (x + (1 << 21)) << 22) | (y + (1 << 21));
	}
}
