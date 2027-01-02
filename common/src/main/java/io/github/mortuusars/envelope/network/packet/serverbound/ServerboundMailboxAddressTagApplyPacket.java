package io.github.mortuusars.envelope.network.packet.serverbound;

import io.github.mortuusars.envelope.Envelope;
import io.github.mortuusars.envelope.world.mail.MailService;
import io.github.mortuusars.mortaar.network.packet.Packet;
import io.github.mortuusars.envelope.world.block.mailbox.MailboxBlock;
import io.github.mortuusars.envelope.world.item.AddressTagItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public record ServerboundMailboxAddressTagApplyPacket(InteractionHand hand, String addressId, BlockPos pos) implements Packet {
    public static final ResourceLocation ID = Envelope.resource("mailbox_address_tag_apply");
    public static final Type<ServerboundMailboxAddressTagApplyPacket> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundMailboxAddressTagApplyPacket> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT.map(i -> InteractionHand.values()[i], InteractionHand::ordinal), ServerboundMailboxAddressTagApplyPacket::hand,
          ByteBufCodecs.STRING_UTF8, ServerboundMailboxAddressTagApplyPacket::addressId,
          BlockPos.STREAM_CODEC, ServerboundMailboxAddressTagApplyPacket::pos,
          ServerboundMailboxAddressTagApplyPacket::new
    );

    @Override
    public @NotNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    @Override
    public boolean handle(PacketFlow direction, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator() || !player.isAlive()) {
            return false;
        }

        var level = serverPlayer.serverLevel();
        if (!MailService.operatesIn(level)
              || !level.hasChunkAt(pos)
              || !level.getWorldBorder().isWithinBounds(pos)
              || !serverPlayer.canInteractWithBlock(pos, 1.0)
              || !level.mayInteract(player, pos)) {
            return false;
        }

        ItemStack tag = player.getItemInHand(hand);

        if (!(tag.getItem() instanceof AddressTagItem)) {
            Envelope.LOGGER.error("Cannot handle {} packet: item in hand is not an AddressTagItem, but {}.", ID, tag);
            return false;
        }

        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MailboxBlock block)) {
            Envelope.LOGGER.error("Cannot handle {} packet: block at pos [{}] is not a MailboxBlock", ID, pos);
            return false;
        }

        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), state.getValue(MailboxBlock.FACING), pos, false);
        if (!Envelope.canConfirmBlockInteraction(serverPlayer, hand, hit)) {
            return false;
        }

        block.changeAddress(player, pos, hand, addressId);
        return true;
    }
}
