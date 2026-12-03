package modbase.client;

import modbase.ModBase;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ModBase.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OrbitalClient {
    private static final Minecraft MC = Minecraft.getInstance();
    private static final ResourceLocation SCORE = new ResourceLocation(ModBase.ID, "orbital_dawn");
    private static final double RANGE = 96.0;
    static final double ORBIT_START = 0.65;
    static final double DESCENT = 120.0;
    static final double ORBIT_END = 165.0;
    static final double IMPACT = 167.5;
    static final double RETURN = 176.0;
    static final double END = 180.0;

    private static BlockHitResult aim;
    private static Sequence active;

    private OrbitalClient() {}

    @SubscribeEvent
    public static void use(InputEvent.InteractionKeyMappingTriggered event) {
        if (active != null) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if (!event.isUseItem() || MC.player == null
                || !MC.player.getItemInHand(event.getHand()).is(ModBase.CONTROLLER.get())) {
            return;
        }

        event.setSwingHand(false);
        event.setCanceled(true);
        BlockHitResult hit = findAim();
        if (hit != null) {
            active = new Sequence(hit);
            active.begin();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        if (active != null) {
            if (MC.player != active.owner || MC.level != active.level || !active.owner.isAlive()
                    || active.seconds() >= END) {
                stop();
                return;
            }
            active.moveCamera(active.seconds());
        } else {
            aim = holdingController() && MC.screen == null ? findAim() : null;
        }
    }

    @SubscribeEvent
    public static void movement(MovementInputUpdateEvent event) {
        if (active != null && event.getEntity() == active.owner) {
            var input = event.getInput();
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.jumping = false;
            input.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void screen(ScreenEvent.Opening event) {
        if (active != null) {
            boolean skip = event.getNewScreen() instanceof PauseScreen;
            stop();
            if (skip) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void sound(PlaySoundEvent event) {
        if (active != null && !SCORE.equals(event.getOriginalSound().getLocation())) {
            event.setSound(null);
        }
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        if (active != null && (!controllerPressed() || !event.getItemStack().is(ModBase.CONTROLLER.get()))) {
            event.setCanceled(true);
        }
    }

    static boolean controllerPressed() {
        return active != null && active.seconds() < 0.44;
    }

    @SubscribeEvent
    public static void vanillaOverlay(RenderGuiOverlayEvent.Pre event) {
        if (active != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post event) {
        var gui = event.getGuiGraphics();
        if (active == null) {
            if (holdingController() && MC.screen == null && !MC.options.hideGui) {
                String key = aim == null ? "hud.modbase.aim" : "hud.modbase.lock";
                gui.drawCenteredString(MC.font, Component.translatable(key), gui.guiWidth() / 2,
                        gui.guiHeight() / 2 + 13, aim == null ? 0xBFC9CC : 0xFF665E);
            }
            return;
        }
        OrbitalVisuals.drawOverlay(gui, active.seconds());
    }

    @SubscribeEvent
    public static void stage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (active != null) {
            OrbitalVisuals.drawWorld(event, active.hit, active.seconds());
        } else if (aim != null && MC.screen == null && holdingController()) {
            OrbitalVisuals.drawWorld(event, aim, -1);
        }
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov event) {
        if (active != null) {
            double seconds = active.seconds();
            event.setFOV(Mth.lerp(smooth((seconds - RETURN) / (END - RETURN)), 64, event.getFOV()));
        }
    }

    private static boolean holdingController() {
        return MC.player != null && (MC.player.getMainHandItem().is(ModBase.CONTROLLER.get())
                || MC.player.getOffhandItem().is(ModBase.CONTROLLER.get()));
    }

    private static BlockHitResult findAim() {
        if (MC.player == null || MC.level == null || MC.player.isSpectator()) {
            return null;
        }
        Vec3 eye = MC.player.getEyePosition();
        Vec3 end = eye.add(MC.player.getViewVector(1).scale(RANGE));
        BlockHitResult hit = MC.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, MC.player));
        return hit.getType() == HitResult.Type.BLOCK && MC.level.hasChunkAt(hit.getBlockPos()) ? hit : null;
    }

    private static void stop() {
        Sequence previous = active;
        active = null;
        aim = null;
        if (MC.getCameraEntity() == previous.camera) {
            MC.setCameraEntity(MC.player == previous.owner ? previous.previousCamera : MC.player);
        }
        MC.options.setCameraType(previous.previousType);
        MC.options.hideGui = previous.hudWasHidden;
        MC.getSoundManager().stop(previous.sound);
    }

    static double smooth(double value) {
        double x = Mth.clamp(value, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static final class Sequence {
        final net.minecraft.client.player.LocalPlayer owner = MC.player;
        final net.minecraft.client.multiplayer.ClientLevel level = MC.level;
        final Entity previousCamera = MC.getCameraEntity();
        final CameraType previousType = MC.options.getCameraType();
        final boolean hudWasHidden = MC.options.hideGui;
        final SimpleSoundInstance sound = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(SCORE), 1f, 1f);
        final BlockHitResult hit;
        final ArmorStand camera;
        final Vec3 launchEye;
        final Vec3 target;
        final Vec3 approach;
        final Vec3 cross;
        final long started = System.nanoTime();
        private int currentShot = -1;
        private Vec3 lastGroundPosition;

        Sequence(BlockHitResult hit) {
            this.hit = hit;
            launchEye = owner.getEyePosition();
            target = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25));
            Vec3 horizontal = new Vec3(launchEye.x - target.x, 0, launchEye.z - target.z).normalize();
            approach = horizontal.lengthSqr() > 0.01 ? horizontal : new Vec3(0, 0, 1);
            cross = new Vec3(-approach.z, 0, approach.x);
            camera = new ArmorStand(level, launchEye.x, launchEye.y, launchEye.z);
        }

        void begin() {
            moveCamera(0);
            MC.options.hideGui = false;
            MC.options.setCameraType(CameraType.FIRST_PERSON);
            MC.setCameraEntity(camera);
            MC.getSoundManager().stop();
            MC.getSoundManager().play(sound);
        }

        double seconds() {
            return (System.nanoTime() - started) / 1_000_000_000.0;
        }

        void moveCamera(double time) {
            Vec3 position;
            Vec3 focus;
            int shot;
            if (time < ORBIT_START) {
                shot = 0;
                position = launchEye;
                focus = target;
            } else if (time < ORBIT_END - 2.0) {
                return;
            } else if (time < RETURN) {
                // Set up the ground view while the descent scene still covers the world.
                shot = 1;
                double t = smooth((time - ORBIT_END) / (RETURN - ORBIT_END));
                focus = target;
                Vec3 desired = target.add(approach.scale(Mth.lerp(t, 12, 5)))
                        .add(cross.scale(Mth.lerp(t, 6, -4))).add(0, Mth.lerp(t, 5, 2.1), 0);
                position = visibleGroundPosition(desired);
                lastGroundPosition = position;
            } else {
                shot = 2;
                double t = smooth((time - RETURN) / (END - RETURN));
                Vec3 eye = owner.getEyePosition();
                Vec3 start = lastGroundPosition == null ? eye : lastGroundPosition;
                focus = target.lerp(eye.add(owner.getLookAngle().scale(24)), t);
                position = safePosition(eye, eye.lerp(start, 1 - t));
            }
            float yaw = (float) Math.toDegrees(Math.atan2(focus.z - position.z, focus.x - position.x)) - 90;
            yaw = camera.getYRot() + Mth.wrapDegrees(yaw - camera.getYRot());
            float pitch = (float) -Math.toDegrees(Math.atan2(focus.y - position.y,
                    Math.hypot(focus.x - position.x, focus.z - position.z)));
            boolean cut = shot != currentShot;
            camera.xo = cut ? position.x : camera.getX();
            camera.yo = cut ? position.y - camera.getEyeHeight() : camera.getY();
            camera.zo = cut ? position.z : camera.getZ();
            camera.yRotO = cut ? yaw : camera.getYRot();
            camera.xRotO = cut ? pitch : camera.getXRot();
            camera.setPos(position.x, position.y - camera.getEyeHeight(), position.z);
            camera.setYRot(yaw);
            camera.setXRot(pitch);
            currentShot = shot;
        }

        private Vec3 visibleGroundPosition(Vec3 desired) {
            Vec3 eye = owner.getEyePosition();
            if (!level.hasChunkAt(hit.getBlockPos())) {
                return eye;
            }
            Vec3 direction = desired.subtract(target);
            for (double scale : new double[]{1.0, 0.72, 0.48, 0.30}) {
                Vec3 position = safePosition(target, target.add(direction.scale(scale)));
                if (position.distanceToSqr(target) > 1.0 && loadedLine(target, position)) {
                    return position;
                }
            }
            return eye;
        }

        private boolean loadedLine(Vec3 start, Vec3 end) {
            int steps = Math.max(1, Mth.ceil(start.distanceTo(end) * 2));
            for (int i = 0; i <= steps; i++) {
                if (!level.hasChunkAt(BlockPos.containing(start.lerp(end, i / (double) steps)))) {
                    return false;
                }
            }
            return true;
        }

        private Vec3 safePosition(Vec3 anchor, Vec3 desired) {
            if (!loadedLine(anchor, desired)) {
                return anchor;
            }
            BlockHitResult obstacle = level.clip(new ClipContext(anchor, desired, ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, owner));
            if (obstacle.getType() != HitResult.Type.BLOCK) {
                return desired;
            }
            return obstacle.getLocation().subtract(desired.subtract(anchor).normalize().scale(0.35));
        }
    }
}
