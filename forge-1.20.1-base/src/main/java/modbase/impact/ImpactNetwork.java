package modbase.impact;

import modbase.ModBase;
import modbase.client.OrbitalClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

public final class ImpactNetwork {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ModBase.ID, "impact"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private ImpactNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(0, Launch.class, Launch::encode, Launch::decode, Launch::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Cancel.class, Cancel::encode, Cancel::decode, Cancel::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(2, Reply.class, Reply::encode, Reply::decode, Reply::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void launch(long id, Vec3 point) {
        CHANNEL.sendToServer(new Launch(id, point));
    }

    public static void cancel(long id) {
        CHANNEL.sendToServer(new Cancel(id));
    }

    private record Launch(long id, Vec3 point) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeLong(id).writeDouble(point.x).writeDouble(point.y).writeDouble(point.z);
        }

        static Launch decode(FriendlyByteBuf buffer) {
            return new Launch(buffer.readLong(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
        }

        static void handle(Launch message, Supplier<NetworkEvent.Context> supplied) {
            var context = supplied.get();
            context.enqueueWork(() -> {
                var player = context.getSender();
                if (player != null) {
                    boolean accepted = OrbitalImpact.launch(player, message.id, message.point);
                    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Reply(message.id, accepted));
                }
            });
            context.setPacketHandled(true);
        }
    }

    private record Cancel(long id) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeLong(id);
        }

        static Cancel decode(FriendlyByteBuf buffer) {
            return new Cancel(buffer.readLong());
        }

        static void handle(Cancel message, Supplier<NetworkEvent.Context> supplied) {
            var context = supplied.get();
            context.enqueueWork(() -> {
                var player = context.getSender();
                if (player != null) {
                    OrbitalImpact.cancel(player, message.id);
                }
            });
            context.setPacketHandled(true);
        }
    }

    private record Reply(long id, boolean accepted) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeLong(id).writeBoolean(accepted);
        }

        static Reply decode(FriendlyByteBuf buffer) {
            return new Reply(buffer.readLong(), buffer.readBoolean());
        }

        static void handle(Reply message, Supplier<NetworkEvent.Context> supplied) {
            var context = supplied.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> OrbitalClient.confirmLaunch(message.id, message.accepted)));
            context.setPacketHandled(true);
        }
    }
}
