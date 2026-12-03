package com.example.standalonehd;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.lwjgl.opengl.GL33C;

public class ShaderUtil
{
    public static String loadResource(String path)
    {
        try (InputStream is = ShaderUtil.class.getResourceAsStream(path))
        {
            if (is == null) throw new RuntimeException("Missing resource: " + path);
            return new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))
                .lines().collect(Collectors.joining("\n"));
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    public static int compile(String vertSrc, String fragSrc)
    {
        int vs = GL33C.glCreateShader(GL33C.GL_VERTEX_SHADER);
        GL33C.glShaderSource(vs, vertSrc);
        GL33C.glCompileShader(vs);
        if (GL33C.glGetShaderi(vs, GL33C.GL_COMPILE_STATUS) == GL33C.GL_FALSE)
        {
            throw new RuntimeException("Vert error: " + GL33C.glGetShaderInfoLog(vs));
        }

        int fs = GL33C.glCreateShader(GL33C.GL_FRAGMENT_SHADER);
        GL33C.glShaderSource(fs, fragSrc);
        GL33C.glCompileShader(fs);
        if (GL33C.glGetShaderi(fs, GL33C.GL_COMPILE_STATUS) == GL33C.GL_FALSE)
        {
            throw new RuntimeException("Frag error: " + GL33C.glGetShaderInfoLog(fs));
        }

        int prog = GL33C.glCreateProgram();
        GL33C.glAttachShader(prog, vs);
        GL33C.glAttachShader(prog, fs);
        GL33C.glLinkProgram(prog);
        GL33C.glDeleteShader(vs);
        GL33C.glDeleteShader(fs);
        return prog;
    }

    public static float[] buildViewProjMatrix(double camX, double camY, double camZ,
                                              double pitch, double yaw,
                                              int viewportW, int viewportH, int scale)
    {
        float aspect = (float) viewportW / Math.max(1, viewportH);
        float fovY = (float) (2.0 * Math.atan((viewportH / 2.0) / Math.max(1, scale)));
        float near = 50.0f;
        float far = 16000.0f;
        float f = (float) (1.0 / Math.tan(fovY / 2.0));

        // Perspective matrix (column-major)
        float[] proj = new float[16];
        proj[0] = f / aspect;
        proj[5] = f;
        proj[10] = (far + near) / (near - far);
        proj[11] = -1.0f;
        proj[14] = (2.0f * far * near) / (near - far);

        // OSRS angles are 0..2047
        float pRad = (float) (pitch * Math.PI * 2.0 / 2048.0);
        float yRad = (float) (yaw * Math.PI * 2.0 / 2048.0);

        float cosP = (float) Math.cos(pRad), sinP = (float) Math.sin(pRad);
        float cosY = (float) Math.cos(yRad), sinY = (float) Math.sin(yRad);

        // View rotation + translation (with OSRS Y negated to match scene.vert)
        float tx = (float) -camX;
        float ty = (float) camY;
        float tz = (float) -camZ;

        float[] view = new float[16];
        view[0] = cosY;
        view[1] = sinP * sinY;
        view[2] = -cosP * sinY;
        view[5] = cosP;
        view[6] = sinP;
        view[8] = sinY;
        view[9] = -sinP * cosY;
        view[10] = cosP * cosY;
        view[12] = view[0] * tx + view[4] * ty + view[8] * tz;
        view[13] = view[1] * tx + view[5] * ty + view[9] * tz;
        view[14] = view[2] * tx + view[6] * ty + view[10] * tz;
        view[15] = 1.0f;

        return multiplyMat4(proj, view);
    }

    private static float[] multiplyMat4(float[] a, float[] b)
    {
        float[] r = new float[16];
        for (int col = 0; col < 4; col++)
        {
            for (int row = 0; row < 4; row++)
            {
                r[col * 4 + row] =
                    a[0 * 4 + row] * b[col * 4 + 0] +
                    a[1 * 4 + row] * b[col * 4 + 1] +
                    a[2 * 4 + row] * b[col * 4 + 2] +
                    a[3 * 4 + row] * b[col * 4 + 3];
            }
        }
        return r;
    }
}

