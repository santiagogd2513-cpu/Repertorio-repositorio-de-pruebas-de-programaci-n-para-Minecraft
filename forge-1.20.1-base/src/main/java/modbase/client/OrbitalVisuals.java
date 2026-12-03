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
        } else {
            impact(buffer, matrix, origin, normal, tangent, bitangent, seconds - OrbitalClient.IMPACT);
        }

        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void impact(BufferBuilder buffer, Matrix4f matrix, Vec3 origin, Vec3 normal,
                               Vec3 tangent, Vec3 bitangent, double age) {
        double beam = 1 - OrbitalClient.smooth(age / 3.4);
        if (beam > 0) {
            Vec3 bottom = origin.add(normal.scale(0.015));
            Vec3 top = bottom.add(0.65, 72, -0.45);
            cylinder(buffer, matrix, bottom, top, 0.64 * beam, color(0x38A8FF, 81 * beam));
            cylinder(buffer, matrix, bottom, top, 0.24 * beam, color(0x83DEFF, 155 * beam));
            cylinder(buffer, matrix, bottom, top, 0.075 * beam, color(0xEAFDFF, 237 * beam));
        }

        double cooling = Math.exp(-age * 0.34);
        int heat = color(age < 0.7 ? 0xE8F8ED : 0xF9A355, 204 * cooling);
        Vec3 raised = origin.add(normal.scale(0.004));
        ring(buffer, matrix, raised, tangent, bitangent, 0.30, 0.65, heat, 0.08);
        ring(buffer, matrix, origin, tangent, bitangent, 0.69, 0.83, color(0xCC7342, 115 * cooling), 0.09);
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
        if (elapsed >= 0 && elapsed < 3.4) {
            int veil = color(0xA9DEFF, 26 * (1 - OrbitalClient.smooth(elapsed / 3.4)));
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
