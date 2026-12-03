package modbase.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

final class OrbitalVisuals {
    private static final int SIDES = 48;
    private static final double TURN = 2 * Math.PI;

    private OrbitalVisuals() {}

    static void drawWorld(RenderLevelStageEvent event, BlockHitResult hit, double seconds) {
        if (seconds >= OrbitalClient.ORBIT_START && seconds < OrbitalClient.ORBIT_END) {
            return;
        }
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        Vec3 tangent = (Math.abs(normal.y) > 0.8 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0))
                .cross(normal);
        Vec3 bitangent = normal.cross(tangent);
        Vec3 origin = hit.getLocation().add(normal.scale(0.012)).subtract(event.getCamera().getPosition());
        Matrix4f matrix = event.getPoseStack().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        if (seconds < OrbitalClient.IMPACT) {
            ring(buffer, matrix, origin, tangent, bitangent, 0.19, 0.24, 0xF4FF3E37, 0);
            ring(buffer, matrix, origin, tangent, bitangent, 0.0, 0.046, 0xFFFF8879, 0);
            int glow = seconds < 0 ? 0x24FF260D : 0x40FF260D;
            ring(buffer, matrix, origin, tangent, bitangent, 0.06, 0.19, glow, 0);
            if (seconds >= OrbitalClient.ORBIT_END) {
                entry(buffer, matrix, origin, OrbitalClient.IMPACT - seconds);
            }
        } else {
            impact(buffer, matrix, origin, seconds - OrbitalClient.IMPACT);
        }

