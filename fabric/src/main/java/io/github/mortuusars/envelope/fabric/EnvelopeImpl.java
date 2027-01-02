package io.github.mortuusars.envelope.fabric;

import io.github.mortuusars.envelope.fabric.api.event.EnvelopeFabricEvents;
import io.github.mortuusars.envelope.world.mail.dropoff.MailDropOffContext;
import io.github.mortuusars.envelope.world.mail.dropoff.MailDropOffResult;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

public class EnvelopeImpl {
    public static void registerServiceDropOffHandlers() {

    }

    public static MailDropOffResult postHandleMailDropOffEvent(MailDropOffContext context) {
        return EnvelopeFabricEvents.HANDLE_MAIL_DROP_OFF.invoker().handle(context);
    }

    public static boolean canConfirmBlockInteraction(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        return UseBlockCallback.EVENT.invoker().interact(player, player.level(), hand, hit) == InteractionResult.PASS;
    }
}
