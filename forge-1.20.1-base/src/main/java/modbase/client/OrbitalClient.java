package modbase.client;

import modbase.ModBase;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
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
    static final double ORBIT_START = 5.0;
    static final double ORBIT_END = 17.0;
    static final double IMPACT = 22.0;
    static final double END = 30.0;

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
            event.setFOV(Mth.lerp(smooth((seconds - 27) / 3), seconds < 5 ? 62 : 67, event.getFOV()));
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
                double t = smooth(time / ORBIT_START);
                position = launchEye.add(cross.scale(5 * t)).add(0, 7 * t, 0)
                        .subtract(approach.scale(5 * t));
                focus = target.add(0, 2 * t, 0);
                position = safePosition(launchEye, position);
            } else if (time < ORBIT_END) {
                return;
            } else if (time < 24) {
                shot = 1;
                double t = smooth((time - 17) / 7);
                focus = target.add(0, Mth.lerp(t, 13, 2), 0);
                position = safePosition(target.add(0, 1.8, 0),
                        target.add(approach.scale(16 - 4 * t)).add(cross.scale(6 - 10 * t))
                                .add(0, 5 + 5 * t, 0));
            } else {
                shot = 2;
                double t = smooth((time - 24) / 3);
                double back = smooth((time - 27) / 3);
                Vec3 eye = owner.getEyePosition();
                focus = target.lerp(eye.add(owner.getLookAngle().scale(24)), back);
                Vec3 near = target.add(approach.scale(7 - 3 * t)).add(cross.scale(-4 + 7 * t))
                        .add(0, 3.5 - 1.7 * t, 0);
                position = safePosition(target.add(0, 1.4, 0), near).lerp(eye, back);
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

        private Vec3 safePosition(Vec3 anchor, Vec3 desired) {
            BlockHitResult obstacle = level.clip(new ClipContext(anchor, desired, ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, owner));
            if (obstacle.getType() != HitResult.Type.BLOCK) {
                return desired;
            }
            return obstacle.getLocation().subtract(desired.subtract(anchor).normalize().scale(0.35));
        }
    }
}