        var rendered = buffer.endOrDiscardIfEmpty();
        if (rendered != null) {
            BufferUploader.drawWithShader(rendered);
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void entry(BufferBuilder buffer, Matrix4f matrix, Vec3 target, double remaining) {
        double height = 72 * Math.pow(remaining / (OrbitalClient.IMPACT - OrbitalClient.ORBIT_END), 1.32);
        Vec3 offset = new Vec3(height * -0.24, height, height * 0.12);
        Vec3 nose = target.add(offset);
        Vec3 tail = nose.add(-6, 26, 3);
        cylinder(buffer, matrix, nose, tail, 2.9, color(0xFF5D17, 45));
        cylinder(buffer, matrix, nose, tail, 1.46, color(0xFF931D, 102));
        cylinder(buffer, matrix, nose, tail, 0.57, color(0xFDE2A5, 184));
        globe(buffer, matrix, nose.add(0, 0.82, 0), 1.09, 1.7, color(0x443643, 242));
        globe(buffer, matrix, nose, 0.83, 1.26, color(0xFFF1C2, 235));
    }

    private static void impact(BufferBuilder buffer, Matrix4f matrix, Vec3 origin, double age) {
        Vec3 x = new Vec3(1, 0, 0);
        Vec3 z = new Vec3(0, 0, 1);
        if (age < 2.2) {
            double radius = 2.0 + 13 * OrbitalClient.smooth(age / 1.6);
            double opacity = 1 - OrbitalClient.smooth(age / 2.2);
            globe(buffer, matrix, origin.add(0, 1 + 7 * age, 0), radius, radius * .74,
                    color(0xFF5812, 112 * opacity));
            globe(buffer, matrix, origin.add(0, 2 + 5 * age, 0), radius * .69, radius * .50,
                    color(0xFFAA32, 160 * opacity));
            globe(buffer, matrix, origin.add(0, 2 + 3 * age, 0), radius * .36, radius * .37,
                    color(0xFFF0BD, 237 * opacity));
        }
        if (age < 5.4) {
            double radius = 2.4 + 49 * (1 - Math.exp(-age * .68));
            double opacity = 1 - age / 5.4;
            ring(buffer, matrix, origin.add(0, .9 + age * .16, 0), x, z,
                    radius - .68, radius + .62, color(0xD39868, 120 * opacity), .54);
        }
        if (age < 10.4) {
            debris(buffer, matrix, origin, x, z, age);
        }
    }

    private static void debris(BufferBuilder buffer, Matrix4f matrix, Vec3 origin, Vec3 x, Vec3 z, double age) {
        for (int i = 0; i < 50; i++) {
            double elapsed = age - (i % 10) * .09;
            if (elapsed <= 0) {
                continue;
            }
            double angle = i * 2.39996;
            double speed = 2.2 + (i % 9) * .54;
            double distance = speed * elapsed;
            double height = elapsed * (4.5 + (i % 7) * 1.15) - elapsed * elapsed * 1.05;
            if (height > -6 && elapsed < 6) {
                Vec3 point = origin.add(Math.cos(angle) * distance, height + .8, Math.sin(angle) * distance);
                Vec3 a = x.scale(.21 + i % 3 * .08);
                Vec3 b = z.scale(.23 + i % 4 * .08);
                int ember = color(i % 4 == 0 ? 0xFBE09C : 0xCC6740, 212 * (1 - elapsed / 6));
                quad(buffer, matrix, point.subtract(a), point.add(0, .23, 0), point.add(a), point.add(0, -.4, 0), ember);
                quad(buffer, matrix, point.subtract(b), point.add(0, .23, 0), point.add(b), point.add(0, -.4, 0), ember);
            }
        }
        double haze = OrbitalClient.smooth(age / .95) * (1 - OrbitalClient.smooth(age / 10.4));
        for (int i = 0; i < 10; i++) {
            double angle = i * TURN / 10;
            double spread = 4 + age * (1.1 + (i % 3) * .42);
            Vec3 cloud = origin.add(Math.cos(angle) * spread * .8, 2 + age * (1.25 + i % 3 * .3),
                    Math.sin(angle) * spread * .8);
            globe(buffer, matrix, cloud, 2.6 + age * .52, 1.6 + age * .48,
                    color(i % 3 == 0 ? 0x594444 : 0x806652, 23 * haze));
        }
    }

    private static void globe(BufferBuilder buffer, Matrix4f matrix, Vec3 center, double radius,
                              double height, int rgba) {
        for (int tier = 0; tier < 5; tier++) {
            double a = Math.PI * tier / 5;
            double b = Math.PI * (tier + 1) / 5;
            for (int i = 0; i < 12; i++) {
                double first = TURN * i / 12;
                double next = TURN * (i + 1) / 12;
                quad(buffer, matrix, sphere(center, radius, height, a, first),
                        sphere(center, radius, height, b, first),
                        sphere(center, radius, height, b, next),
                        sphere(center, radius, height, a, next), rgba);
            }
        }
    }

    private static Vec3 sphere(Vec3 center, double radius, double height, double latitude, double angle) {
        double band = radius * Math.sin(latitude);
        return center.add(band * Math.cos(angle), height * Math.cos(latitude), band * Math.sin(angle));
    }

    private static void cylinder(BufferBuilder buffer, Matrix4f matrix, Vec3 bottom, Vec3 top,
                                 double radius, int rgba) {
        for (int i = 0; i < 16; i++) {
            double a = TURN * i / 16;
            double b = TURN * (i + 1) / 16;
            Vec3 first = new Vec3(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            Vec3 second = new Vec3(Math.cos(b) * radius, 0, Math.sin(b) * radius);
            quad(buffer, matrix, bottom.add(first), bottom.add(second),
                    top.add(second.scale(0.57)), top.add(first.scale(0.57)), rgba);
        }
    }

    private static void ring(BufferBuilder buffer, Matrix4f matrix, Vec3 center, Vec3 x, Vec3 y,
                             double inner, double outer, int rgba, double roughness) {
        for (int i = 0; i < SIDES; i++) {
            double a = i * TURN / SIDES;
            double b = (i + 1) * TURN / SIDES;
            Vec3 first = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            Vec3 second = x.scale(Math.cos(b)).add(y.scale(Math.sin(b)));
            double ra = roughness * (Math.sin(a * 9) + 0.4 * Math.sin(a * 19));
            double rb = roughness * (Math.sin(b * 9) + 0.4 * Math.sin(b * 19));
            quad(buffer, matrix, center.add(first.scale(inner + ra)), center.add(first.scale(outer + ra)),
                    center.add(second.scale(outer + rb)), center.add(second.scale(inner + rb)), rgba);
        }
    }

    private static void quad(BufferBuilder buffer, Matrix4f matrix, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgba) {
        vertex(buffer, matrix, a, rgba);
        vertex(buffer, matrix, b, rgba);
        vertex(buffer, matrix, c, rgba);
        vertex(buffer, matrix, d, rgba);
    }

    static void vertex(BufferBuilder buffer, Matrix4f matrix, Vec3 point, int rgba) {
        buffer.vertex(matrix, (float) point.x, (float) point.y, (float) point.z)
                .color(rgba >> 16 & 255, rgba >> 8 & 255, rgba & 255, rgba >>> 24).endVertex();
    }

    static int color(int rgb, double alpha) {
        return Mth.clamp((int) alpha, 0, 255) << 24 | rgb;
    }

    static void drawOverlay(GuiGraphics gui, double seconds) {
        int width = gui.guiWidth();
        int height = gui.guiHeight();
        if (seconds >= OrbitalClient.ORBIT_START && seconds < OrbitalClient.ORBIT_END) {
            OrbitScene.render(gui, seconds);
        }
        double elapsed = seconds - OrbitalClient.IMPACT;
        if (elapsed >= 0 && elapsed < 2.3) {
            int veil = color(0xFFDDB2, 115 * Math.exp(-elapsed * 5.4));
            gui.fill(0, 0, width, height, veil);
        }
        double transition = Math.max(fadeAt(seconds, OrbitalClient.ORBIT_START), fadeAt(seconds, OrbitalClient.ORBIT_END));
        if (transition > 0) {
            gui.fill(0, 0, width, height, color(0x02040A, 255 * transition));
        }
        double bars = OrbitalClient.smooth(seconds / 0.45) * OrbitalClient.smooth((OrbitalClient.END - seconds) / 1.3);
        int bar = (int) (height * 0.12 * bars);
        gui.fill(0, 0, width, bar, 0xFF020307);
        gui.fill(0, height - bar, width, height, 0xFF020307);
        if (bar > 12 && seconds < OrbitalClient.END - 1.5) {
            var font = Minecraft.getInstance().font;
            gui.drawString(font, Component.translatable("hud.modbase.title"), 10, height - bar + 5, 0xA8BCC8, false);
            var skip = Component.translatable("hud.modbase.abort");
            gui.drawString(font, skip, width - font.width(skip) - 10, height - bar + 5, 0x647682, false);
        }
    }

    private static double fadeAt(double seconds, double time) {
        return 1 - OrbitalClient.smooth(Math.abs(seconds - time) / 0.28);
    }
}
