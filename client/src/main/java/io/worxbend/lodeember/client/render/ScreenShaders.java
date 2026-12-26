package io.worxbend.lodeember.client.render;

/** Fragment sources of {@link Pipeline}. Textures made on the CPU start at the top row, frame buffers at the bottom. */
final class ScreenShaders {
    /**
     * Sprites and particles, without blending. The target's alpha holds glow, so the vertex colour's alpha says how to
     * draw: below 0.5 the whole shape in one colour with glow 2a, above it the picture with its own glow x (2a - 1).
     * Glowing sprite pixels are stored with an alpha of 254.
     */
    static final String ACTOR = """
            in vec4 v_color;
            in vec2 v_uv;
            uniform sampler2D u_texture;
            // Glow that every pixel of a picture has at least, so that it can be made out in the dark.
            uniform float u_lift;
            out vec4 o_color;
            void main() {
                vec4 t = texture(u_texture, v_uv);
                if (t.a < 0.5) {
                    discard;
                }
                if (v_color.a < 0.498) {
                    o_color = vec4(v_color.rgb, v_color.a * 2.0);
                } else {
                    float own = t.a < 0.998 ? 1.0 : 0.0;
                    o_color = vec4(t.rgb * v_color.rgb, max(u_lift, own * (v_color.a - 0.5) * 2.0));
                }
            }
            """;

    /** A soft round light, added up. */
    static final String HALO = """
            in vec4 v_color;
            in vec2 v_uv;
            uniform sampler2D u_texture;
            out vec4 o_color;
            void main() {
                float near = max(0.0, 1.0 - length(v_uv * 2.0 - 1.0));
                o_color = vec4(v_color.rgb * v_color.a * near * near, 1.0) * texture(u_texture, vec2(0.5)).a;
            }
            """;

    /** What is bright enough to bloom, at half size. */
    static final String BRIGHT = """
            in vec4 v_color;
            in vec2 v_uv;
            uniform sampler2D u_texture;
            uniform vec2 u_texel;
            out vec4 o_color;
            vec3 hot(vec2 at) {
                vec4 s = texture(u_texture, at);
                return max(vec3(0.0), s.rgb * s.a - 0.35) * 1.1;
            }
            void main() {
                vec2 at = vec2(v_uv.x, 1.0 - v_uv.y);
                vec2 h = u_texel * 0.5;
                o_color = vec4((hot(at + h) + hot(at - h) + hot(at + vec2(h.x, -h.y)) + hot(at + vec2(-h.x, h.y))) * 0.25, 1.0);
            }
            """;

    static final String BLUR = """
            in vec4 v_color;
            in vec2 v_uv;
            uniform sampler2D u_texture;
            uniform vec2 u_step;
            uniform float u_radius;
            out vec4 o_color;
            void main() {
                vec2 at = vec2(v_uv.x, 1.0 - v_uv.y);
                vec3 sum = vec3(0.0);
                float total = 0.0;
                for (int k = -5; k <= 5; k++) {
                    float g = exp(-float(k * k) * 2.2 / (u_radius * u_radius));
                    sum += texture(u_texture, at + u_step * float(k)).rgb * g;
                    total += g;
                }
                o_color = vec4(sum / total, 1.0);
            }
            """;

