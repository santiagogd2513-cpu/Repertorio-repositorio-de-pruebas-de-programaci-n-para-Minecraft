package modbase.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import modbase.ModBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

final class OrbitScene {
    private static final ResourceLocation PLANET = new ResourceLocation(ModBase.ID, "textures/gui/planet.png");
    private static final Vec3 SUN = new Vec3(-0.72, 0.71, -0.48).normalize();
    private static final int CERAMIC = 0xA2A9B2;
    private static final int TITANIUM = 0x606D7E;
    private static final int DARK = 0x2A354B;
    private static final int LIGHT = 0x79DCFF;
    private static final List<Panel> CHASSIS = chassis();
    private static final List<Star> STARS = stars();

    private OrbitScene() {}

    static void render(GuiGraphics gui, double time) {
        int width = gui.guiWidth();
        int height = gui.guiHeight();
        double reveal = OrbitalClient.smooth(time / 5.5);
        gui.fillGradient(0, 0, width, height, 0xFF020309, 0xFF101829);
        for (Star star : STARS) {
            int x = (int) (star.x * width);
            int y = (int) (star.y * height);
            gui.fill(x, y, x + 1, y + 1, star.color);
        }

        int diameter = (int) (height * (1.50 - 0.29 * reveal));
        int px = (int) (width * (0.28 + reveal * 0.25)) - diameter / 2;
        int py = (int) (height * (0.94 + 0.12 * reveal)) - diameter / 2;
        RenderSystem.enableBlend();
        gui.blit(PLANET, px, py, diameter, diameter, 0, 0, 448, 448, 448, 448);
        gui.flush();

        double lock = OrbitalClient.smooth((time - 5) / 5.2);
        var mesh = new ArrayList<>(CHASSIS);
        for (int ring = 0; ring < 3; ring++) {
            double phase = ring * 1.79 + time * (0.50 - ring * 0.16);
            addRing(mesh, 2.38 + ring * 0.36, ring * 0.72 - 0.88, phase * (1 - lock),
                    Math.sin(phase) * (1 - lock) * 0.78, lock);
        }
        addLens(mesh, lock);
        drawShip(gui, mesh, time, reveal);
    }

    private static void drawShip(GuiGraphics gui, List<Panel> mesh, double time, double reveal) {
        double yaw = -0.68 + reveal * 1.25 + Math.sin(time * 0.3) * 0.14;
        double pitch = 0.34 - 0.47 * reveal;
        double roll = -0.29 + 0.43 * reveal;
        double depth = 5.0 + 8.8 * reveal;
        double centerX = gui.guiWidth() * (0.37 + reveal * 0.12);
        double centerY = gui.guiHeight() * (0.58 - reveal * 0.15);
        double lens = gui.guiHeight() * 1.15;
        var projections = new ArrayList<Projected>(mesh.size());
        for (Panel panel : mesh) {
            Vec3 a = move(panel.a, yaw, pitch, roll, depth);
            Vec3 b = move(panel.b, yaw, pitch, roll, depth);
            Vec3 c = move(panel.c, yaw, pitch, roll, depth);
            Vec3 d = move(panel.d, yaw, pitch, roll, depth);
            if (Math.min(Math.min(a.z, b.z), Math.min(c.z, d.z)) < 0.27) {
                continue;
            }
            Vec3 normal = b.subtract(a).cross(c.subtract(a)).normalize();
            double light = Math.abs(normal.dot(SUN));
            double rim = Math.pow(1 - Math.abs(normal.z), 2) * 0.19;
            int rgba = panel.emissive ? (0xFF000000 | panel.color)
                    : shade(panel.color, 0.31 + light * 0.72 + rim, light);
            projections.add(new Projected(project(a, centerX, centerY, lens), project(b, centerX, centerY, lens),
                    project(c, centerX, centerY, lens), project(d, centerX, centerY, lens),
                    (a.z + b.z + c.z + d.z) * 0.25, rgba));
        }
        projections.sort(Comparator.comparingDouble(Projected::distance).reversed());
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var matrix = gui.pose().last().pose();
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Projected face : projections) {
            OrbitalVisuals.vertex(buffer, matrix, face.a, face.color);
            OrbitalVisuals.vertex(buffer, matrix, face.b, face.color);
            OrbitalVisuals.vertex(buffer, matrix, face.c, face.color);
            OrbitalVisuals.vertex(buffer, matrix, face.d, face.color);
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static Vec3 move(Vec3 v, double yaw, double pitch, double roll, double depth) {
        return v.yRot((float) yaw).xRot((float) pitch).zRot((float) roll).add(0, 0, depth);
    }

    private static Vec3 project(Vec3 point, double centerX, double centerY, double lens) {
        double scale = lens / point.z;
        return new Vec3(centerX + point.x * scale, centerY - point.y * scale, 0);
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
            ringPanel(mesh, inner, outer, front, front, a, b, tilt, material, false);
            ringPanel(mesh, inner, outer, back, back, a, b, tilt, TITANIUM, false);
            ringPanel(mesh, outer, outer, front, back, a, b, tilt, DARK, false);
            ringPanel(mesh, inner, inner, front, back, a, b, tilt, TITANIUM, false);
            if (s % 4 < 2) {
                int blue = lock > 0.8 ? LIGHT : 0x357997;
                ringPanel(mesh, inner + 0.035, inner + 0.064, front - 0.004, front - 0.004,
                        a + 0.014, b - 0.014, tilt, blue, true);
            }
        }
    }

    private static void addLens(List<Panel> mesh, double lock) {
        int center = shade(0x72DAFF, 0.36 + 1.02 * lock, 0.02) & 0xFFFFFF;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            double b = (i + 1) * Math.PI / 24;
            ringPanel(mesh, 0.0, 0.70, -1.01, -0.95, a, b, 0, center, true);
            ringPanel(mesh, 0.70, 0.90, -0.95, -0.84, a, b, 0,
                    shade(0x2D87B8, 0.5 + lock + 0.13 * Math.sin(i * 0.28), 0) & 0xFFFFFF, true);
            ringPanel(mesh, 0.90, 1.11, -0.84, -0.68, a, b, 0, TITANIUM, false);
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
        mesh.add(new Panel(a, b, c, d, rgb, false));
        mesh.add(new Panel(e, h, g, f, rgb, false));
        mesh.add(new Panel(a, d, h, e, rgb, false));
        mesh.add(new Panel(b, f, g, c, rgb, false));
        mesh.add(new Panel(d, c, g, h, rgb, false));
        mesh.add(new Panel(a, e, f, b, rgb, false));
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
    private record Projected(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double distance, int color) {}
}
