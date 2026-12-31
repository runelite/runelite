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

/**
 * Float matrix and quaternion routines of the client, transcribed operation for operation from its bytecode so the
 * results are bit-identical (float arithmetic is neither associative nor does a decompiler keep the grouping).
 * Matrices are 16 floats in {@link FloatProjection#getProjection()} order (column major): a point transforms as
 * {@code M * (x, y, z, 1)}.
 */
final class PickMath
{
	private PickMath()
	{
	}

	/**
	 * The model to world matrix the software renderer builds for a sub world view model (fq.ml): a rotation of
	 * {@code orientation} about the vertical axis as a quaternion (vj.af), turned into a matrix (vp.pb) with the
	 * translation. The quaternion is (0, s, 0, c) of half the angle (its two other axis angle factors are the
	 * identity), so only the terms of vp.pb with s and c are kept; the dropped terms are all 0 and would at most change
	 * the sign of the zero entries, which only ever reach the pick through sums with nonzero terms.
	 */
	static float[] modelMatrix(int orientation, float x, float y, float z)
	{
		final float angle = (float) orientation * 0.0030679614F;
		// vj.pe
		final float s = (float) Math.sin((double) (0.5F * angle));
		final float c = (float) Math.cos((double) (angle * 0.5F));
		final float cc = c * c, ss = s * s, sc = s * c;
		float[] m = new float[16];
		m[0] = cc - ss;
		m[2] = -sc - sc;
		m[5] = cc + ss;
		m[8] = sc + sc;
		m[10] = cc - ss;
		m[12] = x;
		m[13] = y;
		m[14] = z;
		m[15] = 1.0F;
		return m;
	}

	/**
	 * Transform a point, as the client does it (vp.aw).
	 */
	static float tx(float[] m, float x, float y, float z)
	{
		return (m[12] + (((y * m[4]) + (x * m[0])) + (z * m[8])));
	}

	static float ty(float[] m, float x, float y, float z)
	{
		return ((((m[5] * y) + (x * m[1])) + (z * m[9])) + m[13]);
	}

	static float tz(float[] m, float x, float y, float z)
	{
		return (m[14] + (((y * m[6]) + (x * m[2])) + (z * m[10])));
	}

