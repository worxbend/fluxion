package io.worxbend.lodeember.client.gfx;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;

/** Compiles shaders. The GLSL version lives only here, so an OpenGL ES mode can be added in one place. */
public final class Shaders {
    private static final String VERSION = "#version 150\n";

    private static final String BATCH_VERTEX = """
            in vec4 a_position;
            in vec4 a_color;
            in vec2 a_texCoord0;
            uniform mat4 u_projTrans;
            out vec4 v_color;
            out vec2 v_uv;
            void main() {
                v_color = vec4(a_color.rgb, a_color.a * (255.0 / 254.0));
                v_uv = a_texCoord0;
                gl_Position = u_projTrans * a_position;
            }
            """;
    private static final String BATCH_FRAGMENT = """
            in vec4 v_color;
            in vec2 v_uv;
            uniform sampler2D u_texture;
            out vec4 o_color;
            void main() {
                o_color = v_color * texture(u_texture, v_uv);
            }
            """;

    private Shaders() {}

    /** Sources without a version line. Throws with the compiler's words if they are wrong. */
    public static ShaderProgram compile(String vertex, String fragment) {
        ShaderProgram p = new ShaderProgram(VERSION + vertex, VERSION + fragment);
        if (!p.isCompiled()) {
            throw new IllegalStateException("Shader: " + p.getLog());
        }
        return p;
    }

    /** For a {@code SpriteBatch}: libGDX's own default does not compile in an OpenGL 3.2 core context. */
    public static ShaderProgram batch() {
        return compile(BATCH_VERTEX, BATCH_FRAGMENT);
    }

    /** With this vertex shader a full-screen pass can be drawn through a batch; it hands on {@code v_uv}, {@code v_color}. */
    public static ShaderProgram pass(String fragment) {
        return compile(BATCH_VERTEX, fragment);
    }
}
