package WayofTime.bloodmagic.network;

import WayofTime.bloodmagic.ConfigHandler;
import WayofTime.bloodmagic.client.SacrificeLineClient;
import WayofTime.bloodmagic.sacrifice.CutResult;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Tells one player about their line: it started, it was cut, or it is over. Sent when that happens (at most
 * about one per line), with the marks of the lines ahead so they are there before they are needed.
 */
public class SacrificeLinePacketProcessor implements IMessage, IMessageHandler<SacrificeLinePacketProcessor, IMessage> {

    public static final int STARTED = 0;
    public static final int CUT = 1;
    public static final int ENDED = 2;
    /** Line number of an ENDED that answers a start the server did not accept. */
    public static final int REFUSED = -1;

    public int kind = ENDED;
    public int line;
    /** STARTED: marks of this line and the next. CUT: marks of the next line and the one after. */
    public float markA;
    public float markB;
    /** CUT: how it was judged, and the LP the altar gained (-1 = no altar). */
    public CutResult result = CutResult.HELD;
    public int filled;
    /** STARTED: the server's rules. */
    public int lineMs = 1000;
    public float goldWidth;
    public float goodWidth;
    public int cutHealth;

    public SacrificeLinePacketProcessor() {

    }

    private SacrificeLinePacketProcessor(int kind, int line) {
        this.kind = kind;
        this.line = line;
    }

    public static SacrificeLinePacketProcessor started(int line, float mark, float nextMark) {
        SacrificeLinePacketProcessor message = new SacrificeLinePacketProcessor(STARTED, line);
        message.markA = mark;
        message.markB = nextMark;
        message.lineMs = ConfigHandler.sacrifice.lineMs;
        message.goldWidth = (float) ConfigHandler.sacrifice.goldWidth;
        message.goodWidth = (float) ConfigHandler.sacrifice.goodWidth;
        message.cutHealth = ConfigHandler.sacrifice.cutHealth;
        return message;
    }

    public static SacrificeLinePacketProcessor cut(int line, float nextMark, float afterMark, CutResult result, int filled) {
        SacrificeLinePacketProcessor message = new SacrificeLinePacketProcessor(CUT, line);
        message.markA = nextMark;
        message.markB = afterMark;
        message.result = result;
        message.filled = filled;
        return message;
    }

    public static SacrificeLinePacketProcessor ended(int line) {
        return new SacrificeLinePacketProcessor(ENDED, line);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        kind = buffer.readByte();
        line = buffer.readInt();
        if (kind == ENDED)
            return;
        markA = buffer.readFloat();
        markB = buffer.readFloat();
        if (kind == CUT) {
            result = CutResult.byId(buffer.readByte());
            filled = buffer.readInt();
        } else {
            lineMs = Math.max(1, buffer.readInt());
            goldWidth = buffer.readFloat();
            goodWidth = buffer.readFloat();
            cutHealth = buffer.readInt();
        }
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeByte(kind);
        buffer.writeInt(line);
        if (kind == ENDED)
            return;
        buffer.writeFloat(markA);
        buffer.writeFloat(markB);
        if (kind == CUT) {
            buffer.writeByte(result.ordinal());
            buffer.writeInt(filled);
        } else {
            buffer.writeInt(lineMs);
            buffer.writeFloat(goldWidth);
            buffer.writeFloat(goodWidth);
            buffer.writeInt(cutHealth);
        }
    }

    @Override
    public IMessage onMessage(SacrificeLinePacketProcessor message, MessageContext ctx) {
        if (ctx.side == Side.CLIENT)
            message.onMessageFromServer();
        return null;
    }

    @SideOnly(Side.CLIENT)
    private void onMessageFromServer() {
        Minecraft.getMinecraft().addScheduledTask(() -> SacrificeLineClient.onLine(this));
    }
}