	/**
	 * Inverse, as the client computes it (vp.ar), with its determinant (vp.ae) inlined.
	 */
	static float[] invert(float[] m)
	{
		float[] r = new float[16];
		float v2 = (1.0F / (((m[9] * (m[3] * m[6])) * m[12]) + (((((m[8] * (m[5] * m[3])) * m[14]) + ((((((m[12] * ((m[5] * m[2]) * m[11])) + (((((m[9] * (m[4] * m[2])) * m[15]) + (((((((m[11] * (m[4] * m[1])) * m[14]) + ((((m[14] * ((m[7] * m[0]) * m[9])) + (((((m[10] * (m[5] * m[0])) * m[15]) - (m[14] * ((m[5] * m[0]) * m[11]))) - (m[15] * (m[9] * (m[0] * m[6])))) + (m[13] * ((m[0] * m[6]) * m[11])))) - (m[13] * (m[10] * (m[7] * m[0])))) - (m[15] * ((m[1] * m[4]) * m[10])))) + (m[15] * ((m[6] * m[1]) * m[8]))) - (m[12] * ((m[6] * m[1]) * m[11]))) - ((m[8] * (m[7] * m[1])) * m[14])) + (((m[7] * m[1]) * m[10]) * m[12]))) - ((m[11] * (m[2] * m[4])) * m[13])) - (m[15] * ((m[5] * m[2]) * m[8])))) + (m[13] * ((m[7] * m[2]) * m[8]))) - (m[12] * ((m[7] * m[2]) * m[9]))) - ((m[9] * (m[3] * m[4])) * m[14])) + (m[13] * (m[10] * (m[3] * m[4]))))) - ((m[10] * (m[3] * m[5])) * m[12])) - ((m[8] * (m[6] * m[3])) * m[13]))));
		r[0] = (((((m[13] * (m[11] * m[6])) + ((((m[10] * m[5]) * m[15]) - (m[14] * (m[11] * m[5]))) - (m[15] * (m[6] * m[9])))) + ((m[9] * m[7]) * m[14])) - ((m[7] * m[10]) * m[13])) * v2);
		r[1] = (((((((m[15] * (m[10] * (-m[1]))) + ((m[11] * m[1]) * m[14])) + (m[15] * (m[9] * m[2]))) - (m[13] * (m[11] * m[2]))) - (m[14] * (m[9] * m[3]))) + ((m[3] * m[10]) * m[13])) * v2);
		r[2] = (v2 * (((((((m[6] * m[1]) * m[15]) - ((m[7] * m[1]) * m[14])) - (m[15] * (m[2] * m[5]))) + (m[13] * (m[7] * m[2]))) + (m[14] * (m[3] * m[5]))) - (m[13] * (m[6] * m[3]))));
		r[3] = (v2 * ((m[9] * (m[6] * m[3])) + ((((((m[1] * m[7]) * m[10]) + (m[11] * (m[6] * (-m[1])))) + ((m[2] * m[5]) * m[11])) - (m[9] * (m[7] * m[2]))) - ((m[3] * m[5]) * m[10]))));
		r[4] = ((((((m[15] * (m[8] * m[6])) + ((m[14] * (m[11] * m[4])) + ((m[10] * (-m[4])) * m[15]))) - ((m[11] * m[6]) * m[12])) - ((m[7] * m[8]) * m[14])) + ((m[7] * m[10]) * m[12])) * v2);
		r[5] = (((((m[12] * (m[2] * m[11])) + (((m[15] * (m[10] * m[0])) - ((m[11] * m[0]) * m[14])) - ((m[2] * m[8]) * m[15]))) + (m[14] * (m[3] * m[8]))) - (m[12] * (m[10] * m[3]))) * v2);
		r[6] = (((((((m[15] * ((-m[0]) * m[6])) + ((m[7] * m[0]) * m[14])) + (m[15] * (m[2] * m[4]))) - ((m[2] * m[7]) * m[12])) - ((m[4] * m[3]) * m[14])) + (m[12] * (m[6] * m[3]))) * v2);
		r[7] = (((((m[3] * m[4]) * m[10]) + (((m[7] * m[2]) * m[8]) + ((((m[6] * m[0]) * m[11]) - (m[10] * (m[7] * m[0]))) - (m[11] * (m[4] * m[2]))))) - ((m[6] * m[3]) * m[8])) * v2);
		r[8] = (v2 * (((m[13] * (m[8] * m[7])) + (((((m[9] * m[4]) * m[15]) - (m[13] * (m[4] * m[11]))) - ((m[8] * m[5]) * m[15])) + ((m[11] * m[5]) * m[12]))) - (m[12] * (m[7] * m[9]))));
		r[9] = (v2 * (((m[9] * m[3]) * m[12]) + ((((m[15] * (m[1] * m[8])) + (((m[11] * m[0]) * m[13]) + (m[15] * ((-m[0]) * m[9])))) - ((m[1] * m[11]) * m[12])) - (m[13] * (m[3] * m[8])))));
		r[10] = (((((((m[15] * (m[5] * m[0])) - ((m[0] * m[7]) * m[13])) - (m[15] * (m[1] * m[4]))) + (m[12] * (m[7] * m[1]))) + (m[13] * (m[3] * m[4]))) - ((m[3] * m[5]) * m[12])) * v2);
		r[11] = ((((m[3] * m[5]) * m[8]) + ((((m[11] * (m[1] * m[4])) + ((m[11] * ((-m[0]) * m[5])) + (m[9] * (m[0] * m[7])))) - (m[8] * (m[7] * m[1]))) - ((m[3] * m[4]) * m[9]))) * v2);
		r[12] = (v2 * (((m[9] * m[6]) * m[12]) + ((((((m[10] * m[4]) * m[13]) + ((m[9] * (-m[4])) * m[14])) + ((m[5] * m[8]) * m[14])) - (m[12] * (m[10] * m[5]))) - (m[13] * (m[6] * m[8])))));
		r[13] = (v2 * (((((m[1] * m[10]) * m[12]) + ((((m[9] * m[0]) * m[14]) - (m[13] * (m[0] * m[10]))) - ((m[8] * m[1]) * m[14]))) + ((m[8] * m[2]) * m[13])) - (m[12] * (m[2] * m[9]))));
		r[14] = ((((((((m[5] * (-m[0])) * m[14]) + ((m[0] * m[6]) * m[13])) + ((m[1] * m[4]) * m[14])) - ((m[1] * m[6]) * m[12])) - (m[13] * (m[2] * m[4]))) + (m[12] * (m[2] * m[5]))) * v2);
		r[15] = (v2 * (((m[9] * (m[2] * m[4])) + ((m[8] * (m[6] * m[1])) + ((((m[5] * m[0]) * m[10]) - ((m[0] * m[6]) * m[9])) - (m[10] * (m[1] * m[4]))))) - (m[8] * (m[5] * m[2]))));
		return r;
	}