    /** Light, bloom and grading in one go: art-audio.md 6.1, steps 3 to 6. */
    static final String COMPOSE = """
            in vec4 v_color;
            in vec2 v_uv;
            uniform sampler2D u_texture;
            uniform sampler2D u_cells;
            uniform sampler2D u_mask;
            uniform sampler2D u_grid;
            uniform sampler2D u_lamp;
            uniform sampler2D u_halo;
            uniform sampler2D u_bloomSmall;
            uniform sampler2D u_bloomLarge;
            uniform vec2 u_origin;
            uniform vec4 u_gridBox;
            uniform vec3 u_ambientTop;
            uniform vec3 u_ambientBottom;
            uniform vec4 u_lampAt;
            uniform vec3 u_lampColor;
            uniform float u_time;
            uniform float u_shimmer;
            uniform float u_under;
            uniform float u_danger;
            uniform float u_tide;
            uniform float u_ground;
            out vec4 o_color;
            const vec2 SIZE = vec2(480.0, 270.0);
            const float PI = 3.14159265;

            float dither(ivec2 p) {
                int x = p.x & 3;
                int y = p.y & 3;
                int a = x ^ y;
                return float(((a & 1) << 3) | ((y & 1) << 2) | (a & 2) | ((y & 2) >> 1)) / 16.0 - 0.47;
            }

            float grain(vec2 p) {
                return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
            }

            float lamp(vec2 world) {
                vec2 to = world - u_lampAt.xy;
                float d = length(to);
                if (d >= 200.0 || u_lampAt.w <= 0.0) {
                    return 0.0;
                }
                float angle = atan(to.y, to.x);
                float off = abs(mod(angle - u_lampAt.z + PI, 2.0 * PI) - PI);
                float cone = 1.0 - smoothstep(0.30, 0.62, off);
                float light = 0.80 * exp(-d / 100.0) + cone * 0.95 * exp(-d / 240.0);
                float through = texture(u_lamp, vec2(angle / (2.0 * PI), d / 200.0)).r;
                return light * through * (1.0 - smoothstep(130.0, 200.0, d)) * u_lampAt.w;
            }

            void main() {
                ivec2 p = ivec2(v_uv * SIZE);
                vec2 at = v_uv;
                vec2 world = vec2(p) + 0.5 + u_origin;
                float heat = texture(u_mask, at).g;
                float bend = u_shimmer * heat * sin(world.y * 0.55 + u_time * 0.11) + u_under * sin(world.y * 0.16 + u_time * 0.05);
                at.x = clamp(at.x + floor(bend + 0.5) / SIZE.x, 0.5 / SIZE.x, 1.0 - 0.5 / SIZE.x);

                vec4 scene = texture(u_texture, vec2(at.x, 1.0 - at.y));
                vec4 mask = texture(u_mask, at);
                if (mask.r > 0.0) {
                    scene = mix(scene, texture(u_cells, at), mask.r);
                }
                vec4 grid = texture(u_grid, (world - u_gridBox.xy) / u_gridBox.zw);
                // Daylight reaches a little into the ground.
                float known = max(grid.a, clamp(1.0 - (world.y - u_ground - 20.0) / 110.0, 0.0, 1.0));
                float glow = scene.a;
                if (mask.b > 0.5 && glow < 0.75) {
                    glow *= mix(0.60, 1.0, known);
                }
                vec3 halo = texture(u_halo, vec2(v_uv.x, 1.0 - v_uv.y)).rgb;
                vec3 ambient = mix(u_ambientTop, u_ambientBottom, v_uv.y) * mix(0.52, 1.0, known);
                ambient = max(ambient, vec3(0.085, 0.10, 0.125) * known);
                float ahead = clamp(1.0 - (u_tide - world.y) / 46.0, 0.0, 1.0);
                vec3 light = ambient + min(vec3(1.2), grid.rgb * 1.8) + lamp(world) * u_lampColor + halo * 1.1
                        + vec3(1.0, 0.42, 0.12) * ahead * ahead * 0.9 + dither(p) * 0.035;
                light = mix(light, 0.95 + (light - 0.95) * 0.22, step(0.95, light));
                vec3 own = scene.rgb * glow;
                float unlit = 1.0 - min(1.0, max(own.r, max(own.g, own.b)) * 1.1);
                vec3 c = scene.rgb * max(light, vec3(0.0)) * unlit + own * 0.92 + halo * 0.07 * unlit;
                c = mix(c, c * 0.6 + vec3(0.137, 0.412, 0.549) * 0.22, u_under * 0.5);
                vec2 up = vec2(v_uv.x, 1.0 - v_uv.y);
                c += texture(u_bloomSmall, up).rgb * 0.22 + texture(u_bloomLarge, up).rgb * 0.50;

                vec2 v = v_uv * 2.0 - 1.0;
                float edge = pow(v.x * v.x * 0.6 + v.y * v.y * 0.5, 1.3);
                c *= 1.0 - 0.42 * edge;
                c = mix(c, vec3(0.42, 0.03, 0.05), clamp(edge * u_danger, 0.0, 0.55));
                c = mix(c, 0.75 + 0.25 * (1.0 - exp(-(c - 0.75) / 0.25)), step(0.75, c));
                c += grain(vec2(p)) * 0.022 * (1.0 - c) + vec3(0.004, 0.003, 0.012);
                o_color = vec4(c, 1.0);
            }
            """;

    private ScreenShaders() {}
}
