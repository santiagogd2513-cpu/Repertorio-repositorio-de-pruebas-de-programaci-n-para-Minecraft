package modbase.impact;

import modbase.ModBase;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = ModBase.ID)
public final class OrbitalImpact {
    public static final double IMPACT_SECONDS = 167.5;
    public static final double RANGE = 96.0;

    private static final long IMPACT_DELAY = (long) (IMPACT_SECONDS * 1_000_000_000L);
    private static final Map<MinecraftServer, Strike> STRIKES = new HashMap<>();
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            | Block.UPDATE_SUPPRESS_DROPS;

    private OrbitalImpact() {}

    static boolean launch(ServerPlayer player, long id, Vec3 point) {
        ServerLevel level = player.serverLevel();
        MinecraftServer server = level.getServer();
        if (!server.isSingleplayerOwner(player.getGameProfile()) && !player.hasPermissions(2)) {
            return deny(player, "permission");
        }
        if (!player.isAlive() || player.isSpectator()
                || !(player.getMainHandItem().is(ModBase.CONTROLLER.get())
                || player.getOffhandItem().is(ModBase.CONTROLLER.get()))) {
            return deny(player, "invalid");
        }
        if (STRIKES.containsKey(server)) {
            return deny(player, "busy");
        }
        if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)) {
            return deny(player, "invalid");
        }

        Vec3 eye = player.getEyePosition();
        Vec3 offset = point.subtract(eye);
        if (offset.lengthSqr() > RANGE * RANGE || offset.lengthSqr() < 0.001) {
            return deny(player, "invalid");
        }
        Vec3 end = point.add(offset.normalize().scale(0.08));
        if (!targetChunksLoaded(level, eye, end)) {
            return deny(player, "invalid");
        }
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceToSqr(point) > 0.16
                || !level.getWorldBorder().isWithinBounds(hit.getBlockPos())) {
            return deny(player, "invalid");
        }

        STRIKES.put(server, new Strike(level, player.getUUID(), id, hit.getBlockPos(),
                System.nanoTime() + IMPACT_DELAY));
        return true;
    }

    static void cancel(ServerPlayer player, long id) {
        MinecraftServer server = player.serverLevel().getServer();
        Strike strike = STRIKES.get(server);
        if (strike != null && strike.crater == null && strike.id == id && strike.source.equals(player.getUUID())) {
            STRIKES.remove(server);
        }
    }

    private static boolean deny(ServerPlayer player, String reason) {
        player.displayClientMessage(Component.translatable("hud.modbase.impact." + reason), true);
        return false;
    }

    private static boolean targetChunksLoaded(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to)));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = from.lerp(to, i / (double) steps);
            for (int x = -1; x <= 1; x += 2) {
                for (int z = -1; z <= 1; z += 2) {
                    if (!level.hasChunkAt(BlockPos.containing(point.x + x * 0.5, point.y, point.z + z * 0.5))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        Strike strike = STRIKES.get(server);
        if (strike != null && !strike.advance(server)) {
            STRIKES.remove(server);
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        STRIKES.remove(event.getServer());
    }

    private static final class Strike {
        private final ServerLevel level;
        private final UUID source;
        private final long id;
        private final BlockPos center;
        private final long due;
        private Crater crater;

        Strike(ServerLevel level, UUID source, long id, BlockPos center, long due) {
            this.level = level;
            this.source = source;
            this.id = id;
            this.center = center;
            this.due = due;
        }

        boolean advance(MinecraftServer server) {
            if (crater == null) {
                ServerPlayer player = server.getPlayerList().getPlayer(source);
                if (player == null || player.serverLevel() != level || !player.isAlive() || player.isSpectator()
                        || (!server.isSingleplayerOwner(player.getGameProfile()) && !player.hasPermissions(2))) {
                    return false;
                }
                if (System.nanoTime() - due < 0) {
                    return true;
                }
                if (!level.hasChunkAt(center) || !level.getWorldBorder().isWithinBounds(center)) {
                    return deny(player, "invalid");
                }
                crater = new Crater(level, center);
            }
            return crater.advance();
        }
    }

    private static final class Crater {
        private static final int BLOCKS_PER_TICK = 1_200;
        private static final long NANOS_PER_TICK = 5_000_000L;
        private final ServerLevel level;
        private final ArrayDeque<Column> columns;
        private final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();

        Crater(ServerLevel level, BlockPos center) {
            this.level = level;
            var starts = new ArrayList<Column>();
            int minimum = level.getMinBuildHeight();
            int cap = Math.min(level.getMaxBuildHeight() - 1, center.getY() + 54);
            for (int x = -CraterShape.RIM; x <= CraterShape.RIM; x++) {
                for (int z = -CraterShape.RIM; z <= CraterShape.RIM; z++) {
                    int floor = CraterShape.floor(x, z, center.getY(), minimum);
                    if (floor <= cap) {
                        starts.add(new Column(center.getX() + x, center.getZ() + z, floor, cap, x * x + z * z));
                    }
                }
            }
            starts.sort(Comparator.comparingInt(column -> column.distance));
            columns = new ArrayDeque<>(starts);
        }

        boolean advance() {
            long start = System.nanoTime();
            int remaining = BLOCKS_PER_TICK;
            while (!columns.isEmpty() && remaining > 0 && System.nanoTime() - start < NANOS_PER_TICK) {
                Column column = columns.removeFirst();
                position.set(column.x, column.y, column.z);
                var chunk = level.getChunkSource().getChunkNow(column.x >> 4, column.z >> 4);
                int examined = 1;
                if (chunk != null && level.getWorldBorder().isWithinBounds(position)) {
                    column.y = Math.min(column.y, chunk.getHeight(Heightmap.Types.WORLD_SURFACE,
                            column.x & 15, column.z & 15));
                    examined = 0;
                    while (column.y >= column.floor && examined < Math.min(6, remaining)) {
                        position.setY(column.y--);
                        var state = chunk.getBlockState(position);
                        if (!state.isAir()) {
                            if (state.hasBlockEntity()) {
                                level.removeBlockEntity(position);
                            }
                            level.setBlock(position, Blocks.AIR.defaultBlockState(), UPDATE_FLAGS);
                        }
                        examined++;
                    }
                    if (column.y >= column.floor) {
                        columns.addLast(column);
                    }
                }
                remaining -= Math.max(1, examined);
            }
            return !columns.isEmpty();
        }
    }

    private static final class Column {
        final int x;
        final int z;
        final int floor;
        final int distance;
        int y;

        Column(int x, int z, int floor, int y, int distance) {
            this.x = x;
            this.z = z;
            this.floor = floor;
            this.y = y;
            this.distance = distance;
        }
    }
}
