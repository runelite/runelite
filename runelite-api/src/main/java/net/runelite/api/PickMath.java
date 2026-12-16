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
	 * translation.
	 */
	static float[] modelMatrix(int orientation, float x, float y, float z)
	{
		final float angle = (float) orientation * 0.0030679614F;
		// vj.af(angle, 0, 0): q = axis angle (0, 1, 0, angle) * axis angle (1, 0, 0, 0) * axis angle (0, 0, 1, 0)
		float[] q = axisAngle(0.0F, 1.0F, 0.0F, angle);
		mulQuat(q, axisAngle(1.0F, 0.0F, 0.0F, 0.0F));
		mulQuat(q, axisAngle(0.0F, 0.0F, 1.0F, 0.0F));
		final float qx = q[0], qy = q[1], qz = q[2], qw = q[3];
		float v3 = qw * qw;
		float v4 = qw * qx;
		float v5 = qy * qw;
		float v6 = qz * qw;
		float v7 = qx * qx;
		float v8 = qy * qx;
		float v9 = qz * qx;
		float v10 = qy * qy;
		float v11 = qz * qy;
		float v12 = qz * qz;
		float[] m = new float[16];
		m[0] = v3 + v7 - v12 - v10;
		m[1] = v6 + v8 + v6 + v8;
		m[2] = v9 - v5 - v5 + v9;
		m[4] = v8 - v6 - v6 + v8;
		m[5] = v3 + v10 - v7 - v12;
		m[6] = v11 + v11 + v4 + v4;
		m[8] = v9 + v9 + v5 + v5;
		m[9] = v11 - v4 - v4 + v11;
		m[10] = v3 + v12 - v10 - v7;
		m[12] = x;
		m[13] = y;
		m[14] = z;
		m[15] = 1.0F;
		return m;
	}

	// quaternion (x, y, z, w) from an axis and angle (vj.pe)
	private static float[] axisAngle(float ax, float ay, float az, float angle)
	{
		float s = (float) Math.sin((double) (0.5F * angle));
		float c = (float) Math.cos((double) (angle * 0.5F));
		return new float[]{s * ax, s * ay, s * az, c};
	}

	// p = p * q (vj.av)
	private static void mulQuat(float[] p, float[] q)
	{
		final float px = p[0], py = p[1], pz = p[2], pw = p[3];
		final float qx = q[0], qy = q[1], qz = q[2], qw = q[3];
		p[0] = ((qy * pz) + ((qw * px) + (pw * qx))) - (py * qz);
		p[1] = ((qy * pw) + ((py * qw) - (pz * qx))) + (px * qz);
		p[2] = (((qw * pz) + (py * qx)) - (qy * px)) + (qz * pw);
		p[3] = (((pw * qw) - (qx * px)) - (qy * py)) - (pz * qz);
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
	 * Determinant, as the client computes it (vp.ae).
	 */
	static float det(float[] m)
	{
		return (((m[9] * (m[3] * m[6])) * m[12]) + (((((m[8] * (m[5] * m[3])) * m[14]) + ((((((m[12] * ((m[5] * m[2]) * m[11])) + (((((m[9] * (m[4] * m[2])) * m[15]) + (((((((m[11] * (m[4] * m[1])) * m[14]) + ((((m[14] * ((m[7] * m[0]) * m[9])) + (((((m[10] * (m[5] * m[0])) * m[15]) - (m[14] * ((m[5] * m[0]) * m[11]))) - (m[15] * (m[9] * (m[0] * m[6])))) + (m[13] * ((m[0] * m[6]) * m[11])))) - (m[13] * (m[10] * (m[7] * m[0])))) - (m[15] * ((m[1] * m[4]) * m[10])))) + (m[15] * ((m[6] * m[1]) * m[8]))) - (m[12] * ((m[6] * m[1]) * m[11]))) - ((m[8] * (m[7] * m[1])) * m[14])) + (((m[7] * m[1]) * m[10]) * m[12]))) - ((m[11] * (m[2] * m[4])) * m[13])) - (m[15] * ((m[5] * m[2]) * m[8])))) + (m[13] * ((m[7] * m[2]) * m[8]))) - (m[12] * ((m[7] * m[2]) * m[9]))) - ((m[9] * (m[3] * m[4])) * m[14])) + (m[13] * (m[10] * (m[3] * m[4]))))) - ((m[10] * (m[3] * m[5])) * m[12])) - ((m[8] * (m[6] * m[3])) * m[13])));
	}

	/**
	 * Inverse, as the client computes it (vp.ar).
	 */
	static float[] invert(float[] m)
	{
		float[] r = new float[16];
		float v2 = (1.0F / det(m));
		float v3 = (((((m[13] * (m[11] * m[6])) + ((((m[10] * m[5]) * m[15]) - (m[14] * (m[11] * m[5]))) - (m[15] * (m[6] * m[9])))) + ((m[9] * m[7]) * m[14])) - ((m[7] * m[10]) * m[13])) * v2);
		float v4 = (((((((m[15] * (m[10] * (-m[1]))) + ((m[11] * m[1]) * m[14])) + (m[15] * (m[9] * m[2]))) - (m[13] * (m[11] * m[2]))) - (m[14] * (m[9] * m[3]))) + ((m[3] * m[10]) * m[13])) * v2);
		float v5 = (v2 * (((((((m[6] * m[1]) * m[15]) - ((m[7] * m[1]) * m[14])) - (m[15] * (m[2] * m[5]))) + (m[13] * (m[7] * m[2]))) + (m[14] * (m[3] * m[5]))) - (m[13] * (m[6] * m[3]))));
		float v6 = (v2 * ((m[9] * (m[6] * m[3])) + ((((((m[1] * m[7]) * m[10]) + (m[11] * (m[6] * (-m[1])))) + ((m[2] * m[5]) * m[11])) - (m[9] * (m[7] * m[2]))) - ((m[3] * m[5]) * m[10]))));
		float v7 = ((((((m[15] * (m[8] * m[6])) + ((m[14] * (m[11] * m[4])) + ((m[10] * (-m[4])) * m[15]))) - ((m[11] * m[6]) * m[12])) - ((m[7] * m[8]) * m[14])) + ((m[7] * m[10]) * m[12])) * v2);
		float v8 = (((((m[12] * (m[2] * m[11])) + (((m[15] * (m[10] * m[0])) - ((m[11] * m[0]) * m[14])) - ((m[2] * m[8]) * m[15]))) + (m[14] * (m[3] * m[8]))) - (m[12] * (m[10] * m[3]))) * v2);
		float v9 = (((((((m[15] * ((-m[0]) * m[6])) + ((m[7] * m[0]) * m[14])) + (m[15] * (m[2] * m[4]))) - ((m[2] * m[7]) * m[12])) - ((m[4] * m[3]) * m[14])) + (m[12] * (m[6] * m[3]))) * v2);
		float v10 = (((((m[3] * m[4]) * m[10]) + (((m[7] * m[2]) * m[8]) + ((((m[6] * m[0]) * m[11]) - (m[10] * (m[7] * m[0]))) - (m[11] * (m[4] * m[2]))))) - ((m[6] * m[3]) * m[8])) * v2);
		float v11 = (v2 * (((m[13] * (m[8] * m[7])) + (((((m[9] * m[4]) * m[15]) - (m[13] * (m[4] * m[11]))) - ((m[8] * m[5]) * m[15])) + ((m[11] * m[5]) * m[12]))) - (m[12] * (m[7] * m[9]))));
		float v12 = (v2 * (((m[9] * m[3]) * m[12]) + ((((m[15] * (m[1] * m[8])) + (((m[11] * m[0]) * m[13]) + (m[15] * ((-m[0]) * m[9])))) - ((m[1] * m[11]) * m[12])) - (m[13] * (m[3] * m[8])))));
		float v13 = (((((((m[15] * (m[5] * m[0])) - ((m[0] * m[7]) * m[13])) - (m[15] * (m[1] * m[4]))) + (m[12] * (m[7] * m[1]))) + (m[13] * (m[3] * m[4]))) - ((m[3] * m[5]) * m[12])) * v2);
		float v14 = ((((m[3] * m[5]) * m[8]) + ((((m[11] * (m[1] * m[4])) + ((m[11] * ((-m[0]) * m[5])) + (m[9] * (m[0] * m[7])))) - (m[8] * (m[7] * m[1]))) - ((m[3] * m[4]) * m[9]))) * v2);
		float v15 = (v2 * (((m[9] * m[6]) * m[12]) + ((((((m[10] * m[4]) * m[13]) + ((m[9] * (-m[4])) * m[14])) + ((m[5] * m[8]) * m[14])) - (m[12] * (m[10] * m[5]))) - (m[13] * (m[6] * m[8])))));
		float v16 = (v2 * (((((m[1] * m[10]) * m[12]) + ((((m[9] * m[0]) * m[14]) - (m[13] * (m[0] * m[10]))) - ((m[8] * m[1]) * m[14]))) + ((m[8] * m[2]) * m[13])) - (m[12] * (m[2] * m[9]))));
		float v17 = ((((((((m[5] * (-m[0])) * m[14]) + ((m[0] * m[6]) * m[13])) + ((m[1] * m[4]) * m[14])) - ((m[1] * m[6]) * m[12])) - (m[13] * (m[2] * m[4]))) + (m[12] * (m[2] * m[5]))) * v2);
		float v18 = (v2 * (((m[9] * (m[2] * m[4])) + ((m[8] * (m[6] * m[1])) + ((((m[5] * m[0]) * m[10]) - ((m[0] * m[6]) * m[9])) - (m[10] * (m[1] * m[4]))))) - (m[8] * (m[5] * m[2]))));
		r[0] = v3;
		r[1] = v4;
		r[2] = v5;
		r[3] = v6;
		r[4] = v7;
		r[5] = v8;
		r[6] = v9;
		r[7] = v10;
		r[8] = v11;
		r[9] = v12;
		r[10] = v13;
		r[11] = v14;
		r[12] = v15;
		r[13] = v16;
		r[14] = v17;
		r[15] = v18;
		return r;
	}

	/**
	 * m = m combined with o, in place, as the client computes it (vp.ak).
	 */
	static void multiply(float[] m, float[] o)
	{
		float v3 = ((o[12] * m[3]) + (((m[0] * o[0]) + (o[4] * m[1])) + (m[2] * o[8])));
		float v4 = ((((o[1] * m[0]) + (m[1] * o[5])) + (o[9] * m[2])) + (o[13] * m[3]));
		float v5 = ((((m[1] * o[6]) + (o[2] * m[0])) + (o[10] * m[2])) + (o[14] * m[3]));
		float v6 = ((m[3] * o[15]) + (((o[7] * m[1]) + (o[3] * m[0])) + (m[2] * o[11])));
		float v7 = ((m[7] * o[12]) + (((o[4] * m[5]) + (o[0] * m[4])) + (o[8] * m[6])));
		float v8 = ((m[7] * o[13]) + ((m[6] * o[9]) + ((o[1] * m[4]) + (o[5] * m[5]))));
		float v9 = ((o[14] * m[7]) + ((m[6] * o[10]) + ((m[5] * o[6]) + (o[2] * m[4]))));
		float v10 = (((m[6] * o[11]) + ((m[5] * o[7]) + (m[4] * o[3]))) + (o[15] * m[7]));
		float v11 = ((((m[8] * o[0]) + (m[9] * o[4])) + (m[10] * o[8])) + (m[11] * o[12]));
		float v12 = ((o[13] * m[11]) + (((o[5] * m[9]) + (o[1] * m[8])) + (o[9] * m[10])));
		float v13 = (((m[10] * o[10]) + ((m[9] * o[6]) + (m[8] * o[2]))) + (m[11] * o[14]));
		float v14 = (((o[11] * m[10]) + ((m[8] * o[3]) + (o[7] * m[9]))) + (o[15] * m[11]));
		float v15 = ((((o[0] * m[12]) + (m[13] * o[4])) + (m[14] * o[8])) + (m[15] * o[12]));
		float v16 = ((o[13] * m[15]) + (((m[12] * o[1]) + (o[5] * m[13])) + (m[14] * o[9])));
		float v17 = ((o[14] * m[15]) + (((m[13] * o[6]) + (m[12] * o[2])) + (o[10] * m[14])));
		float v18 = ((((m[13] * o[7]) + (m[12] * o[3])) + (o[11] * m[14])) + (o[15] * m[15]));
		m[0] = v3;
		m[1] = v4;
		m[2] = v5;
		m[3] = v6;
		m[4] = v7;
		m[5] = v8;
		m[6] = v9;
		m[7] = v10;
		m[8] = v11;
		m[9] = v12;
		m[10] = v13;
		m[11] = v14;
		m[12] = v15;
		m[13] = v16;
		m[14] = v17;
		m[15] = v18;
	}
}
