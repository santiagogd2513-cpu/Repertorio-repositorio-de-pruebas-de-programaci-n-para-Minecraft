package modbase.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import modbase.ModBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class OrbitScene {
    private static final ResourceLocation PLANET = new ResourceLocation(ModBase.ID, "textures/gui/planet.png");
    private static final ResourceLocation CLOUDS = new ResourceLocation(ModBase.ID, "textures/gui/orbital_clouds.png");
    private static final int PLANET_TEXTURE_SIZE = 576;
    private static final Vec3 SUN = new Vec3(-0.72, 0.71, -0.48).normalize();
    private static final int CERAMIC = 0xA2A9B2;
    private static final int TITANIUM = 0x606D7E;
    private static final int DARK = 0x2A354B;
    private static final int LIGHT = 0x79DCFF;
    private static final List<Panel> CHASSIS = chassis();
    private static final List<Star> STARS = stars();
    private static final double NEAR = 0.34;
    private static final Shot[] SHOTS = {
            new Shot(0, 10, -0.94, -0.32, 0.44, 0.30, -0.36, 3.3, 5.1, 0.27, 0.54),
            new Shot(10, 23, 0.84, 0.29, -0.44, -0.20, 0.31, 4.3, 6.1, 0.72, 0.45),
            new Shot(23, 40, -0.49, 0.21, 0.23, 0.11, -0.20, 4.5, 14.1, 0.37, 0.51),
            new Shot(40, 56, -0.26, 0.75, 0.46, 0.11, 0.15, 11.7, 8.5, 0.48, 0.62),
            new Shot(56, 74, 1.14, 2.35, 0.19, -0.26, -0.10, 7.3, 9.0, 0.55, 0.42),
            new Shot(74, 91, 2.35, 3.95, -0.26, -0.38, 0.15, 9.0, 12.7, 0.46, 0.52),
            new Shot(91, 106, -2.32, -1.09, -0.38, 0.33, -0.20, 12.7, 6.1, 0.52, 0.66),
            new Shot(106, 120, -1.09, -0.36, 0.33, 0.12, 0.12, 6.1, 11.6, 0.61, 0.49)
    };

    private OrbitScene() {}

    static void render(GuiGraphics gui, double time) {
        if (time >= OrbitalClient.DESCENT) {
            descent(gui, time - OrbitalClient.DESCENT);
            return;
        }
        Shot shot = SHOTS[SHOTS.length - 1];
        for (Shot candidate : SHOTS) {
            if (time < candidate.end) {
                shot = candidate;
                break;
            }
        }
        double progress = Mth.clamp((time - shot.start) / (shot.end - shot.start), 0, 1);
        double reveal = OrbitalClient.smooth(time / 40);
        drawSky(gui, time, 1.36 - 0.15 * reveal, 0.41 + 0.12 * reveal, 1.04 - 0.09 * reveal);

        double lock = OrbitalClient.smooth((time - 83) / 35);
        var mesh = new ArrayList<>(CHASSIS);
        float[] tilts = new float[3];
        for (int ring = 0; ring < tilts.length; ring++) {
            double phase = ring * 1.79 + time * (0.32 - ring * 0.078);
            tilts[ring] = (float) (Math.sin(phase) * (1 - lock) * 0.74);
            addRing(mesh, ringRadius(ring), ringDepth(ring), phase, tilts[ring], lock);
        }
        addLens(mesh, lock);
        drawShip(gui, mesh, shot, progress, tilts);
    }

    private static void drawSky(GuiGraphics gui, double time, double size, double centerX, double centerY) {
        int width = gui.guiWidth();
        int height = gui.guiHeight();
        gui.fillGradient(0, 0, width, height, 0xFF020308, 0xFF0C1727);
        for (Star star : STARS) {
            int x = (int) ((star.x + time * 0.0009) % 1 * width);
            int y = (int) (star.y * height);
            gui.fill(x, y, x + 1, y + 1, star.color);
        }

        int diameter = (int) (height * size);
        int x = (int) (width * centerX) - diameter / 2;
        int y = (int) (height * centerY) - diameter / 2;
        RenderSystem.enableBlend();
        gui.blit(PLANET, x, y, diameter, diameter, 0, 0, PLANET_TEXTURE_SIZE, PLANET_TEXTURE_SIZE,
                PLANET_TEXTURE_SIZE, PLANET_TEXTURE_SIZE);
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(x + diameter / 2.0, y + diameter / 2.0, 0);
        pose.mulPose(Axis.ZP.rotationDegrees((float) (time * 0.11)));
        pose.translate(-x - diameter / 2.0, -y - diameter / 2.0, 0);
        gui.blit(CLOUDS, x, y, diameter, diameter, 0, 0, PLANET_TEXTURE_SIZE, PLANET_TEXTURE_SIZE,
                PLANET_TEXTURE_SIZE, PLANET_TEXTURE_SIZE);
        pose.popPose();
        gui.flush();
    }

    private static void descent(GuiGraphics gui, double time) {
        double progress = Mth.clamp(time / (OrbitalClient.ORBIT_END - OrbitalClient.DESCENT), 0, 1);
        double dive = Math.pow(progress, 1.6);
        int width = gui.guiWidth();
        int height = gui.guiHeight();
        drawSky(gui, time + 120, 1.22 + dive * 7.0, 0.51 + 0.10 * dive, 0.96 + .28 * dive);

        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        var matrix = gui.pose().last().pose();
        double swing = Math.sin(time * 0.15);
        double cut = progress < .28 ? 0 : (progress < .68 ? 1 : 2);
        double x = width * (0.64 + 0.12 * swing - .075 * cut);
        double y = height * (0.39 + 0.25 * dive + 0.05 * Math.sin(time * 0.23));
        Vec3 body = new Vec3(x, y, 0);
        Vec3 axis = new Vec3(1, .17 + .80 * dive, 0).normalize();
        Vec3 side = new Vec3(-axis.y, axis.x, 0);
        double span = height * (.037 + .040 * dive) * (1 + .17 * cut);
        double heat = OrbitalClient.smooth((progress - .28) / .56);
        Vec3 nose = body.add(axis.scale(span * 1.8));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int band = 0; band < 6; band++) {
            double radius = span * (1.26 - band * .16);
            double length = span * (12 - band * 1.26) * (.55 + heat * 1.70);
            Vec3 tail = body.subtract(axis.scale(length));
            int trail = heat > .42 ? (band > 3 ? 0xFFF0B2 : 0xF97426) : 0x69C8FF;
            triangle(buffer, matrix, tail, body.add(side.scale(radius)), nose,
                    OrbitalVisuals.color(trail, 26 + band * 15));
            triangle(buffer, matrix, tail, nose, body.subtract(side.scale(radius)),
                    OrbitalVisuals.color(trail, 22 + band * 14));
        }

        Vec3 spine = body.subtract(axis.scale(span * .45));
        Vec3 rear = body.subtract(axis.scale(span * 1.4));
        Vec3 port = spine.add(side.scale(span * .58));
        Vec3 starboard = spine.subtract(side.scale(span * .65));
        Vec3 keel = body.add(axis.scale(span * .18)).subtract(side.scale(span * .12));
        triangle(buffer, matrix, rear, port, keel, 0xFF919BA6);
        triangle(buffer, matrix, port, nose, keel, 0xFFC3CBD2);
        triangle(buffer, matrix, rear, keel, starboard, 0xFF313947);
        triangle(buffer, matrix, starboard, keel, nose, 0xFF5A5356);
        triangle(buffer, matrix, rear, spine.add(side.scale(span * .80)), port, 0xFFC6814C);
        triangle(buffer, matrix, nose, keel, nose.subtract(axis.scale(span * .72)).add(side.scale(span * .18)),
                OrbitalVisuals.color(0xFFB362, 58 + 170 * heat));
        for (int spark = 0; spark < 23; spark++) {
            double trail = (time * (1.3 + spark % 6 * .14) + spark * .73) % 1;
            Vec3 tip = spine.subtract(axis.scale(trail * span * (4.8 + spark % 7)))
                    .add(side.scale(Math.sin(spark * 2.39996) * span * (.64 + trail * 2.9)));
            triangle(buffer, matrix, tip, tip.subtract(axis.scale(span * .69)),
                    tip.add(side.scale(span * .049)),
                    OrbitalVisuals.color(0xFFCE7B, 165 * heat * (1 - trail)));
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        // The stronger atmospheric veil starts only late in the descent.
        double atmosphere = OrbitalClient.smooth((progress - 0.64) / 0.36);
        if (atmosphere > 0) {
            gui.fillGradient(0, 0, width, height, OrbitalVisuals.color(0x34577A, atmosphere * 86),
                    OrbitalVisuals.color(0x93B6CF, atmosphere * 135));
        }
    }

    private static void triangle(BufferBuilder buffer, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 c, int color) {
        OrbitalVisuals.vertex(buffer, matrix, a, color);
        OrbitalVisuals.vertex(buffer, matrix, b, color);
        OrbitalVisuals.vertex(buffer, matrix, c, color);
    }

    private static void drawShip(GuiGraphics gui, List<Panel> mesh, Shot shot, double t, float[] tilts) {
        double yaw = Mth.lerp(t, shot.yawStart, shot.yawEnd);
        double pitch = Mth.lerp(t, shot.pitchStart, shot.pitchEnd);
        double depth = Mth.lerp(t, shot.depthStart, shot.depthEnd);
        double centerX = gui.guiWidth() * Mth.lerp(t, shot.xStart, shot.xEnd);
        double centerY = gui.guiHeight() * (0.47 + Math.sin(t * Math.PI) * 0.075);
        double lens = gui.guiHeight() * 1.05;
        Vec3 sunlight = SUN.zRot((float) -shot.roll).xRot((float) -pitch).yRot((float) -yaw);
        var matrix = gui.pose().last().pose();
        var buffer = Tesselator.getInstance().getBuilder();

        // The GUI color has already been composed. Use a fresh depth buffer for the station.
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Vec3[] polygon = new Vec3[4];
        Vec3[] clipped = new Vec3[8];
        for (Panel face : mesh) {
            polygon[0] = move(face.a, yaw, pitch, shot.roll, depth);
            polygon[1] = move(face.b, yaw, pitch, shot.roll, depth);
            polygon[2] = move(face.c, yaw, pitch, shot.roll, depth);
            polygon[3] = move(face.d, yaw, pitch, shot.roll, depth);
            int count = clipNear(polygon, clipped);
            if (count < 3) {
                continue;
            }

            Vec3 normal = face.b.subtract(face.a).cross(face.c.subtract(face.a)).normalize();
            double light = Math.max(0, normal.dot(sunlight));
            if (light > 0 && !face.emissive) {
                light *= ringShadow(face.a.add(face.b).add(face.c).add(face.d).scale(0.25), sunlight, tilts);
            }
            Vec3 facing = normal.yRot((float) yaw).xRot((float) pitch).zRot((float) shot.roll);
            double rim = Math.pow(1 - Math.abs(facing.z), 3) * 0.28 * light;
            int color = face.emissive ? 0xFF000000 | face.color
                    : shade(face.color, 0.24 + light * 0.87 + rim, light);
            Vec3 first = project(clipped[0], centerX, centerY, lens);
            for (int index = 1; index + 1 < count; index++) {
                OrbitalVisuals.vertex(buffer, matrix, first, color);
                OrbitalVisuals.vertex(buffer, matrix, project(clipped[index], centerX, centerY, lens), color);
                OrbitalVisuals.vertex(buffer, matrix, project(clipped[index + 1], centerX, centerY, lens), color);
            }
        }
        var rendered = buffer.endOrDiscardIfEmpty();
        if (rendered != null) {
            BufferUploader.drawWithShader(rendered);
        }
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static double ringShadow(Vec3 surface, Vec3 sunlight, float[] tilts) {
        double illumination = 1;
        for (int ring = 0; ring < tilts.length; ring++) {
            Vec3 ray = sunlight.xRot(-tilts[ring]);
            if (Math.abs(ray.z) < 0.001) {
                continue;
            }
            Vec3 local = surface.xRot(-tilts[ring]);
            double distance = (ringDepth(ring) - local.z) / ray.z;
            if (distance < 0.36) {
                continue;
            }
            double radius = Math.hypot(local.x + ray.x * distance, local.y + ray.y * distance);
            double edge = radius - ringRadius(ring);
            double inner = OrbitalClient.smooth((edge + 0.31) / 0.075);
            double outer = OrbitalClient.smooth((0.19 - edge) / 0.075);
            illumination *= 1 - 0.70 * inner * outer;
        }
        return illumination;
    }

    private static double ringRadius(int index) {
        return 2.38 + index * 0.36;
    }

    private static double ringDepth(int index) {
        return index * 0.72 - 0.88;
    }

    private static int clipNear(Vec3[] polygon, Vec3[] output) {
        Vec3 previous = polygon[polygon.length - 1];
        int count = 0;
        for (Vec3 current : polygon) {
            boolean inside = current.z >= NEAR;
            if (inside != (previous.z >= NEAR)) {
                output[count++] = previous.lerp(current, (NEAR - previous.z) / (current.z - previous.z));
            }
            if (inside) {
                output[count++] = current;
            }
            previous = current;
        }
        return count;
    }

    private static Vec3 move(Vec3 v, double yaw, double pitch, double roll, double depth) {
        return v.yRot((float) yaw).xRot((float) pitch).zRot((float) roll).add(0, 0, depth);
    }

    private static Vec3 project(Vec3 point, double centerX, double centerY, double lens) {
        double scale = lens / point.z;
        return new Vec3(centerX + point.x * scale, centerY - point.y * scale, -512 * (1 - NEAR / point.z));
    }

    private static int shade(int rgb, double light, double warmth) {
        int r = Mth.clamp((int) ((rgb >> 16 & 255) * light + 15 * warmth), 0, 255);
        int g = Mth.clamp((int) ((rgb >> 8 & 255) * light + 7 * warmth), 0, 255);
        int b = Mth.clamp((int) ((rgb & 255) * light + 12), 0, 255);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void addRing(List<Panel> mesh, double radius, double z, double phase, double tilt, double lock) {
        for (int s = 0; s < 64; s++) {
            double a = phase + s * Math.PI / 32 + 0.003;
            double b = phase + (s + 1) * Math.PI / 32 - 0.003;
            double inner = radius - 0.28;
            double outer = radius + (s % 8 == 0 ? 0.26 : 0.13);
            double front = z - 0.17;
            double back = z + 0.17;
            int material = s % 8 < 5 ? CERAMIC : TITANIUM;
            ringPanel(mesh, inner, outer, front, front, b, a, tilt, material, false);
            if (s % 4 == 0) {
                ringPanel(mesh, outer - 0.033, outer - 0.017, front - 0.005, front - 0.005,
                        b - 0.012, a + 0.012, tilt, 0xAF744A, false);
            }
            ringPanel(mesh, inner, outer, back, back, a, b, tilt, TITANIUM, false);
            ringPanel(mesh, outer, outer, front, back, b, a, tilt, DARK, false);
            ringPanel(mesh, inner, inner, front, back, a, b, tilt, TITANIUM, false);
            if (s % 4 < 2) {
                int blue = lock > 0.8 ? LIGHT : 0x357997;
                ringPanel(mesh, inner + 0.035, inner + 0.064, front - 0.004, front - 0.004,
                        a + 0.014, b - 0.014, tilt, blue, true);
            }
        }
    }

    private static void addLens(List<Panel> mesh, double lock) {
        int center = shade(0x77BED9, 0.27 + 0.92 * lock, 0.02) & 0xFFFFFF;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            double b = (i + 1) * Math.PI / 24;
            ringPanel(mesh, 0.0, 0.70, -1.01, -0.95, a, b, 0, center, true);
            ringPanel(mesh, 0.70, 0.90, -0.95, -0.84, a, b, 0,
                    shade(0x2D87B8, 0.5 + lock + 0.13 * Math.sin(i * 0.28), 0) & 0xFFFFFF, true);
            ringPanel(mesh, 0.90, 1.11, -0.84, -0.68, b, a, 0, TITANIUM, false);
        }
    }

    private static void ringPanel(List<Panel> mesh, double inner, double outer, double z1, double z2,
                                  double a, double b, double tilt, int color, boolean emissive) {
        mesh.add(new Panel(polar(inner, a, z1, tilt), polar(outer, a, z2, tilt),
                polar(outer, b, z2, tilt), polar(inner, b, z1, tilt), color, emissive));
    }

    private static Vec3 polar(double radius, double angle, double z, double tilt) {
        return new Vec3(radius * Math.cos(angle), radius * Math.sin(angle), z).xRot((float) tilt);
    }

    private static List<Panel> chassis() {
        var result = new ArrayList<Panel>();
        box(result, -0.94, -0.75, -0.62, 0.94, 0.75, 2.35, CERAMIC);
        box(result, -0.60, -0.54, 2.35, 0.60, 0.54, 3.15, TITANIUM);
        for (int side : new int[]{-1, 1}) {
            box(result, Math.min(side * 0.79, side * 3.2), -0.14, 1.13,
                    Math.max(side * 0.79, side * 3.2), 0.14, 1.5, TITANIUM);
            for (int i = 0; i < 10; i++) {
                double x = side * (3.2 + i * 0.22);
                box(result, x - 0.10, -0.05, 0.76, x + 0.10, 0.05, 2.65,
                        i % 4 == 0 ? TITANIUM : 0x244661);
                box(result, x - 0.092, 0.055, 0.88, x + 0.092, 0.059, 0.92, 0x6185A0);
            }
            for (int i = 0; i < 12; i++) {
                double z = -0.58 + i * 0.25;
                double x = side * 0.98;
                box(result, x - 0.08, -0.65, z, x + 0.08, 0.65, z + 0.225,
                        i % 5 == 0 ? DARK : CERAMIC);
                box(result, x - 0.092, -0.31, z + 0.05, x + 0.092, -0.275, z + 0.10,
                        i % 3 == 0 ? 0xBA8753 : TITANIUM);
            }
        }
        return List.copyOf(result);
    }

    private static void box(List<Panel> mesh, double x, double y, double z, double X, double Y, double Z, int rgb) {
        Vec3 a = new Vec3(x, y, z);
        Vec3 b = new Vec3(X, y, z);
        Vec3 c = new Vec3(X, Y, z);
        Vec3 d = new Vec3(x, Y, z);
        Vec3 e = new Vec3(x, y, Z);
        Vec3 f = new Vec3(X, y, Z);
        Vec3 g = new Vec3(X, Y, Z);
        Vec3 h = new Vec3(x, Y, Z);
        mesh.add(new Panel(d, c, b, a, rgb, false));
        mesh.add(new Panel(f, g, h, e, rgb, false));
        mesh.add(new Panel(e, h, d, a, rgb, false));
        mesh.add(new Panel(c, g, f, b, rgb, false));
        mesh.add(new Panel(h, g, c, d, rgb, false));
        mesh.add(new Panel(b, f, e, a, rgb, false));
    }

    private static List<Star> stars() {
        var random = new Random(4075);
        var result = new ArrayList<Star>(126);
        for (int i = 0; i < 126; i++) {
            result.add(new Star(random.nextDouble(), random.nextDouble(),
                    OrbitalVisuals.color(i % 7 == 0 ? 0xFFE5BC : 0xC1DFFF, 60 + random.nextInt(175))));
        }
        return List.copyOf(result);
    }

    private record Star(double x, double y, int color) {}
    private record Panel(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, boolean emissive) {}
    private record Shot(double start, double end, double yawStart, double yawEnd, double pitchStart, double pitchEnd,
                        double roll, double depthStart, double depthEnd, double xStart, double xEnd) {}
}
