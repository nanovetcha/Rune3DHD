package com.example.standalonehd;

import java.awt.Canvas;
import java.awt.Dimension;
import java.nio.FloatBuffer;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.Model;
import net.runelite.api.Projection;
import net.runelite.api.Renderable;
import net.runelite.api.Scene;
import net.runelite.api.SceneTileModel;
import net.runelite.api.SceneTilePaint;
import net.runelite.api.Texture;
import net.runelite.api.Tile;
import net.runelite.api.hooks.DrawCallbacks;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.rlawt.AWTContext;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;

@Slf4j
@PluginDescriptor(
    name = "Standalone HD Engine",
    description = "Complete custom OpenGL 3D renderer built from scratch",
    tags = {"hd", "graphics", "opengl", "standalone"}
)
public class StandaloneHdPlugin extends Plugin implements DrawCallbacks
{
    private static final int MAX_STATIC_VERTICES = 2_500_000;
    private static final int MAX_DYNAMIC_VERTICES = 600_000;

    @Inject
    private Client client;

    @Inject
    private ClientThread clientThread;

    private AWTContext awtContext;
    private final UiBlitter uiBlitter = new UiBlitter();

    private int sceneProgram;
    private int staticVao, staticVbo, staticVertexCount;
    private int dynamicVao, dynamicVbo;
    private FloatBuffer dynamicBuffer;

    @Override
    protected void startUp()
    {
        clientThread.invoke(() ->
        {
            Canvas canvas = client.getCanvas();
            if (canvas == null) return false;

            awtContext = new AWTContext(canvas);
            awtContext.configurePixelFormat(0, 0, 0);
            awtContext.createGLContext();
            awtContext.makeCurrent();
            GL.createCapabilities();

            String vert = ShaderUtil.loadResource("/com/example/standalonehd/scene.vert");
            String frag = ShaderUtil.loadResource("/com/example/standalonehd/scene.frag");
            sceneProgram = ShaderUtil.compile(vert, frag);

            staticVao = createVertexArray();
            staticVbo = createVertexBuffer(MAX_STATIC_VERTICES);

            dynamicVao = createVertexArray();
            dynamicVbo = createVertexBuffer(MAX_DYNAMIC_VERTICES);
            dynamicBuffer = MemoryUtil.memAllocFloat(MAX_DYNAMIC_VERTICES * SceneUploader.FLOATS_PER_VERTEX);

            uiBlitter.init();

            client.setDrawCallbacks(this);
            client.setGpuFlags(DrawCallbacks.GPU);
            client.resizeCanvas();

            if (client.getScene() != null)
            {
                loadScene(client.getScene());
            }
            return true;
        });
    }

    @Override
    protected void shutDown()
    {
        clientThread.invoke(() ->
        {
            client.setGpuFlags(0);
            client.setDrawCallbacks(null);

            uiBlitter.destroy();
            if (sceneProgram != 0) GL33C.glDeleteProgram(sceneProgram);
            if (staticVao != 0) GL33C.glDeleteVertexArrays(staticVao);
            if (staticVbo != 0) GL33C.glDeleteBuffers(staticVbo);
            if (dynamicVao != 0) GL33C.glDeleteVertexArrays(dynamicVao);
            if (dynamicVbo != 0) GL33C.glDeleteBuffers(dynamicVbo);
            if (dynamicBuffer != null) MemoryUtil.memFree(dynamicBuffer);
            if (awtContext != null) awtContext.destroy();

            client.resizeCanvas();
        });
    }

    @Override
    public void loadScene(Scene scene)
    {
        awtContext.makeCurrent();
        FloatBuffer buf = MemoryUtil.memAllocFloat(MAX_STATIC_VERTICES * SceneUploader.FLOATS_PER_VERTEX);

        Tile[][][] tiles = scene.getTiles();
        for (int z = 0; z < tiles.length; z++)
        {
            for (int x = 0; x < tiles[z].length; x++)
            {
                for (int y = 0; y < tiles[z][x].length; y++)
                {
                    Tile tile = tiles[z][x][y];
                    if (tile == null) continue;

                    for (GameObject obj : tile.getGameObjects())
                    {
                        if (obj == null) continue;
                        Renderable r = obj.getRenderable();
                        Model m = r instanceof Model ? (Model) r : (r != null ? r.getModel() : null);
                        if (m != null)
                        {
                            SceneUploader.uploadModel(m, obj.getX(), obj.getZ(), obj.getY(), obj.getOrientation(), buf);
                        }
                    }
                }
            }
        }

        buf.flip();
        staticVertexCount = buf.limit() / SceneUploader.FLOATS_PER_VERTEX;
        GL33C.glBindBuffer(GL33C.GL_ARRAY_BUFFER, staticVbo);
        GL33C.glBufferSubData(GL33C.GL_ARRAY_BUFFER, 0, buf);
        MemoryUtil.memFree(buf);
    }

