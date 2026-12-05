package io.github.atox07.herobrineai;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.WorldServer;

public final class Packets {
    public static final int CATALOG = 1;
    public static final int SKIN = 2;
    public static final int ALTAR_LIGHTNING = 3;
    public static final int MAX_PAYLOAD = 24000;

    public static final class SkinRequest implements IMessage {
        private String hash = "";

        public SkinRequest() {}
        public SkinRequest(String hash) { this.hash = hash; }

        @Override public void toBytes(ByteBuf out) { out.writeBytes(hash.getBytes(StandardCharsets.US_ASCII)); }
        @Override public void fromBytes(ByteBuf in) {
            if (in.readableBytes() == 64) hash = in.toString(in.readerIndex(), 64, StandardCharsets.US_ASCII);
        }
    }

    public static final class SkinRequestHandler implements IMessageHandler<SkinRequest, Reply> {
        @Override public Reply onMessage(SkinRequest message, MessageContext context) {
            byte[] skin = Fileset.skinByHash(message.hash);
            return skin == null ? null : new Reply(SKIN, message.hash, skin);
        }
    }

    public static final class Reply implements IMessage {
        public int kind;
        public String key = "";
        public byte[] payload = new byte[0];

        public Reply() {}
        public Reply(int kind, String key, byte[] payload) {
            this.kind = kind;
            this.key = key;
            this.payload = payload;
        }

        @Override public void toBytes(ByteBuf out) {
            byte[] name = key.getBytes(StandardCharsets.US_ASCII);
            out.writeByte(kind).writeByte(name.length).writeBytes(name).writeBytes(payload);
        }

        @Override public void fromBytes(ByteBuf in) {
            if (in.readableBytes() < 2) return;
            int messageKind = in.readUnsignedByte();
            int keyLength = in.readUnsignedByte();
            int size = in.readableBytes() - keyLength;
            if (keyLength > 64 || size < 0 || size > MAX_PAYLOAD) return;
            byte[] name = new byte[keyLength];
            in.readBytes(name);
            payload = new byte[size];
            in.readBytes(payload);
            key = new String(name, StandardCharsets.US_ASCII);
            kind = messageKind;
        }
    }

    public static final class ReplyHandler implements IMessageHandler<Reply, IMessage> {
        @Override public IMessage onMessage(Reply message, MessageContext context) {
            HerobrineAI.proxy.receive(message);
            return null;
        }
    }

    static void lightningFlash(WorldServer world, double x, double y, double z) {
        int dimension = world.provider.dimensionId;
        byte[] payload = ByteBuffer.allocate(28).putInt(dimension).putDouble(x).putDouble(y).putDouble(z).array();
        HerobrineAI.NETWORK.sendToAllAround(new Reply(ALTAR_LIGHTNING, "", payload),
                new NetworkRegistry.TargetPoint(dimension, x, y, z, 128));
        // Vanilla WorldClient does not broadcast playSoundEffect for a client-only bolt.
        world.playSoundEffect(x, y, z, "ambient.weather.thunder", 4.0F, 0.8F + world.rand.nextFloat() * 0.2F);
        world.playSoundEffect(x, y, z, "random.explode", 1.5F, 0.5F + world.rand.nextFloat() * 0.2F);
    }

    private Packets() {}
}
