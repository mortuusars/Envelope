package io.github.mortuusars.envelope;

import com.google.common.base.Preconditions;
import com.mojang.logging.LogUtils;
import dev.architectury.injectables.annotations.ExpectPlatform;
import io.github.mortuusars.envelope.advancements.critereon.BreakPaperBoxWhenFallingTrigger;
import io.github.mortuusars.envelope.advancements.critereon.MailDeliveredTrigger;
import io.github.mortuusars.envelope.advancements.predicate.ItemOccludingBlockPredicate;
import io.github.mortuusars.envelope.advancements.predicate.ItemPackagePredicate;
import io.github.mortuusars.envelope.api.ServiceDropOffHandlerRegistry;
import io.github.mortuusars.envelope.command.argument.AddressArgument;
import io.github.mortuusars.envelope.command.argument.SealLockArgument;
import io.github.mortuusars.envelope.integration.Mods;
import io.github.mortuusars.envelope.integration.every_compat.EveryCompatIntegration;
import io.github.mortuusars.envelope.network.packet.clientbound.*;
import io.github.mortuusars.envelope.network.packet.serverbound.*;
import io.github.mortuusars.envelope.test.cases.EnvelopeBuggerTests;
import io.github.mortuusars.envelope.util.bugger.data.MailServiceBuggerData;
import io.github.mortuusars.envelope.world.block.mailbox.MailboxBlock;
import io.github.mortuusars.envelope.world.block.mailbox.MailboxBlockEntity;
import io.github.mortuusars.envelope.world.entity.CharredPigeon;
import io.github.mortuusars.envelope.world.entity.CourierBat;
import io.github.mortuusars.envelope.world.entity.PigeonVariant;
import io.github.mortuusars.envelope.world.entity.ai.MailboxHandler;
import io.github.mortuusars.envelope.world.entity.ai.PigeonholeHandler;
import io.github.mortuusars.envelope.world.inventory.*;
import io.github.mortuusars.envelope.world.item.*;
import io.github.mortuusars.envelope.world.item.component.mail.DeliveryInfo;
import io.github.mortuusars.envelope.world.item.component.seal.Seal;
import io.github.mortuusars.envelope.world.item.component.seal.SealSymbol;
import io.github.mortuusars.envelope.world.item.component.seal.SealMaterial;
import io.github.mortuusars.envelope.world.item.crafting.*;
import io.github.mortuusars.envelope.world.item.crafting.mail.MailCraftingRecipe;
import io.github.mortuusars.envelope.world.item.crafting.mail.MailLetterBroadcastingRecipe;
import io.github.mortuusars.envelope.world.item.crafting.mail.MailPaybackRequestCancelingRecipe;
import io.github.mortuusars.envelope.world.item.crafting.mail.MailRecipe;
import io.github.mortuusars.envelope.world.item.crafting.mail.serializer.MailRecipeSerializer;
import io.github.mortuusars.envelope.world.mail.address.Address;
import io.github.mortuusars.envelope.world.block.*;
import io.github.mortuusars.envelope.world.block.occupiable.Occupant;
import io.github.mortuusars.envelope.world.item.component.*;
import io.github.mortuusars.envelope.world.entity.Pigeon;
import io.github.mortuusars.envelope.world.item.component.PaybackSubject;
import io.github.mortuusars.envelope.world.mail.address.type.ServiceAddress;
import io.github.mortuusars.envelope.world.mail.delivery.Delivery;
import io.github.mortuusars.envelope.world.mail.delivery.PhysicalCourier;
import io.github.mortuusars.envelope.world.mail.dropoff.MailDropOffContext;
import io.github.mortuusars.envelope.world.mail.dropoff.MailDropOffResult;
import io.github.mortuusars.envelope.world.mail.service.cloud_depository.CloudDepository;
import io.github.mortuusars.envelope.world.mail.service.ServiceAddressDefinition;
import io.github.mortuusars.mortaar.Register;
import io.github.mortuusars.mortaar.Registrar;
import io.github.mortuusars.mortaar.bugger.Bugger;
import io.github.mortuusars.mortaar.bugger.data.EntityData;
import io.github.mortuusars.mortaar.bugger.data.OptionalEntityData;
import io.github.mortuusars.mortaar.util.DeferredSoundType;
import net.minecraft.advancements.critereon.ItemSubPredicate;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.StatFormatter;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class Envelope {
    public static final String ID = "envelope";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final Registrar REGISTRAR = Register.registrar(ID);

    public static void init() {
        Blocks.init();
        BlockEntityTypes.init();
        PoiTypes.init();
        EntityTypes.init();
        EntityDataSerializers.init();
        Items.init();
        CreativeTabs.init();
        DataComponents.init();
        CriteriaTriggers.init();
        ItemSubPredicates.init();
        MenuTypes.init();
        RecipeTypes.init();
        Stats.init();
        RecipeSerializers.init();
        SoundEvents.init();
        ArgumentTypes.init();
        BuggerData.init();

        Register.serverboundPacket(ServerboundMailboxMenuInboxActionPacket.TYPE, ServerboundMailboxMenuInboxActionPacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundLetterEditPacket.TYPE, ServerboundLetterEditPacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundItemClosedPacket.TYPE, ServerboundItemClosedPacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundAddressTagApplyPacket.TYPE, ServerboundAddressTagApplyPacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundPackingMenuPresetAddressPacket.TYPE, ServerboundPackingMenuPresetAddressPacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundMailboxPlacePacket.TYPE, ServerboundMailboxPlacePacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundMailboxAddressTagApplyPacket.TYPE, ServerboundMailboxAddressTagApplyPacket.STREAM_CODEC);
        Register.serverboundPacket(ServerboundPaybackTagMenuSetSlotPacket.TYPE, ServerboundPaybackTagMenuSetSlotPacket.STREAM_CODEC);

        Register.clientboundPacket(ClientboundMailboxHasNewMailPacket.TYPE, ClientboundMailboxHasNewMailPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundMailboxMenuSetMailPacket.TYPE, ClientboundMailboxMenuSetMailPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundMailboxMenuMailRemovedPacket.TYPE, ClientboundMailboxMenuMailRemovedPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundOpenLetterEditScreenPacket.TYPE, ClientboundOpenLetterEditScreenPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundOpenLetterBlockViewScreenPacket.TYPE, ClientboundOpenLetterBlockViewScreenPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundOpenLetterViewScreenPacket.TYPE, ClientboundOpenLetterViewScreenPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundOpenAddressTagScreenPacket.TYPE, ClientboundOpenAddressTagScreenPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundOpenMailboxAddressTagScreenPacket.TYPE, ClientboundOpenMailboxAddressTagScreenPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundOpenMailboxPlacingScreenPacket.TYPE, ClientboundOpenMailboxPlacingScreenPacket.STREAM_CODEC);
        Register.clientboundPacket(ClientboundSyncDeathLockDataPacket.TYPE, ClientboundSyncDeathLockDataPacket.STREAM_CODEC);

        ServiceDropOffHandlerRegistry.register(ServiceAddress.CLOUD_DEPOSITORY, CloudDepository::handleDropOff);

        if (Mods.EVERY_COMPAT.isLoaded()) {
            EveryCompatIntegration.init();
        }

        Bugger.addTests(EnvelopeBuggerTests::create);
    }

    /**
     * Creates resource location in the mod namespace with the given path.
     */
    public static ResourceLocation resource(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    @ExpectPlatform
    public static boolean canConfirmBlockInteraction(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        throw new AssertionError();
    }

    @ExpectPlatform
    public static void registerServiceDropOffHandlers() {
        throw new AssertionError();
    }

    @ExpectPlatform
    public static MailDropOffResult postHandleMailDropOffEvent(MailDropOffContext context) {
        throw new AssertionError();
    }

    public static class Blocks {
        public static final Map<ResourceLocation, Supplier<PigeonholeBlock>> PIGEONHOLES = new HashMap<>();

        public static final Supplier<PigeonholeBlock> OAK_PIGEONHOLE = pigeonhole("oak", net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> SPRUCE_PIGEONHOLE = pigeonhole("spruce", net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> BIRCH_PIGEONHOLE = pigeonhole("birch", net.minecraft.world.level.block.Blocks.BIRCH_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> JUNGLE_PIGEONHOLE = pigeonhole("jungle", net.minecraft.world.level.block.Blocks.JUNGLE_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> ACACIA_PIGEONHOLE = pigeonhole("acacia", net.minecraft.world.level.block.Blocks.ACACIA_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> DARK_OAK_PIGEONHOLE = pigeonhole("dark_oak", net.minecraft.world.level.block.Blocks.DARK_OAK_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> MANGROVE_PIGEONHOLE = pigeonhole("mangrove", net.minecraft.world.level.block.Blocks.MANGROVE_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> CHERRY_PIGEONHOLE = pigeonhole("cherry", net.minecraft.world.level.block.Blocks.CHERRY_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> BAMBOO_PIGEONHOLE = pigeonhole("bamboo", net.minecraft.world.level.block.Blocks.BAMBOO_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> CRIMSON_PIGEONHOLE = pigeonhole("crimson", net.minecraft.world.level.block.Blocks.CRIMSON_PLANKS.defaultMapColor());
        public static final Supplier<PigeonholeBlock> WARPED_PIGEONHOLE = pigeonhole("warped", net.minecraft.world.level.block.Blocks.WARPED_PLANKS.defaultMapColor());

        public static final Supplier<MailboxBlock> MAILBOX = REGISTRAR.block("mailbox",
              () -> new MailboxBlock(BlockBehaviour.Properties.of()
                    .strength(4f)
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)));

        public static final Supplier<PaperBoxBlock> PAPER_BOX = REGISTRAR.block("paper_box",
              () -> new PaperBoxBlock(BlockBehaviour.Properties.of()
                    .pushReaction(PushReaction.DESTROY)
                    .ignitedByLava()
                    .strength(0.3f)
                    .sound(SoundTypes.PAPER)
                    .mapColor(MapColor.SAND)
              ));

        public static final Supplier<PackageBlock> PACKAGE = REGISTRAR.block("package",
              () -> new PackageBlock(BlockBehaviour.Properties.of()
                    .pushReaction(PushReaction.DESTROY)
                    .ignitedByLava()
                    .strength(0.4f)
                    .sound(SoundTypes.PAPER)
                    .mapColor(MapColor.SAND)
                    .noOcclusion()));

        public static final Supplier<PackageBlock> SEALED_PACKAGE = REGISTRAR.block("sealed_package",
              () -> new PackageBlock(BlockBehaviour.Properties.of()
                    .pushReaction(PushReaction.DESTROY)
                    .ignitedByLava()
                    .strength(0.4f)
                    .sound(SoundTypes.PAPER)
                    .mapColor(MapColor.SAND)
                    .noOcclusion()));

        public static final Supplier<LetterBlock> LETTER = REGISTRAR.block("letter",
              () -> new LetterBlock(BlockBehaviour.Properties.of()
                    .pushReaction(PushReaction.DESTROY)
                    .sound(SoundTypes.PAPER)
                    .ignitedByLava()
                    .instabreak()
                    .noCollission()
                    .noOcclusion()));
        public static final Supplier<LetterBlock> TATTERED_LETTER = REGISTRAR.block("tattered_letter",
              () -> new LetterBlock(BlockBehaviour.Properties.of()
                    .pushReaction(PushReaction.DESTROY)
                    .sound(SoundTypes.PAPER)
                    .ignitedByLava()
                    .instabreak()
                    .noCollission()
                    .noOcclusion()));
        public static final Supplier<LetterBlock> SERVICE_LETTER = REGISTRAR.block("service_letter",
              () -> new LetterBlock(BlockBehaviour.Properties.of()
                    .pushReaction(PushReaction.DESTROY)
                    .sound(SoundTypes.PAPER)
                    .ignitedByLava()
                    .instabreak()
                    .noCollission()
                    .noOcclusion()));

        private static Supplier<PigeonholeBlock> pigeonhole(String type, MapColor color) {
            String id = type + "_pigeonhole";
            Supplier<PigeonholeBlock> block = REGISTRAR.block(id,
                  () -> new PigeonholeBlock(BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.BEEHIVE)
                        .strength(2f)
                        .mapColor(color)));
            PIGEONHOLES.put(Envelope.resource(id), block);
            return block;
        }

        static void init() {
        }
    }

    public static class BlockEntityTypes {
        public static final Supplier<BlockEntityType<MailboxBlockEntity>> MAILBOX =
              REGISTRAR.blockEntityType("mailbox", () -> REGISTRAR.newBlockEntityType(
                    MailboxBlockEntity::new, Blocks.MAILBOX.get()));

        public static final Supplier<BlockEntityType<PigeonholeBlockEntity>> PIGEONHOLE =
              REGISTRAR.blockEntityType("pigeonhole", () -> REGISTRAR.newBlockEntityType(
                    PigeonholeBlockEntity::new, getPigeonholeBlocks()));

        public static final Supplier<BlockEntityType<PackageBlockEntity>> PACKAGE =
              REGISTRAR.blockEntityType("package", () -> REGISTRAR.newBlockEntityType(
                    PackageBlockEntity::new, Blocks.PACKAGE.get(), Blocks.SEALED_PACKAGE.get()));

        public static final Supplier<BlockEntityType<LetterBlockEntity>> LETTER =
              REGISTRAR.blockEntityType("letter", () -> REGISTRAR.newBlockEntityType(
                    LetterBlockEntity::new, Blocks.LETTER.get(), Blocks.TATTERED_LETTER.get(), Blocks.SERVICE_LETTER.get()));

        private static PigeonholeBlock[] getPigeonholeBlocks() {
            return Blocks.PIGEONHOLES.values().stream().map(Supplier::get).toArray(PigeonholeBlock[]::new);
        }

        static void init() {
        }
    }

    public static class PoiTypes {
        public static final ResourceKey<PoiType> PIGEONHOLE =
              ResourceKey.create(net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE, resource("pigeonhole"));

        public static final ResourceKey<PoiType> MAILBOX =
              ResourceKey.create(net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE, resource("mailbox"));

        static void init() {
            REGISTRAR.poiType(PIGEONHOLE, 0, 1, PoiTypes::getPigeonholePoiBlockStates);
            REGISTRAR.poiType(MAILBOX, 0, 1, PoiTypes::getMailboxPoiBlockStates);
        }

        private static Set<BlockState> getPigeonholePoiBlockStates() {
            return Blocks.PIGEONHOLES.values().stream()
                  .map(Supplier::get)
                  .map(b -> b.getStateDefinition().getPossibleStates())
                  .flatMap(Collection::stream)
                  .collect(Collectors.toSet());
        }

        private static Set<BlockState> getMailboxPoiBlockStates() {
            return Set.copyOf(Blocks.MAILBOX.get().getStateDefinition().getPossibleStates());
        }
    }

    public static class Items {
        public static final List<Supplier<BlockItem>> PIGEONHOLES = new ArrayList<>();
        public static final Supplier<BlockItem> OAK_PIGEONHOLE = pigeonhole("oak", Blocks.OAK_PIGEONHOLE);
        public static final Supplier<BlockItem> SPRUCE_PIGEONHOLE = pigeonhole("spruce", Blocks.SPRUCE_PIGEONHOLE);
        public static final Supplier<BlockItem> BIRCH_PIGEONHOLE = pigeonhole("birch", Blocks.BIRCH_PIGEONHOLE);
        public static final Supplier<BlockItem> JUNGLE_PIGEONHOLE = pigeonhole("jungle", Blocks.JUNGLE_PIGEONHOLE);
        public static final Supplier<BlockItem> ACACIA_PIGEONHOLE = pigeonhole("acacia", Blocks.ACACIA_PIGEONHOLE);
        public static final Supplier<BlockItem> DARK_OAK_PIGEONHOLE = pigeonhole("dark_oak", Blocks.DARK_OAK_PIGEONHOLE);
        public static final Supplier<BlockItem> MANGROVE_PIGEONHOLE = pigeonhole("mangrove", Blocks.MANGROVE_PIGEONHOLE);
        public static final Supplier<BlockItem> CHERRY_PIGEONHOLE = pigeonhole("cherry", Blocks.CHERRY_PIGEONHOLE);
        public static final Supplier<BlockItem> BAMBOO_PIGEONHOLE = pigeonhole("bamboo", Blocks.BAMBOO_PIGEONHOLE);
        public static final Supplier<BlockItem> CRIMSON_PIGEONHOLE = pigeonhole("crimson", Blocks.CRIMSON_PIGEONHOLE);
        public static final Supplier<BlockItem> WARPED_PIGEONHOLE = pigeonhole("warped", Blocks.WARPED_PIGEONHOLE);

        private static Supplier<BlockItem> pigeonhole(String type, Supplier<PigeonholeBlock> block) {
            Supplier<BlockItem> item = REGISTRAR.item(type + "_pigeonhole", () -> new BlockItem(block.get(), new Item.Properties()));
            PIGEONHOLES.add(item);
            return item;
        }

        // --

        public static final Supplier<MailboxBlockItem> MAILBOX = REGISTRAR.item("mailbox",
              () -> new MailboxBlockItem(Blocks.MAILBOX.get(), new Item.Properties()));

        public static final Supplier<LetterAndQuillItem> LETTER_AND_QUILL = REGISTRAR.item("letter_and_quill",
              () -> new LetterAndQuillItem(new Item.Properties().stacksTo(1)));

        public static final Supplier<LetterItem> LETTER = REGISTRAR.item("letter",
              () -> new LetterItem(Blocks.LETTER.get(), new Item.Properties()));
        public static final Supplier<LetterItem> TATTERED_LETTER = REGISTRAR.item("tattered_letter",
              () -> new TatteredLetterItem(Blocks.TATTERED_LETTER.get(), new Item.Properties()));
        public static final Supplier<ServiceLetterItem> SERVICE_LETTER = REGISTRAR.item("service_letter",
              () -> new ServiceLetterItem(Blocks.SERVICE_LETTER.get(), new Item.Properties()));

        public static final Supplier<SealedLetterItem> SEALED_LETTER = REGISTRAR.item("sealed_letter",
              () -> new SealedLetterItem(LETTER, new Item.Properties()));
        public static final Supplier<SealedLetterItem> SEALED_TATTERED_LETTER = REGISTRAR.item("sealed_tattered_letter",
              () -> new SealedLetterItem(TATTERED_LETTER, new Item.Properties()));
        public static final Supplier<SealedServiceLetterItem> SEALED_SERVICE_LETTER = REGISTRAR.item("sealed_service_letter",
              () -> new SealedServiceLetterItem(SERVICE_LETTER, new Item.Properties()));

        public static final Supplier<PaperBoxItem> PAPER_BOX = REGISTRAR.item("paper_box",
              () -> new PaperBoxItem(Blocks.PAPER_BOX.get(), new Item.Properties().stacksTo(16)));
        public static final Supplier<PackageItem> PACKAGE = REGISTRAR.item("package",
              () -> new PackageItem(Blocks.PACKAGE.get(), new Item.Properties().stacksTo(1)));
        public static final Supplier<SealedPackageItem> SEALED_PACKAGE = REGISTRAR.item("sealed_package",
              () -> new SealedPackageItem(Blocks.SEALED_PACKAGE.get(), new Item.Properties().stacksTo(1)));

        public static final Supplier<PaybackTagItem> PAYBACK_TAG = REGISTRAR.item("payback_tag",
              () -> new PaybackTagItem(new Item.Properties()));
        public static final Supplier<PaybackBoxItem> PAYBACK_BOX = REGISTRAR.item("payback_box",
              () -> new PaybackBoxItem(new Item.Properties().stacksTo(1)));
        public static final Supplier<PaybackPackageItem> PAYBACK_PACKAGE = REGISTRAR.item("payback_package",
              () -> new PaybackPackageItem(new Item.Properties().stacksTo(1)));

        public static final Supplier<AddressTagItem> ADDRESS_TAG = REGISTRAR.item("address_tag",
              () -> new AddressTagItem(new Item.Properties()));

        public static final Map<DyeColor, Supplier<SealStampItem>> DYED_SEAL_STAMPS = new LinkedHashMap<>();
        public static final Supplier<SealStampItem> SEAL_STAMP = REGISTRAR.item("seal_stamp",
              () -> new SealStampItem(stampProperties(SealMaterial.WAX)));
        public static final Supplier<SealStampItem> WHITE_SEAL_STAMP = dyedStamp(DyeColor.WHITE);
        public static final Supplier<SealStampItem> LIGHT_GRAY_SEAL_STAMP = dyedStamp(DyeColor.LIGHT_GRAY);
        public static final Supplier<SealStampItem> GRAY_SEAL_STAMP = dyedStamp(DyeColor.GRAY);
        public static final Supplier<SealStampItem> BLACK_SEAL_STAMP = dyedStamp(DyeColor.BLACK);
        public static final Supplier<SealStampItem> BROWN_SEAL_STAMP = dyedStamp(DyeColor.BROWN);
        public static final Supplier<SealStampItem> RED_SEAL_STAMP = dyedStamp(DyeColor.RED);
        public static final Supplier<SealStampItem> ORANGE_SEAL_STAMP = dyedStamp(DyeColor.ORANGE);
        public static final Supplier<SealStampItem> YELLOW_SEAL_STAMP = dyedStamp(DyeColor.YELLOW);
        public static final Supplier<SealStampItem> LIME_SEAL_STAMP = dyedStamp(DyeColor.LIME);
        public static final Supplier<SealStampItem> GREEN_SEAL_STAMP = dyedStamp(DyeColor.GREEN);
        public static final Supplier<SealStampItem> CYAN_SEAL_STAMP = dyedStamp(DyeColor.CYAN);
        public static final Supplier<SealStampItem> LIGHT_BLUE_SEAL_STAMP = dyedStamp(DyeColor.LIGHT_BLUE);
        public static final Supplier<SealStampItem> BLUE_SEAL_STAMP = dyedStamp(DyeColor.BLUE);
        public static final Supplier<SealStampItem> PURPLE_SEAL_STAMP = dyedStamp(DyeColor.PURPLE);
        public static final Supplier<SealStampItem> MAGENTA_SEAL_STAMP = dyedStamp(DyeColor.MAGENTA);
        public static final Supplier<SealStampItem> PINK_SEAL_STAMP = dyedStamp(DyeColor.PINK);
        public static final Supplier<SoulboundSealStampItem> SOULBOUND_SEAL_STAMP = REGISTRAR.item("soulbound_seal_stamp",
              () -> new SoulboundSealStampItem(new Item.Properties().durability(8).stacksTo(1)));

        private static Supplier<SealStampItem> dyedStamp(DyeColor color) {
            @Nullable ResourceKey<SealMaterial> materialKey = SealMaterial.fromDyeColor(color);
            Preconditions.checkNotNull(materialKey,
                  "Dye color '" + color + "' doesn't have a corresponding material, or it wasn't added to SealMaterial#WAX_COLORS map.");

            Supplier<SealStampItem> item = REGISTRAR.item(color.getSerializedName() + "_seal_stamp",
                  () -> new SealStampItem(stampProperties(materialKey)));
            DYED_SEAL_STAMPS.put(color, item);
            return item;
        }

        public static Item.Properties stampProperties(ResourceKey<SealMaterial> material) {
            return new Item.Properties()
                  .stacksTo(1)
                  .component(DataComponents.SEAL_STAMP_MATERIAL, new EitherHolder<>(material));
        }

        // --

        public static final Supplier<SpawnEggItem> PIGEON_SPAWN_EGG = REGISTRAR.item("pigeon_spawn_egg",
              () -> new SpawnEggItem(EntityTypes.PIGEON.get(), 0x676781, 0xB8B8CB, new Item.Properties()));
        public static final Supplier<SpawnEggItem> CHARRED_PIGEON_SPAWN_EGG = REGISTRAR.item("charred_pigeon_spawn_egg",
              () -> new SpawnEggItem(EntityTypes.CHARRED_PIGEON.get(), 0x2B2223, 0xE85F00, new Item.Properties()));

        static void init() {
        }
    }

    public static class CreativeTabs {
        public static final Supplier<CreativeModeTab> ENVELOPE = REGISTRAR.creativeTab("envelope", () ->
              CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                    .title(Component.translatable("item_group.envelope.envelope"))
                    .icon(() -> new ItemStack(Items.LETTER.get()))
                    .displayItems((params, output) -> {
                        Items.PIGEONHOLES.forEach(item -> output.accept(item.get()));
                        output.accept(Items.MAILBOX.get());
                        output.accept(Items.ADDRESS_TAG.get());
                        output.accept(Items.PAYBACK_TAG.get());

                        output.accept(Items.LETTER_AND_QUILL.get());
                        output.accept(Items.LETTER.get());
                        output.accept(Items.SEALED_LETTER.get());
                        output.accept(Items.TATTERED_LETTER.get());
                        output.accept(Items.SEALED_TATTERED_LETTER.get());
                        output.accept(Items.SERVICE_LETTER.get());
                        output.accept(Items.SEALED_SERVICE_LETTER.get());

                        output.accept(Items.PAPER_BOX.get());
                        output.accept(Items.PACKAGE.get());
                        output.accept(Items.SEALED_PACKAGE.get());

                        output.accept(Items.SEAL_STAMP.get());
                        Items.DYED_SEAL_STAMPS.values().forEach(stamp -> output.accept(stamp.get()));
                        output.accept(Items.SOULBOUND_SEAL_STAMP.get());

                        output.accept(Items.PIGEON_SPAWN_EGG.get());
                        output.accept(Items.CHARRED_PIGEON_SPAWN_EGG.get());
                    })
                    .build());

        static void init() {
        }
    }

    public static class DataComponents {
        public static final DataComponentType<Address> ADDRESS_TAG_ADDRESS = REGISTRAR.dataComponentType("address_tag_address",
              b -> b.persistent(Address.CODEC).networkSynchronized(Address.STREAM_CODEC));

        // -- Mail

        public static final DataComponentType<Address> MAIL_ADDRESS_TAG = REGISTRAR.dataComponentType("mail_address_tag",
              b -> b.persistent(Address.CODEC).networkSynchronized(Address.STREAM_CODEC));

        public static final DataComponentType<PaybackRequest> MAIL_PAYBACK_TAG = REGISTRAR.dataComponentType("mail_payback_tag",
              b -> b.persistent(PaybackRequest.CODEC).networkSynchronized(PaybackRequest.STREAM_CODEC).cacheEncoding());

        public static final DataComponentType<DeliveryInfo> MAIL_DELIVERY_INFO = REGISTRAR.dataComponentType("mail_delivery_info",
              b -> b.persistent(DeliveryInfo.CODEC).networkSynchronized(DeliveryInfo.STREAM_CODEC));

        // -- Letter

        public static final DataComponentType<LetterAndQuillContent> LETTER_AND_QUILL_CONTENT =
              REGISTRAR.dataComponentType("letter_and_quill_content",
                    b -> b.persistent(LetterAndQuillContent.CODEC).networkSynchronized(LetterAndQuillContent.STREAM_CODEC));
        public static final DataComponentType<LetterContent> LETTER_CONTENT =
              REGISTRAR.dataComponentType("letter_content",
                    b -> b.persistent(LetterContent.CODEC).networkSynchronized(LetterContent.STREAM_CODEC).cacheEncoding());
        public static final DataComponentType<ServiceLetterMeaning> SERVICE_LETTER_MEANING =
              REGISTRAR.dataComponentType("service_letter_meaning",
                    b -> b.persistent(ServiceLetterMeaning.CODEC).networkSynchronized(ServiceLetterMeaning.STREAM_CODEC));

        // -- Package

        public static final DataComponentType<PackageContents> PACKAGE_CONTENTS = REGISTRAR.dataComponentType("package_contents",
              b -> b.persistent(PackageContents.CODEC).networkSynchronized(PackageContents.STREAM_CODEC));
        public static final DataComponentType<Integer> PACKAGE_EXPERIENCE = REGISTRAR.dataComponentType("package_experience",
              b -> b.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.INT));

        // -- Seal

        public static final DataComponentType<Seal> SEAL = REGISTRAR.dataComponentType("seal",
              b -> b.persistent(Seal.CODEC).networkSynchronized(Seal.STREAM_CODEC).cacheEncoding());
        public static final DataComponentType<EitherHolder<SealMaterial>> SEAL_STAMP_MATERIAL = REGISTRAR.dataComponentType("seal_stamp_material",
              b -> b.persistent(EitherHolder.codec(Registries.SEAL_MATERIAL, SealMaterial.CODEC)).networkSynchronized(EitherHolder.streamCodec(Registries.SEAL_MATERIAL, SealMaterial.STREAM_CODEC)));
        public static final DataComponentType<EitherHolder<SealSymbol>> SEAL_STAMP_DIE = REGISTRAR.dataComponentType("seal_stamp_die",
              b -> b.persistent(EitherHolder.codec(Registries.SEAL_SYMBOL, SealSymbol.CODEC)).networkSynchronized(EitherHolder.streamCodec(Registries.SEAL_SYMBOL, SealSymbol.STREAM_CODEC)));

        // -- Payback

        public static final DataComponentType<PaybackRequest> PAYBACK_TAG_CONTENTS = REGISTRAR.dataComponentType("payback_tag_contents",
              b -> b.persistent(PaybackRequest.CODEC).networkSynchronized(PaybackRequest.STREAM_CODEC).cacheEncoding());
        public static final DataComponentType<PaybackSubject> PAYBACK_SUBJECT = REGISTRAR.dataComponentType("payback_subject",
              b -> b.persistent(PaybackSubject.CODEC).networkSynchronized(PaybackSubject.STREAM_CODEC).cacheEncoding());

        // -- Misc

        public static final DataComponentType<Unit> OPEN = REGISTRAR.dataComponentType("open",
              b -> b.networkSynchronized(StreamCodec.unit(Unit.INSTANCE)));
        public static final DataComponentType<List<Occupant>> PIGEONS = REGISTRAR.dataComponentType("pigeons",
              b -> b.persistent(Occupant.LIST_CODEC).networkSynchronized(Occupant.STREAM_CODEC.apply(ByteBufCodecs.list())).cacheEncoding());

        static void init() {
        }
    }

    public static class EntityTypes {
        public static final Supplier<EntityType<Pigeon>> PIGEON = REGISTRAR.entityType("pigeon",
              Pigeon::new, MobCategory.CREATURE, true, builder -> builder
                    .sized(0.65F, 0.85F)
                    .eyeHeight(0.59375F)
                    .passengerAttachments(0.4625F)
                    .clientTrackingRange(8));

        public static final Supplier<EntityType<CharredPigeon>> CHARRED_PIGEON = REGISTRAR.entityType("charred_pigeon",
              CharredPigeon::new, MobCategory.MONSTER, true, builder -> builder
                    .sized(0.65F, 0.85F)
                    .eyeHeight(0.59375F)
                    .passengerAttachments(0.4625F)
                    .clientTrackingRange(8));

        public static final Supplier<EntityType<CourierBat>> COURIER_BAT = REGISTRAR.entityType("courier_bat",
              CourierBat::new, MobCategory.CREATURE, true, builder -> builder
                    .sized(0.5F, 0.9F)
                    .eyeHeight(0.45F)
                    .clientTrackingRange(8));

        static void init() {
        }
    }

    public static class EntityDataSerializers {
        public static final Supplier<EntityDataSerializer<Holder<PigeonVariant>>> PIGEON_VARIANT =
              REGISTRAR.entityDataSerializer("pigeon_variant", EntityDataSerializer.forValueType(PigeonVariant.STREAM_CODEC));

        static void init() {
        }
    }

    public static class MenuTypes {
        public static final Supplier<MenuType<MailboxMenu>> MAILBOX =
              REGISTRAR.menuType("mailbox", MailboxMenu::fromNetwork);

        public static final Supplier<MenuType<PackingMenu>> PACKING =
              REGISTRAR.menuType("packing", PackingMenu::fromNetwork);
        public static final Supplier<MenuType<PackageMenu>> PACKAGE =
              REGISTRAR.menuType("package", PackageMenu::fromNetwork);

        public static final Supplier<MenuType<PaybackPackingMenu>> PAYBACK_PACKING =
              REGISTRAR.menuType("payback_packing", PaybackPackingMenu::fromNetwork);
        public static final Supplier<MenuType<PaybackPackageMenu>> PAYBACK_PACKAGE =
              REGISTRAR.menuType("payback_package", PaybackPackageMenu::fromNetwork);

        public static final Supplier<MenuType<PaybackTagMenu>> PAYBACK_TAG =
              REGISTRAR.menuType("payback_tag", PaybackTagMenu::fromNetwork);

        static void init() {
        }
    }

    public static class RecipeTypes {
        public static final Supplier<RecipeType<MailRecipe>> MAILING = REGISTRAR.recipeType("mailing",
              () -> new RecipeType<>() {
                  @Override
                  public String toString() {
                      return ID + ":mailing";
                  }
              });

        static void init() {
        }
    }

    public static class RecipeSerializers {
        public static final Supplier<RecipeSerializer<LetterCloningRecipe>> LETTER_CLONING = REGISTRAR.recipeSerializer(
              "crafting_special_letter_cloning", () -> new SimpleCraftingRecipeSerializer<>(LetterCloningRecipe::new));
        public static final Supplier<RecipeSerializer<AddressTagApplicationRecipe>> ADDRESS_TAG_APPLICATION = REGISTRAR.recipeSerializer(
              "crafting_special_address_tag_application", () -> new SimpleCraftingRecipeSerializer<>(AddressTagApplicationRecipe::new));
        public static final Supplier<RecipeSerializer<PaybackTagApplicationRecipe>> PAYBACK_TAG_APPLICATION = REGISTRAR.recipeSerializer(
              "crafting_special_payback_tag_application", () -> new SimpleCraftingRecipeSerializer<>(PaybackTagApplicationRecipe::new));
        public static final Supplier<RecipeSerializer<SealStampDyeingRecipe>> SEAL_STAMP_DYEING = REGISTRAR.recipeSerializer(
              "crafting_special_seal_stamp_dyeing", () -> new SimpleCraftingRecipeSerializer<>(SealStampDyeingRecipe::new));

        public static final Supplier<RecipeSerializer<ComponentTransferringRecipe>> COMPONENT_TRANSFERRING = REGISTRAR.recipeSerializer(
                    "component_transferring", () -> new ComponentTransferringRecipeSerializer<>(ComponentTransferringRecipe::new));

        public static final Supplier<RecipeSerializer<MailCraftingRecipe>> MAIL_CRAFTING = REGISTRAR.recipeSerializer(
              "mail_crafting", () -> new MailRecipeSerializer<>(MailCraftingRecipe::new));
        public static final Supplier<RecipeSerializer<MailLetterBroadcastingRecipe>> MAIL_LETTER_BROADCASTING = REGISTRAR.recipeSerializer(
              "mail_letter_broadcasting", MailLetterBroadcastingRecipe.Serializer::new);
        public static final Supplier<RecipeSerializer<MailPaybackRequestCancelingRecipe>> MAIL_PAYBACK_REQUEST_CANCELING = REGISTRAR.recipeSerializer(
              "mail_payback_request_canceling", MailPaybackRequestCancelingRecipe.Serializer::new);

        static void init() {
        }
    }

    public static class SoundEvents {
        public static final Supplier<SoundEvent> PIGEONHOLE_ENTER = register("block", "pigeonhole.enter");
        public static final Supplier<SoundEvent> PIGEONHOLE_EXIT = register("block", "pigeonhole.exit");
        public static final Supplier<SoundEvent> PIGEONHOLE_WORK = register("block", "pigeonhole.work");
        public static final Supplier<SoundEvent> PIGEONHOLE_WORK_MULTIPLE = register("block", "pigeonhole.work_multiple");
        public static final Supplier<SoundEvent> PIGEONHOLE_SCOOP = register("block", "pigeonhole.scoop");

        public static final Supplier<SoundEvent> MAILBOX_CONNECT = register("block", "mailbox.connect");
        public static final Supplier<SoundEvent> MAILBOX_OPEN = register("block", "mailbox.open");
        public static final Supplier<SoundEvent> MAILBOX_HATCH_OPEN = register("block", "mailbox.hatch_open");
        public static final Supplier<SoundEvent> MAILBOX_HATCH_CLOSE = register("block", "mailbox.hatch_close");
        public static final Supplier<SoundEvent> MAILBOX_MAIL_RECEIVE = register("block", "mailbox.mail_receive");
        public static final Supplier<SoundEvent> MAILBOX_UI_MAIL_RECEIVE = register("block", "mailbox.ui.mail_receive");

        public static final Supplier<SoundEvent> PAPER_PLACE = register("block", "paper.place");
        public static final Supplier<SoundEvent> PAPER_BREAK = register("block", "paper.break");
        public static final Supplier<SoundEvent> PAPER_HIT = register("block", "paper.hit");
        public static final Supplier<SoundEvent> PAPER_FALL = register("block", "paper.fall");
        public static final Supplier<SoundEvent> PAPER_STEP = register("block", "paper.step");
        public static final Supplier<SoundEvent> PAPER_USE = register("block", "paper.use");

        public static final Supplier<SoundEvent> PAPER_TEAR = register("item", "paper.tear");
        public static final Supplier<SoundEvent> PAPER_CRACKLE = register("item", "paper.crackle");

        public static final Supplier<SoundEvent> PACKAGE_PACK = register("item", "package.pack");
        public static final Supplier<SoundEvent> TAG_APPLY = register("item", "tag.apply");
        public static final Supplier<SoundEvent> SEAL_STAMP_APPLY = register("item", "seal_stamp.apply");
        public static final Supplier<SoundEvent> SOULBOUND_SEAL_STAMP_LOCK = register("item", "soulbound_seal_stamp.lock");
        public static final Supplier<SoundEvent> SOULBOUND_SEAL_STAMP_UNLOCK = register("item", "soulbound_seal_stamp.unlock");

        public static final Supplier<SoundEvent> COURIER_MAIL_PICKUP = register("entity", "courier.mail_pickup");
        public static final Supplier<SoundEvent> COURIER_APPEARED = register("entity", "courier.appeared");
        public static final Supplier<SoundEvent> COURIER_DISAPPEARED = register("entity", "courier.disappeared");
        public static final Supplier<SoundEvent> COURIER_EVADE = register("entity", "courier.evade");

        public static final Supplier<SoundEvent> PIGEON_AMBIENT = register("entity", "pigeon.ambient");
        public static final Supplier<SoundEvent> PIGEON_DEATH = register("entity", "pigeon.death");
        public static final Supplier<SoundEvent> PIGEON_EAT = register("entity", "pigeon.eat");
        public static final Supplier<SoundEvent> PIGEON_FLY = register("entity", "pigeon.fly");
        public static final Supplier<SoundEvent> PIGEON_HURT = register("entity", "pigeon.hurt");
        public static final Supplier<SoundEvent> PIGEON_STEP = register("entity", "pigeon.step");

        public static final Supplier<SoundEvent> CHARRED_PIGEON_AMBIENT = register("entity", "charred_pigeon.ambient");
        public static final Supplier<SoundEvent> CHARRED_PIGEON_DEATH = register("entity", "charred_pigeon.death");
        public static final Supplier<SoundEvent> CHARRED_PIGEON_FLY = register("entity", "charred_pigeon.fly");
        public static final Supplier<SoundEvent> CHARRED_PIGEON_HURT = register("entity", "charred_pigeon.hurt");
        public static final Supplier<SoundEvent> CHARRED_PIGEON_STEP = register("entity", "charred_pigeon.step");

        public static final Supplier<SoundEvent> VILLAGER_THROW_PIGEON_FOOD = register("entity", "villager.throw_pigeon_food");

        public static final Supplier<SoundEvent> IGNITE = register("generic", "ignite");

        public static final Supplier<SoundEvent> UI_WRITE = register("ui", "write");
        public static final Supplier<SoundEvent> UI_ACTION_BLOCKED = register("ui", "action_blocked");
        public static final Supplier<SoundEvent> UI_ERROR = register("ui", "error");

        private static Supplier<SoundEvent> register(String category, String key) {
            Preconditions.checkState(category != null && !category.isEmpty(), "'category' should not be empty.");
            Preconditions.checkState(key != null && !key.isEmpty(), "'key' should not be empty.");
            String path = category + "." + key;
            return REGISTRAR.soundEvent(path, () -> SoundEvent.createVariableRangeEvent(Envelope.resource(path)));
        }

        static void init() {
        }
    }

    public static class SoundTypes {
        public static final SoundType PAPER = new DeferredSoundType(1, 1,
              SoundEvents.PAPER_BREAK,
              SoundEvents.PAPER_STEP,
              SoundEvents.PAPER_PLACE,
              SoundEvents.PAPER_HIT,
              SoundEvents.PAPER_FALL);
    }

    public static class Stats {
        public static final Supplier<ResourceLocation> INTERACT_WITH_MAILBOX =
              REGISTRAR.stat(resource("interact_with_mailbox"), StatFormatter.DEFAULT);
        public static final Supplier<ResourceLocation> MAIL_DELIVERIES =
              REGISTRAR.stat(resource("mail_deliveries"), StatFormatter.DEFAULT);
        public static final Supplier<ResourceLocation> SEALS_APPLIED =
              REGISTRAR.stat(resource("seals_applied"), StatFormatter.DEFAULT);
        public static final Supplier<ResourceLocation> SEALS_BROKEN =
              REGISTRAR.stat(resource("seals_broken"), StatFormatter.DEFAULT);
        public static final Supplier<ResourceLocation> LETTERS_FOLDED =
              REGISTRAR.stat(resource("letters_folded"), StatFormatter.DEFAULT);
        public static final Supplier<ResourceLocation> PACKAGES_CREATED =
              REGISTRAR.stat(resource("packages_created"), StatFormatter.DEFAULT);
        public static final Supplier<ResourceLocation> PACKAGES_OPENED =
              REGISTRAR.stat(resource("packages_opened"), StatFormatter.DEFAULT);

        public static void init() {
        }
    }

    public static class CriteriaTriggers {
        public static Supplier<MailDeliveredTrigger> MAIL_DELIVERED = REGISTRAR.criterionTrigger("mail_delivered", MailDeliveredTrigger::new);
        public static Supplier<BreakPaperBoxWhenFallingTrigger> BREAK_PAPER_BOX_WHEN_FALLING_TRIGGER = REGISTRAR.criterionTrigger("break_paper_box_when_falling", BreakPaperBoxWhenFallingTrigger::new);
        public static Supplier<PlayerTrigger> DELIVER_WITH_PIGEON_AND_BAT = REGISTRAR.criterionTrigger("deliver_with_pigeon_and_bat", PlayerTrigger::new);
        public static Supplier<PlayerTrigger> SMOKE_PIGEONHOLE = REGISTRAR.criterionTrigger("smoke_pigeonhole", PlayerTrigger::new);
        public static Supplier<PlayerTrigger> SCOOP_DIAMOND = REGISTRAR.criterionTrigger("scoop_diamond", PlayerTrigger::new);
        public static Supplier<PlayerTrigger> SPAWN_ARCHIMEDES = REGISTRAR.criterionTrigger("spawn_archimedes", PlayerTrigger::new);

        public static void init() {
        }
    }

    public static class ItemSubPredicates {
        public static Supplier<ItemSubPredicate.Type<ItemPackagePredicate>> PACKAGE_CONTENTS = REGISTRAR.itemSubPredicate("package_contents",
              () -> new ItemSubPredicate.Type<>(ItemPackagePredicate.CODEC));
        public static Supplier<ItemSubPredicate.Type<ItemOccludingBlockPredicate>> OCCLUDING_BLOCK = REGISTRAR.itemSubPredicate("occluding_block",
              () -> new ItemSubPredicate.Type<>(ItemOccludingBlockPredicate.CODEC));

        public static void init() {
        }
    }

    public static class LootTables {
        public static final ResourceKey<LootTable> PIGEONHOLE_WASTE =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("gameplay/pigeonhole_waste"));
        public static final ResourceKey<LootTable> CHARRED_PIGEON_MAIL =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("gameplay/charred_pigeon_mail"));

        public static final ResourceKey<LootTable> LOST_MAIL =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail"));
        public static final ResourceKey<LootTable> LOST_MAIL_JUNK =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/junk"));
        public static final ResourceKey<LootTable> LOST_MAIL_PLANTS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/plants"));
        public static final ResourceKey<LootTable> LOST_MAIL_BLOCKS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/blocks"));
        public static final ResourceKey<LootTable> LOST_MAIL_METALS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/metals"));
        public static final ResourceKey<LootTable> LOST_MAIL_TOOLS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/tools"));
        public static final ResourceKey<LootTable> LOST_MAIL_WEAPONS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/weapons"));
        public static final ResourceKey<LootTable> LOST_MAIL_VALUABLES =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/lost_mail/valuables"));

        public static final ResourceKey<LootTable> NETHER_LOST_MAIL =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("packages/nether_lost_mail"));

        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_STORAGE =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/storage"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_STORAGE_MAIL =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/storage_mail"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_STORAGE_MATERIALS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/storage_materials"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_STORAGE_STAMPS =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/storage_stamps"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_MANUFACTORY =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/manufactory"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_DISPATCHERY =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/dispatchery"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_CONSTRUCTION =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/collapsed_mail_hub/construction"));
        public static final ResourceKey<LootTable> COLLAPSED_MAIL_HUB_DOCK_NOTE =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("letters/collapsed_mail_hub/dock_note"));

        public static final ResourceKey<LootTable> ABANDONED_MINESHAFT_INJECT =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/abandoned_mineshaft_inject"));
        public static final ResourceKey<LootTable> PILLAGER_OUTPOST_INJECT =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/pillager_outpost_inject"));
        public static final ResourceKey<LootTable> RUINED_PORTAL_INJECT =
              ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, Envelope.resource("chests/ruined_portal_inject"));
    }

    public static class Tags {
        public static class Blocks {
            public static final TagKey<Block> PIGEONS_SPAWNABLE_ON =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("pigeons_spawnable_on"));
            public static final TagKey<Block> PIGEONS_PERCHABLE_ON =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("pigeons_perchable_on"));
            public static final TagKey<Block> PIGEONHOLES =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("pigeonholes"));
            public static final TagKey<Block> PIGEONHOLES_THAT_BURN =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("pigeonholes_that_burn"));
            public static final TagKey<Block> BURNING =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("burning"));
            public static final TagKey<Block> DOVECOTE_PLAINS_REPLACEABLE =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("dovecote_plains_replaceable"));
            public static final TagKey<Block> DOVECOTE_SAVANNA_REPLACEABLE =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("dovecote_savanna_replaceable"));
            public static final TagKey<Block> DOVECOTE_TAIGA_REPLACEABLE =
                  TagKey.create(net.minecraft.core.registries.Registries.BLOCK, resource("dovecote_taiga_replaceable"));
        }

        public static class Items {
            public static final TagKey<Item> PIGEON_FOOD =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("pigeon_food"));
            public static final TagKey<Item> BAT_FOOD =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("bat_food"));
            public static final TagKey<Item> COURIER_FOOD =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("courier_food"));

            public static final TagKey<Item> VILLAGER_FEEDING_PIGEON_FOOD_COMMON =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("villager_feeding_pigeon_food_common"));
            public static final TagKey<Item> VILLAGER_FEEDING_PIGEON_FOOD_UNCOMMON =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("villager_feeding_pigeon_food_uncommon"));
            public static final TagKey<Item> VILLAGER_FEEDING_PIGEON_FOOD_RARE =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("villager_feeding_pigeon_food_rare"));

            public static final TagKey<Item> PIGEONHOLES =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("pigeonholes"));
            public static final TagKey<Item> WASTE_SCOOPABLE =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("waste_scoopable"));

            public static final TagKey<Item> LETTERS =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("letters"));
            public static final TagKey<Item> PACKAGES =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("packages"));
            public static final TagKey<Item> SEAL_STAMPS =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("seal_stamps"));
            public static final TagKey<Item> REGULAR_SEAL_STAMPS =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("regular_seal_stamps"));
            public static final TagKey<Item> MAILABLE =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("mailable"));
            public static final TagKey<Item> CANNOT_BE_PACKAGED =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("cannot_be_packaged"));
            public static final TagKey<Item> CANNOT_BE_USED_AS_PAYBACK =
                  TagKey.create(net.minecraft.core.registries.Registries.ITEM, resource("cannot_be_used_as_payback"));
        }

        public static class EntityTypes {
            public static final TagKey<EntityType<?>> PIGEONHOLE_INHABITORS =
                  TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, resource("pigeonhole_inhabitors"));
            public static final TagKey<EntityType<?>> SPAWNS_ARCHIMEDES =
                  TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, resource("spawns_archimedes"));
        }

        public static class DamageTypes {
            public static final TagKey<DamageType> BYPASSES_COURIER_DELIVERY_EVASION =
                  TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, resource("bypasses_courier_delivery_evasion"));
            public static final TagKey<DamageType> SPAWNS_ARCHIMEDES =
                  TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, resource("spawns_archimedes"));
        }

        public static class Biomes {
            public static final TagKey<Biome> ALLOWS_PIGEON_SPAWNS =
                  TagKey.create(net.minecraft.core.registries.Registries.BIOME, resource("allows_pigeon_spawns"));
            public static final TagKey<Biome> ALLOWS_CHARRED_PIGEON_SPAWNS =
                  TagKey.create(net.minecraft.core.registries.Registries.BIOME, resource("allows_charred_pigeon_spawns"));

            public static final TagKey<Biome> SPAWNS_PASSENGER_PIGEONS =
                  TagKey.create(net.minecraft.core.registries.Registries.BIOME, resource("spawns_passenger_pigeons"));
        }

        public static class Structures {
            public static final TagKey<Structure> DOVECOTE =
                  TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, resource("dovecote"));
            public static final TagKey<Structure> PIGEONS_SPAWN_IN =
                  TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, resource("pigeons_spawn_in"));
            public static final TagKey<Structure> ON_COLLAPSED_MAIL_HUB_EXPLORER_MAPS =
                  TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE, resource("on_collapsed_mail_hub_explorer_maps"));
        }

        public static class SealImpressions {
            public static final TagKey<SealSymbol> SPECIAL =
                  TagKey.create(Registries.SEAL_SYMBOL, resource("special"));
            public static final TagKey<SealSymbol> TOOLS =
                  TagKey.create(Registries.SEAL_SYMBOL, resource("tools"));
        }

        public static class ServiceAddresses {
            public static final TagKey<ServiceAddressDefinition> HIDDEN =
                  TagKey.create(Registries.SERVICE_ADDRESS_DEFINITION, resource("hidden"));
        }
    }

    public static class ArgumentTypes {
        public static final Supplier<ArgumentTypeInfo<AddressArgument, SingletonArgumentInfo<AddressArgument>.Template>> ADDRESS =
              REGISTRAR.commandArgumentType("address", AddressArgument.class, SingletonArgumentInfo.contextFree(AddressArgument::all));
        public static final Supplier<ArgumentTypeInfo<SealLockArgument, SingletonArgumentInfo<SealLockArgument>.Template>> SEAL_LOCK =
              REGISTRAR.commandArgumentType("seal_lock", SealLockArgument.class, SingletonArgumentInfo.contextFree(SealLockArgument::new));

        public static void init() {
        }
    }

    public static class Registries {
        public static final ResourceKey<Registry<PigeonVariant>> PIGEON_VARIANT =
              ResourceKey.createRegistryKey(resource("pigeon_variant"));

        public static final ResourceKey<Registry<ServiceAddressDefinition>> SERVICE_ADDRESS_DEFINITION =
              ResourceKey.createRegistryKey(resource("service_address"));

        public static final ResourceKey<Registry<SealMaterial>> SEAL_MATERIAL =
              ResourceKey.createRegistryKey(resource("seal_material"));
        public static final ResourceKey<Registry<SealSymbol>> SEAL_SYMBOL =
              ResourceKey.createRegistryKey(resource("seal_symbol"));
    }

    public static class BuggerData {
        public static final MailServiceBuggerData MAIL_SERVICE = new MailServiceBuggerData();

        public static final EntityData<PigeonholeHandler> PIGEON_PIGEONHOLE_HANDLER =
              new EntityData<>(resource("pigeon_pigeonhole_handler"), PigeonholeHandler.CODEC)
                    .handle(((entity, handler) -> {
                        if (entity instanceof Pigeon pigeon) {
                            pigeon.setPigeonholeHandler(handler);
                        }
                    }));

        public static final EntityData<MailboxHandler> COURIER_MAILBOX_HANDLER =
              new EntityData<>(resource("courier_mailbox_handler"), MailboxHandler.CODEC)
                    .handle(((entity, handler) -> {
                        if (entity instanceof PhysicalCourier courier) {
                            courier.setMailboxHandler(handler);
                        }
                    }));

        public static final OptionalEntityData<Delivery> COURIER_DELIVERY =
              new OptionalEntityData<>(resource("courier_delivery"), Delivery.CODEC)
                    .handle((entity, delivery) -> {
                        if (entity instanceof PhysicalCourier courier) {
                            courier.setDelivery(delivery.orElse(null));
                        }
                    });

        public static void init() {
        }
    }
}