    @Override
    public void swapScene(Scene scene)
    {
        // Static VBO already updated in loadScene
    }

    @Override
    public void drawScene(double camX, double camY, double camZ, double pitch, double yaw, int plane)
    {
        awtContext.makeCurrent();
        dynamicBuffer.clear();

        Dimension dim = client.getStretchedDimensions();
        GL33C.glViewport(0, 0, dim.width, dim.height);
        GL33C.glEnable(GL33C.GL_DEPTH_TEST);
        GL33C.glClearColor(0.12f, 0.15f, 0.18f, 1.0f);
        GL33C.glClear(GL33C.GL_COLOR_BUFFER_BIT | GL33C.GL_DEPTH_BUFFER_BIT);

        GL33C.glUseProgram(sceneProgram);

        float[] viewProj = ShaderUtil.buildViewProjMatrix(
            camX, camY, camZ, pitch, yaw, dim.width, dim.height, client.getScale()
        );
        GL33C.glUniformMatrix4fv(GL33C.glGetUniformLocation(sceneProgram, "uViewProj"), false, viewProj);
        GL33C.glUniform3f(GL33C.glGetUniformLocation(sceneProgram, "uCameraPos"),
            (float) camX, (float) camY, (float) camZ);
        GL33C.glUniform3f(GL33C.glGetUniformLocation(sceneProgram, "uSunDir"), 0.45f, 0.78f, 0.42f);

        // Draw static world objects
        GL33C.glBindVertexArray(staticVao);
        GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, staticVertexCount);
    }

    @Override
    public void drawDynamic(Projection projection, Scene scene, Renderable renderable,
                            int orientation, int x, int y, int z, long hash)
    {
        Model model = renderable instanceof Model ? (Model) renderable : renderable.getModel();
        if (model != null)
        {
            SceneUploader.uploadModel(model, x, y, z, orientation, dynamicBuffer);
        }
    }

    @Override
    public void postDrawScene()
    {
        dynamicBuffer.flip();
        int dynVerts = dynamicBuffer.limit() / SceneUploader.FLOATS_PER_VERTEX;
        if (dynVerts > 0)
        {
            GL33C.glBindBuffer(GL33C.GL_ARRAY_BUFFER, dynamicVbo);
            GL33C.glBufferSubData(GL33C.GL_ARRAY_BUFFER, 0, dynamicBuffer);
            GL33C.glBindVertexArray(dynamicVao);
            GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, dynVerts);
        }
    }

    @Override
    public void draw(int overlayColor)
    {
        uiBlitter.render(client);
        awtContext.swapBuffers();
    }

    @Override
    public void drawScenePaint(Scene scene, SceneTilePaint paint, int plane, int tileX, int tileZ)
    {
        // Upload flat terrain quads here using paint.getSwColor(), seColor(), neColor(), nwColor()
    }

    @Override
    public void drawSceneModel(Scene scene, SceneTileModel model, int plane, int tileX, int tileZ)
    {
        // Upload sloped terrain triangles here using model.getVertexX/Y/Z() & triangleColorA/B/C()
    }

    @Override
    public boolean tileInFrustum(Scene scene, int pitchSin, int pitchCos, int yawSin, int yawCos,
                                 int cameraX, int cameraY, int cameraZ, int plane, int msx, int msy)
    {
        return true;
    }

    @Override
    public void animate(Texture texture, int diff)
    {
    }

    private int createVertexArray()
    {
        int vao = GL33C.glGenVertexArrays();
        GL33C.glBindVertexArray(vao);
        return vao;
    }

    private int createVertexBuffer(int maxVertices)
    {
        int vbo = GL33C.glGenBuffers();
        GL33C.glBindBuffer(GL33C.GL_ARRAY_BUFFER, vbo);
        int stride = SceneUploader.FLOATS_PER_VERTEX * Float.BYTES;
        GL33C.glBufferData(GL33C.GL_ARRAY_BUFFER, (long) maxVertices * stride, GL33C.GL_DYNAMIC_DRAW);

        // 0: Position (3 floats)
        GL33C.glEnableVertexAttribArray(0);
        GL33C.glVertexAttribPointer(0, 3, GL33C.GL_FLOAT, false, stride, 0);
        // 1: Color RGB (3 floats)
        GL33C.glEnableVertexAttribArray(1);
        GL33C.glVertexAttribPointer(1, 3, GL33C.GL_FLOAT, false, stride, 3L * Float.BYTES);
        // 2: Normal (3 floats)
        GL33C.glEnableVertexAttribArray(2);
        GL33C.glVertexAttribPointer(2, 3, GL33C.GL_FLOAT, false, stride, 6L * Float.BYTES);

        return vbo;
    }
}

