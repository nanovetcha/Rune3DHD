package com.example.standalonehd;

import java.nio.FloatBuffer;
import net.runelite.api.Model;
import net.runelite.api.Scene;
import net.runelite.api.SceneTileModel;
import net.runelite.api.SceneTilePaint;
import net.runelite.api.Tile;

public class SceneUploader
{
    public static final int FLOATS_PER_VERTEX = 9; // pos(3) + rgb(3) + normal(3)

    // Converts OSRS packed 16-bit HSL into linear RGB floats
    public static void hslToRgb(int hsl, float[] outRgb)
    {
        if (hsl == 12345678 || hsl < 0)
        {
            outRgb[0] = 0f;
            outRgb[1] = 0f;
            outRgb[2] = 0f;
            return;
        }

        double hue = ((hsl >> 10) & 0x3F) / 64.0 + 0.0078125;
        double sat = ((hsl >> 7) & 0x07) / 8.0 + 0.0625;
        double lum = (hsl & 0x7F) / 128.0;

        double r = lum, g = lum, b = lum;
        if (sat > 0.0)
        {
            double q = lum < 0.5 ? lum * (1.0 + sat) : lum + sat - lum * sat;
            double p = 2.0 * lum - q;
            r = hueToRgb(p, q, hue + 1.0 / 3.0);
            g = hueToRgb(p, q, hue);
            b = hueToRgb(p, q, hue - 1.0 / 3.0);
        }

        // Convert sRGB to linear space for modern HD lighting
        outRgb[0] = (float) Math.pow(r, 2.2);
        outRgb[1] = (float) Math.pow(g, 2.2);
        outRgb[2] = (float) Math.pow(b, 2.2);
    }

    private static double hueToRgb(double p, double q, double t)
    {
        if (t < 0) t += 1;
        if (t > 1) t -= 1;
        if (t < 1.0 / 6.0) return p + (q - p) * 6.0 * t;
        if (t < 1.0 / 2.0) return q;
        if (t < 2.0 / 3.0) return p + (q - p) * (2.0 / 3.0 - t) * 6.0;
        return p;
    }

    public static void uploadModel(Model model, int offsetX, int offsetY, int offsetZ,
                                   int orientation, FloatBuffer out)
    {
        int faceCount = model.getFaceCount();
        float[] vx = model.getVerticesX();
        float[] vy = model.getVerticesY();
        float[] vz = model.getVerticesZ();
        int[] f1 = model.getFaceIndices1();
        int[] f2 = model.getFaceIndices2();
        int[] f3 = model.getFaceIndices3();
        int[] c1 = model.getFaceColors1();
        int[] c2 = model.getFaceColors2();
        int[] c3 = model.getFaceColors3();
        byte[] alphas = model.getFaceAlphas();

        // OSRS orientation is 0..2047 (2048 = 360 degrees)
        double rad = orientation * (Math.PI * 2.0 / 2048.0);
        float sin = (float) Math.sin(rad);
        float cos = (float) Math.cos(rad);

        float[] rgb1 = new float[3];
        float[] rgb2 = new float[3];
        float[] rgb3 = new float[3];

        for (int i = 0; i < faceCount; i++)
        {
            if (c3[i] == -2 || (alphas != null && (alphas[i] & 0xFF) == 255))
            {
                continue; // Skip hidden/fully transparent faces
            }

            int i1 = f1[i], i2 = f2[i], i3 = f3[i];

            float x1 = vx[i1] * cos + vz[i1] * sin + offsetX;
            float y1 = vy[i1] + offsetY;
            float z1 = vz[i1] * cos - vx[i1] * sin + offsetZ;

            float x2 = vx[i2] * cos + vz[i2] * sin + offsetX;
            float y2 = vy[i2] + offsetY;
            float z2 = vz[i2] * cos - vx[i2] * sin + offsetZ;

            float x3 = vx[i3] * cos + vz[i3] * sin + offsetX;
            float y3 = vy[i3] + offsetY;
            float z3 = vz[i3] * cos - vx[i3] * sin + offsetZ;

            // Compute flat triangle normal
            float ux = x2 - x1, uy = y2 - y1, uz = z2 - z1;
            float wx = x3 - x1, wy = y3 - y1, wz = z3 - z1;
            float nx = uy * wz - uz * wy;
            float ny = uz * wx - ux * wz;
            float nz = ux * wy - uy * wx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 0.0001f)
            {
                nx /= len;
                ny /= len;
                nz /= len;
            }

            hslToRgb(c1[i], rgb1);
            hslToRgb(c3[i] == -1 ? c1[i] : c2[i], rgb2);
            hslToRgb(c3[i] == -1 ? c1[i] : c3[i], rgb3);

            if (out.remaining() < 27)
            {
                return;
            }

            putVertex(out, x1, y1, z1, rgb1, nx, ny, nz);
            putVertex(out, x2, y2, z2, rgb2, nx, ny, nz);
            putVertex(out, x3, y3, z3, rgb3, nx, ny, nz);
        }
    }

    private static void putVertex(FloatBuffer out, float x, float y, float z,
                                  float[] rgb, float nx, float ny, float nz)
    {
        out.put(x).put(y).put(z);
        out.put(rgb[0]).put(rgb[1]).put(rgb[2]);
        out.put(nx).put(ny).put(nz);
    }
}

