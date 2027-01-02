package io.github.mortuusars.envelope.neoforge;

import io.github.mortuusars.envelope.neoforge.api.event.HandleMailDropOffEvent;
import io.github.mortuusars.envelope.neoforge.integration.kubejs.event.EnvelopeJSEvents;
import io.github.mortuusars.envelope.world.mail.dropoff.MailDropOffContext;
import io.github.mortuusars.envelope.world.mail.dropoff.MailDropOffResult;
import io.github.mortuusars.mortaar.Platform;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;

public class EnvelopeImpl {
    public static void registerServiceDropOffHandlers() {
        if (Platform.isModLoaded("kubejs")) {
            EnvelopeJSEvents.registerServiceDropOffHandlers();
        }
    }

    public static MailDropOffResult postHandleMailDropOffEvent(MailDropOffContext context) {
        return NeoForge.EVENT_BUS.post(new HandleMailDropOffEvent(context)).getResult();
    }

    public static boolean canConfirmBlockInteraction(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        var event = CommonHooks.onRightClickBlock(player, hand, hit.getBlockPos(), hit);
        return !event.isCanceled() && !event.getUseBlock().isFalse() && !event.getUseItem().isFalse();
    }
}
