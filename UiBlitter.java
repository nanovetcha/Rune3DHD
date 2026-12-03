package com.example.standalonehd;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;

public class UiBlitter
{
    private int uiTexture;
    private int uiProgram;
    private int emptyVao;
    private int texWidth = -1;
    private int texHeight = -1;

    public void init()
    {
        uiTexture = GL33C.glGenTextures();
        GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, uiTexture);
        GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MIN_FILTER, GL33C.GL_LINEAR);
        GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MAG_FILTER, GL33C.GL_LINEAR);

        String vert = "#version 330 core\n"
            + "out vec2 uv;\n"
            + "void main() {\n"
            + "  vec2 pos = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n"
            + "  uv = vec2(pos.x, 1.0 - pos.y);\n"
            + "  gl_Position = vec4(pos * 2.0 - 1.0, 0.0, 1.0);\n"
            + "}";

        String frag = "#version 330 core\n"
            + "in vec2 uv;\n"
            + "out vec4 color;\n"
            + "uniform sampler2D uUiTex;\n"
            + "void main() {\n"
            + "  vec4 c = texture(uUiTex, uv);\n"
            + "  // OSRS stores ARGB in int buffer; swizzle BGRA -> RGBA\n"
            + "  color = vec4(c.b, c.g, c.r, c.a);\n"
            + "}";

        uiProgram = ShaderUtil.compile(vert, frag);
        emptyVao = GL33C.glGenVertexArrays();
    }

    public void render(Client client)
    {
        BufferProvider provider = client.getBufferProvider();
        if (provider == null || !(provider.getImage() instanceof BufferedImage))
        {
            return;
        }

        BufferedImage img = (BufferedImage) provider.getImage();
        int w = img.getWidth();
        int h = img.getHeight();
        int[] pixels = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();

        GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, uiTexture);
        IntBuffer buf = MemoryUtil.memAllocInt(pixels.length);
        buf.put(pixels).flip();

        if (w != texWidth || h != texHeight)
        {
            texWidth = w;
            texHeight = h;
            GL33C.glTexImage2D(GL33C.GL_TEXTURE_2D, 0, GL33C.GL_RGBA8, w, h, 0,
                GL33C.GL_RGBA, GL33C.GL_UNSIGNED_BYTE, buf);
        }
        else
        {
            GL33C.glTexSubImage2D(GL33C.GL_TEXTURE_2D, 0, 0, 0, w, h,
                GL33C.GL_RGBA, GL33C.GL_UNSIGNED_BYTE, buf);
        }
        MemoryUtil.memFree(buf);

        GL33C.glDisable(GL33C.GL_DEPTH_TEST);
        GL33C.glEnable(GL33C.GL_BLEND);
        GL33C.glBlendFunc(GL33C.GL_SRC_ALPHA, GL33C.GL_ONE_MINUS_SRC_ALPHA);

        GL33C.glUseProgram(uiProgram);
        GL33C.glBindVertexArray(emptyVao);
        GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, 3);

        GL33C.glDisable(GL33C.GL_BLEND);
    }

    public void destroy()
    {
        if (uiTexture != 0) GL33C.glDeleteTextures(uiTexture);
        if (uiProgram != 0) GL33C.glDeleteProgram(uiProgram);
        if (emptyVao != 0) GL33C.glDeleteVertexArrays(emptyVao);
    }
}