	/**
	 * m combined with o, as the client computes it (vp.ak).
	 */
	static float[] multiply(float[] m, float[] o)
	{
		float[] r = new float[16];
		r[0] = ((o[12] * m[3]) + (((m[0] * o[0]) + (o[4] * m[1])) + (m[2] * o[8])));
		r[1] = ((((o[1] * m[0]) + (m[1] * o[5])) + (o[9] * m[2])) + (o[13] * m[3]));
		r[2] = ((((m[1] * o[6]) + (o[2] * m[0])) + (o[10] * m[2])) + (o[14] * m[3]));
		r[3] = ((m[3] * o[15]) + (((o[7] * m[1]) + (o[3] * m[0])) + (m[2] * o[11])));
		r[4] = ((m[7] * o[12]) + (((o[4] * m[5]) + (o[0] * m[4])) + (o[8] * m[6])));
		r[5] = ((m[7] * o[13]) + ((m[6] * o[9]) + ((o[1] * m[4]) + (o[5] * m[5]))));
		r[6] = ((o[14] * m[7]) + ((m[6] * o[10]) + ((m[5] * o[6]) + (o[2] * m[4]))));
		r[7] = (((m[6] * o[11]) + ((m[5] * o[7]) + (m[4] * o[3]))) + (o[15] * m[7]));
		r[8] = ((((m[8] * o[0]) + (m[9] * o[4])) + (m[10] * o[8])) + (m[11] * o[12]));
		r[9] = ((o[13] * m[11]) + (((o[5] * m[9]) + (o[1] * m[8])) + (o[9] * m[10])));
		r[10] = (((m[10] * o[10]) + ((m[9] * o[6]) + (m[8] * o[2]))) + (m[11] * o[14]));
		r[11] = (((o[11] * m[10]) + ((m[8] * o[3]) + (o[7] * m[9]))) + (o[15] * m[11]));
		r[12] = ((((o[0] * m[12]) + (m[13] * o[4])) + (m[14] * o[8])) + (m[15] * o[12]));
		r[13] = ((o[13] * m[15]) + (((m[12] * o[1]) + (o[5] * m[13])) + (m[14] * o[9])));
		r[14] = ((o[14] * m[15]) + (((m[13] * o[6]) + (m[12] * o[2])) + (o[10] * m[14])));
		r[15] = ((((m[13] * o[7]) + (m[12] * o[3])) + (o[11] * m[14])) + (o[15] * m[15]));
		return r;
	}
}
