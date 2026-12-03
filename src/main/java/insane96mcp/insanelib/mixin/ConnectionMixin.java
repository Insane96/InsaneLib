package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import insane96mcp.insanelib.module.base.Fixes;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Connection.class)
public class ConnectionMixin {
    /**
     * The status protocol has no disconnect packet, so when a status connection fails (e.g. a server list ping that resets the connection) encoding it logs an error. Disconnects without sending it, as the send would've done after failing.
     */
    @WrapOperation(method = "exceptionCaught", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V"))
    private void onExceptionCaughtSendDisconnect(Connection connection, Packet<?> packet, ChannelFutureListener listener, Operation<Void> original, @Local DisconnectionDetails details) {
        PacketListener packetListener = connection.getPacketListener();
        if (Fixes.shouldFixStatusDisconnectError() && packetListener != null && packetListener.protocol() == ConnectionProtocol.STATUS) {
            connection.disconnect(details);
            return;
        }
        original.call(connection, packet, listener);
    }
}
