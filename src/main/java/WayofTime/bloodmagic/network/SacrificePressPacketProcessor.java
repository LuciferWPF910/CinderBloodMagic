package WayofTime.bloodmagic.network;

import WayofTime.bloodmagic.sacrifice.SacrificeLineHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** A click with the Sacrificial Dagger: starts a line, or cuts on the one running. One per click. */
public class SacrificePressPacketProcessor implements IMessage, IMessageHandler<SacrificePressPacketProcessor, IMessage> {

    private static final int START = -1;

    private int line = START;
    private int pressedMs;

    public SacrificePressPacketProcessor() {

    }

    /** Starts a line. */
    public static SacrificePressPacketProcessor start() {
        return new SacrificePressPacketProcessor();
    }

    /** Cuts on a line, pressedMs after it began. */
    public static SacrificePressPacketProcessor press(int line, int pressedMs) {
        SacrificePressPacketProcessor message = new SacrificePressPacketProcessor();
        message.line = line;
        message.pressedMs = pressedMs;
        return message;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        if (buffer.readableBytes() < 6)
            return;
        line = buffer.readInt();
        pressedMs = buffer.readShort();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(line);
        buffer.writeShort(pressedMs);
    }

    @Override
    public IMessage onMessage(SacrificePressPacketProcessor message, MessageContext ctx) {
        EntityPlayerMP player = ctx.getServerHandler().player;
        player.getServerWorld().addScheduledTask(() -> {
            try {
                if (message.line == START)
                    SacrificeLineHandler.onStart(player);
                else
                    SacrificeLineHandler.onPress(player, message.line, message.pressedMs);
            } catch (Exception e) {
                SacrificeLineHandler.logError("Sacrificial Dagger click failed for " + player.getName(), e);
            }
        });
        return null;
    }
}
