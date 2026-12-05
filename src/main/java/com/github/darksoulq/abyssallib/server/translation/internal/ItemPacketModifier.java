package com.github.darksoulq.abyssallib.server.translation.internal;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.common.reflection.Reflect;
import com.github.darksoulq.abyssallib.common.reflection.ReflectField;
import com.github.darksoulq.abyssallib.server.scheduler.Clock;
import com.github.darksoulq.abyssallib.server.translation.ClientItemModifier;
import com.github.darksoulq.abyssallib.server.translation.ItemTranslationContext;
import com.github.darksoulq.abyssallib.server.translation.ServerTranslator;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.datafixers.util.Pair;
import io.papermc.paper.adventure.PaperAdventure;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.dialog.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.scores.Objective;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class ItemPacketModifier {
    private static final Map<UUID, Map<Integer, Integer>> TRANSLATION_STATES = new ConcurrentHashMap<>();

    private static final Cache<UUID, ItemStack> ORIGINAL_ITEMS = CacheBuilder.newBuilder()
        .maximumSize(20000)
        .expireAfterAccess(Duration.of(2, ChronoUnit.HOURS))
        .build();
    private static final Cache<ItemStack, UUID> ITEM_UUID_CACHE = CacheBuilder.newBuilder()
        .weakKeys()
        .build();

    private static final Map<Class<?>, List<ReflectField<net.minecraft.network.chat.Component>>> BOSS_EVENT_COMPONENT_FIELDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, List<ReflectField<Object>>> BOSS_EVENT_INNER_FIELDS = new ConcurrentHashMap<>();

    private static final Pattern LANG_PATTERN = Pattern.compile("<(?:lang|tr|translate):([^>]+)>");
    private static final Pattern LANG_OR_PATTERN = Pattern.compile("<(?:lang_or|tr_or|translate_or):([^:]+):([^>]+)>");
    private static final List<ClientItemModifier> MODIFIERS = new ArrayList<>();

    public static void registerModifier(ClientItemModifier modifier) {
        MODIFIERS.add(modifier);
    }

    public static void clearState(Player player) {
        if (player != null) {
            TRANSLATION_STATES.remove(player.getUniqueId());
        }
    }

    public static void startUpdater() {
        AbyssalLib.SCHEDULER.schedule(() -> {
            TRANSLATION_STATES.keySet().removeIf(uuid -> Bukkit.getPlayer(uuid) == null);
            boolean hasModifiers = !MODIFIERS.isEmpty();

            for (Player player : Bukkit.getOnlinePlayers()) {
                GameMode gm = player.getGameMode();
                if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) {
                    clearState(player);
                    continue;
                }

                ServerPlayer sp = ((CraftPlayer) player).getHandle();
                AbstractContainerMenu menu = sp.containerMenu;
                Map<Integer, Integer> states = TRANSLATION_STATES.computeIfAbsent(player.getUniqueId(), k -> new ConcurrentHashMap<>());
                int selectedSlot = sp.getInventory().getSelectedSlot();

                for (int i = 0; i < menu.slots.size(); i++) {
                    Slot slot = menu.slots.get(i);

                    if (slot.container == sp.getInventory() && slot.getContainerSlot() == selectedSlot) {
                        continue;
                    }

                    if (slot.hasItem()) {
                        ItemStack original = slot.getItem();
                        if (!hasModifiers && isPlainItem(original)) {
                            states.remove(i);
                            continue;
                        }

                        ItemStack processed = processItemSend(original, player);

                        int currentState = getTranslationState(processed);
                        Integer lastState = states.get(i);

                        if (lastState == null || currentState != lastState) {
                            states.put(i, currentState);
                            sp.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId, menu.getStateId(), i, processed));
                        }
                    } else {
                        Integer removed = states.remove(i);
                        if (removed != null) {
                            sp.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId, menu.getStateId(), i, ItemStack.EMPTY));
                        }
                    }
                }

                ItemStack carried = menu.getCarried();
                if (!carried.isEmpty()) {
                    if (!hasModifiers && isPlainItem(carried)) {
                        states.remove(-1);
                        continue;
                    }

                    ItemStack processedCarried = processItemSend(carried, player);

                    int currentState = getTranslationState(processedCarried);
                    Integer lastState = states.get(-1);

                    if (lastState == null || currentState != lastState) {
                        states.put(-1, currentState);
                        sp.connection.send(new ClientboundSetCursorItemPacket(processedCarried));
                    }
                } else {
                    Integer removed = states.remove(-1);
                    if (removed != null) {
                        sp.connection.send(new ClientboundSetCursorItemPacket(ItemStack.EMPTY));
                    }
                }
            }
        }).after(AbyssalLib.CONFIG.features.serverTranslationTickDelay.get(), Clock.TICKS).repeatEvery(AbyssalLib.CONFIG.features.serverTranslationTickDelay.get(), Clock.TICKS);
    }

    private static boolean isPlainItem(ItemStack stack) {
        if (stack.get(DataComponents.CUSTOM_NAME) != null) return false;
        if (stack.get(DataComponents.ITEM_NAME) != null) return false;
        if (stack.get(DataComponents.LORE) != null) return false;
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData == null || (!customData.contains("OriginalItemId") && !customData.contains("OriginalItem"));
    }

    private static int getTranslationState(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        int hash = 1;
        net.minecraft.network.chat.Component customName = stack.get(DataComponents.CUSTOM_NAME);
        if (customName != null) hash = 31 * hash + customName.hashCode();

        net.minecraft.network.chat.Component itemName = stack.get(DataComponents.ITEM_NAME);
        if (itemName != null) hash = 31 * hash + itemName.hashCode();

        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) hash = 31 * hash + lore.hashCode();

        return hash;
    }

    public static Packet<?> processSend(Packet<?> packet, Player player) {
        return switch (packet) {
            case ClientboundBundlePacket p -> handleBundle(p, player);
            case ClientboundContainerSetSlotPacket p -> handleSlot(p, player);
            case ClientboundContainerSetContentPacket p -> handleContent(p, player);
            case ClientboundSetCursorItemPacket p -> handleCursorItem(p, player);
            case ClientboundSetEntityDataPacket p -> handleEntityData(p, player);
            case ClientboundSetEquipmentPacket p -> handleEquipment(p, player);
            case ClientboundMerchantOffersPacket p -> handleMerchantOffers(p, player);
            case ClientboundShowDialogPacket p -> handleShowDialog(p, player);
            case ClientboundSystemChatPacket p -> handleSystemChat(p, player);
            case ClientboundPlayerChatPacket p -> handlePlayerChat(p, player);
            case ClientboundDisguisedChatPacket p -> handleDisguisedChat(p, player);
            case ClientboundSetActionBarTextPacket p -> handleActionBar(p, player);
            case ClientboundSetTitleTextPacket p -> handleTitle(p, player);
            case ClientboundSetSubtitleTextPacket p -> handleSubtitle(p, player);
            case ClientboundTabListPacket p -> handleTabList(p, player);
            case ClientboundOpenScreenPacket p -> handleOpenScreen(p, player);
            case ClientboundSetObjectivePacket p -> handleObjective(p, player);
            case ClientboundBossEventPacket p -> handleBossEvent(p, player);
            default -> packet;
        };
    }

    public static Packet<?> processReceive(Packet<?> packet, Player player) {
        if (packet instanceof ServerboundSetCreativeModeSlotPacket p) {
            return handleCreativeSlot(p, player);
        }
        return packet;
    }

    private static Packet<?> handleCursorItem(ClientboundSetCursorItemPacket packet, Player player) {
        ItemStack processed = processItemSend(packet.contents(), player);
        if (processed != packet.contents()) {
            return new ClientboundSetCursorItemPacket(processed);
        }
        return packet;
    }

    @SuppressWarnings("unchecked")
    private static Packet<?> handleBundle(ClientboundBundlePacket packet, Player player) {
        List<Packet<? super ClientGamePacketListener>> subPackets = new ArrayList<>();
        boolean changed = false;

        List<Packet<? super ClientGamePacketListener>> safeIter = new ArrayList<>();
        try {
            packet.subPackets().forEach(safeIter::add);
        } catch (ConcurrentModificationException e) {
            return packet;
        }

        for (Packet<? super ClientGamePacketListener> sub : safeIter) {
            Packet<?> processed = processSend(sub, player);
            subPackets.add((Packet<? super ClientGamePacketListener>) processed);
            if (processed != sub) changed = true;
        }

        if (!changed) return packet;
        return new ClientboundBundlePacket(subPackets);
    }

    private static Packet<?> handleSystemChat(ClientboundSystemChatPacket packet, Player player) {
        return new ClientboundSystemChatPacket(translateNMS(packet.content(), player), packet.overlay());
    }

    private static Packet<?> handlePlayerChat(ClientboundPlayerChatPacket packet, Player player) {
        //? if >26.2 {
        Optional<net.minecraft.network.chat.Component> content = packet.unsignedContent();
        if (content.isEmpty()) {
            content = Optional.of(net.minecraft.network.chat.Component.literal(packet.body().content()));
        }
        //?} else {
        /*net.minecraft.network.chat.Component content = packet.unsignedContent();
        if (content == null) {
            content = net.minecraft.network.chat.Component.literal(packet.body().content());
        }
        *///?}

        ChatType.Bound chatType = packet.chatType();
        ChatType.Bound translatedChatType = new ChatType.Bound(
            chatType.chatType(),
            translateNMS(chatType.name(), player),
            chatType.targetName().map(c -> translateNMS(c, player))
        );

        return new ClientboundPlayerChatPacket(
            packet.globalIndex(),
            packet.sender(),
            packet.index(),
            packet.signature(),
            packet.body(),
            //? if <=26.2 {
            /*translateNMS(content, player),
             *///?} else
            Optional.of(translateNMS(content.get(), player)),
            packet.filterMask(),
            translatedChatType
        );
    }

    private static Packet<?> handleDisguisedChat(ClientboundDisguisedChatPacket packet, Player player) {
        ChatType.Bound chatType = packet.chatType();
        ChatType.Bound translatedChatType = new ChatType.Bound(
            chatType.chatType(),
            translateNMS(chatType.name(), player),
            chatType.targetName().map(c -> translateNMS(c, player))
        );

        return new ClientboundDisguisedChatPacket(
            translateNMS(packet.message(), player),
            translatedChatType
        );
    }

    private static Packet<?> handleActionBar(ClientboundSetActionBarTextPacket packet, Player player) {
        return new ClientboundSetActionBarTextPacket(translateNMS(packet.text(), player));
    }

    private static Packet<?> handleTitle(ClientboundSetTitleTextPacket packet, Player player) {
        return new ClientboundSetTitleTextPacket(translateNMS(packet.text(), player));
    }

    private static Packet<?> handleSubtitle(ClientboundSetSubtitleTextPacket packet, Player player) {
        return new ClientboundSetSubtitleTextPacket(translateNMS(packet.text(), player));
    }

    private static Packet<?> handleTabList(ClientboundTabListPacket packet, Player player) {
        return new ClientboundTabListPacket(translateNMS(packet.header(), player), translateNMS(packet.footer(), player));
    }

    private static Packet<?> handleOpenScreen(ClientboundOpenScreenPacket packet, Player player) {
        return new ClientboundOpenScreenPacket(packet.getContainerId(), packet.getType(), translateNMS(packet.getTitle(), player));
    }

    private static Packet<?> handleObjective(ClientboundSetObjectivePacket packet, Player player) {
        Objective dummy = new Objective(
            null,
            packet.getObjectiveName(),
            null,
            translateNMS(packet.getDisplayName(), player),
            packet.getRenderType(),
            false,
            packet.getNumberFormat().orElse(null)
        );
        return new ClientboundSetObjectivePacket(dummy, packet.getMethod());
    }

    private static List<ReflectField<net.minecraft.network.chat.Component>> getComponentFields(Class<?> clazz) {
        return BOSS_EVENT_COMPONENT_FIELDS.computeIfAbsent(clazz, c -> {
            List<ReflectField<net.minecraft.network.chat.Component>> result = new ArrayList<>();
            for (ReflectField<?> field : Reflect.of(c).fields()) {
                if (net.minecraft.network.chat.Component.class.isAssignableFrom(field.getType())) {
                    result.add(field.accessible().unchecked());
                }
            }
            return result;
        });
    }

    private static List<ReflectField<Object>> getInnerFields(Class<?> clazz) {
        return BOSS_EVENT_INNER_FIELDS.computeIfAbsent(clazz, c -> {
            List<ReflectField<Object>> result = new ArrayList<>();
            for (ReflectField<?> field : Reflect.of(c).fields()) {
                Class<?> type = field.getType();
                if (!net.minecraft.network.chat.Component.class.isAssignableFrom(type)
                    && !type.isPrimitive()
                    && !type.getName().startsWith("java.lang.")) {
                    result.add(field.accessible().unchecked());
                }
            }
            return result;
        });
    }

    private static Packet<?> handleBossEvent(ClientboundBossEventPacket packet, Player player) {
        Class<?> packetClass = packet.getClass();

        for (ReflectField<net.minecraft.network.chat.Component> field : getComponentFields(packetClass)) {
            net.minecraft.network.chat.Component comp = field.get(packet).getOrNull();
            if (comp != null) {
                net.minecraft.network.chat.Component translated = translateNMS(comp, player);
                if (translated != comp) {
                    field.set(packet, translated);
                }
            }
        }

        for (ReflectField<Object> field : getInnerFields(packetClass)) {
            Object innerObj = field.get(packet).getOrNull();
            if (innerObj != null) {
                for (ReflectField<net.minecraft.network.chat.Component> innerField : getComponentFields(innerObj.getClass())) {
                    net.minecraft.network.chat.Component innerComp = innerField.get(innerObj).getOrNull();
                    if (innerComp != null) {
                        net.minecraft.network.chat.Component translated = translateNMS(innerComp, player);
                        if (translated != innerComp) {
                            innerField.set(innerObj, translated);
                        }
                    }
                }
            }
        }

        return packet;
    }

    private static Packet<?> handleShowDialog(ClientboundShowDialogPacket packet, Player player) {
        Dialog original = packet.dialog().value();
        Dialog translated = translateDialog(original, player);
        if (original == translated) return packet;
        return new ClientboundShowDialogPacket(Holder.direct(translated));
    }

    private static Dialog translateDialog(Dialog dialog, Player player) {
        if (dialog instanceof NoticeDialog(CommonDialogData common, ActionButton action)) {
            return new NoticeDialog(translateCommonDialogData(common, player), translateActionButton(action, player));
        } else if (dialog instanceof ConfirmationDialog(
            CommonDialogData common, ActionButton yesButton, ActionButton noButton
        )) {
            return new ConfirmationDialog(translateCommonDialogData(common, player), translateActionButton(yesButton, player), translateActionButton(noButton, player));
        } else if (dialog instanceof DialogListDialog(
            CommonDialogData common, HolderSet<Dialog> dialogs, Optional<ActionButton> exitAction, int columns,
            int buttonWidth
        )) {
            List<Holder<Dialog>> newDialogs = new ArrayList<>();
            for (Holder<Dialog> h : dialogs) {
                newDialogs.add(Holder.direct(translateDialog(h.value(), player)));
            }
            return new DialogListDialog(translateCommonDialogData(common, player), HolderSet.direct(newDialogs), exitAction.map(a -> translateActionButton(a, player)), columns, buttonWidth);
        } else if (dialog instanceof MultiActionDialog(
            CommonDialogData common, List<ActionButton> actions, Optional<ActionButton> exitAction, int columns
        )) {
            List<ActionButton> newActions = actions.stream().map(a -> translateActionButton(a, player)).toList();
            return new MultiActionDialog(translateCommonDialogData(common, player), newActions, exitAction.map(a -> translateActionButton(a, player)), columns);
        } else if (dialog instanceof ServerLinksDialog(
            CommonDialogData common, Optional<ActionButton> exitAction, int columns, int buttonWidth
        )) {
            return new ServerLinksDialog(translateCommonDialogData(common, player), exitAction.map(a -> translateActionButton(a, player)), columns, buttonWidth);
        }
        return dialog;
    }

    private static CommonDialogData translateCommonDialogData(CommonDialogData data, Player player) {
        return new CommonDialogData(
            translateNMS(data.title(), player),
            data.externalTitle().map(c -> translateNMS(c, player)),
            data.canCloseWithEscape(),
            data.pause(),
            data.afterAction(),
            data.body(),
            data.inputs()
        );
    }

    private static CommonButtonData translateCommonButtonData(CommonButtonData data, Player player) {
        return new CommonButtonData(
            translateNMS(data.label(), player),
            data.width()
        );
    }

    private static ActionButton translateActionButton(ActionButton button, Player player) {
        return new ActionButton(translateCommonButtonData(button.button(), player), button.action());
    }

    private static Packet<?> handleSlot(ClientboundContainerSetSlotPacket packet, Player player) {
        ItemStack processed = processItemSend(packet.getItem(), player);
        if (processed != packet.getItem()) {
            return new ClientboundContainerSetSlotPacket(packet.getContainerId(), packet.getStateId(), packet.getSlot(), processed);
        }
        return packet;
    }

    private static Packet<?> handleContent(ClientboundContainerSetContentPacket packet, Player player) {
        List<ItemStack> originalItems = packet.items();
        NonNullList<ItemStack> translatedItems = NonNullList.withSize(originalItems.size(), ItemStack.EMPTY);
        boolean changed = false;

        for (int i = 0; i < originalItems.size(); i++) {
            ItemStack stack = originalItems.get(i);
            ItemStack processed = processItemSend(stack, player);
            if (processed != stack) changed = true;
            translatedItems.set(i, processed);
        }

        ItemStack carried = packet.carriedItem();
        ItemStack processedCarried = processItemSend(carried, player);
        if (processedCarried != carried) changed = true;

        if (!changed) return packet;
        return new ClientboundContainerSetContentPacket(packet.containerId(), packet.stateId(), translatedItems, processedCarried);
    }

    @SuppressWarnings("unchecked")
    private static Packet<?> handleEntityData(ClientboundSetEntityDataPacket packet, Player player) {
        List<SynchedEntityData.DataValue<?>> packed = packet.packedItems();
        List<SynchedEntityData.DataValue<?>> newValues = new ArrayList<>(packed.size());
        boolean modified = false;

        for (SynchedEntityData.DataValue<?> entry : packed) {
            Object val = entry.value();
            switch (val) {
                case
                    Optional<?> opt when opt.isPresent() && opt.get() instanceof net.minecraft.network.chat.Component c -> {
                    net.minecraft.network.chat.Component translated = translateNMS(c, player);
                    if (translated != c) {
                        EntityDataSerializer<Optional<net.minecraft.network.chat.Component>> serializer = (EntityDataSerializer<Optional<net.minecraft.network.chat.Component>>) entry.serializer();
                        newValues.add(new SynchedEntityData.DataValue<>(entry.id(), serializer, Optional.of(translated)));
                        modified = true;
                    } else {
                        newValues.add(entry);
                    }
                }
                case net.minecraft.network.chat.Component c -> {
                    net.minecraft.network.chat.Component translated = translateNMS(c, player);
                    if (translated != c) {
                        EntityDataSerializer<net.minecraft.network.chat.Component> serializer = (EntityDataSerializer<net.minecraft.network.chat.Component>) entry.serializer();
                        newValues.add(new SynchedEntityData.DataValue<>(entry.id(), serializer, translated));
                        modified = true;
                    } else {
                        newValues.add(entry);
                    }
                }
                case ItemStack stack -> {
                    ItemStack processed = processItemSend(stack, player);
                    if (processed != stack) {
                        EntityDataSerializer<ItemStack> serializer = (EntityDataSerializer<ItemStack>) entry.serializer();
                        newValues.add(new SynchedEntityData.DataValue<>(entry.id(), serializer, processed));
                        modified = true;
                    } else {
                        newValues.add(entry);
                    }
                }
                default -> newValues.add(entry);
            }
        }

        if (!modified) return packet;
        return new ClientboundSetEntityDataPacket(packet.id(), newValues);
    }

    private static Packet<?> handleEquipment(ClientboundSetEquipmentPacket packet, Player player) {
        List<Pair<EquipmentSlot, ItemStack>> slots = packet.getSlots();
        List<Pair<EquipmentSlot, ItemStack>> newSlots = new ArrayList<>(slots.size());
        boolean changed = false;

        for (var pair : slots) {
            ItemStack processed = processItemSend(pair.getSecond(), player);
            if (processed != pair.getSecond()) changed = true;
            newSlots.add(Pair.of(pair.getFirst(), processed));
        }

        if (!changed) return packet;
        return new ClientboundSetEquipmentPacket(packet.getEntity(), newSlots);
    }

    private static Packet<?> handleMerchantOffers(ClientboundMerchantOffersPacket packet, Player player) {
        MerchantOffers original = packet.getOffers();
        MerchantOffers copy = new MerchantOffers();
        boolean changed = false;

        for (MerchantOffer offer : original) {
            ItemStack result = processItemSend(offer.getResult(), player);

            if (result != offer.getResult()) changed = true;

            MerchantOffer newOffer = new MerchantOffer(
                offer.getItemCostA(), offer.getItemCostB(), result,
                offer.getUses(), offer.getMaxUses(), offer.getXp(),
                offer.getSpecialPriceDiff(), offer.getDemand(), offer.ignoreDiscounts, offer.asBukkit()
            );
            newOffer.priceMultiplier = offer.priceMultiplier;
            newOffer.rewardExp = offer.rewardExp;
            copy.add(newOffer);
        }

        if (!changed) return packet;
        return new ClientboundMerchantOffersPacket(packet.getContainerId(), copy, packet.getVillagerLevel(), packet.getVillagerXp(), packet.showProgress(), packet.canRestock());
    }

    private static Packet<?> handleCreativeSlot(ServerboundSetCreativeModeSlotPacket packet, Player player) {
        ItemStack item = packet.itemStack();
        ItemStack untranslated = untranslateItem(item, player);
        if (untranslated != item) {
            return new ServerboundSetCreativeModeSlotPacket(packet.slotNum(), untranslated);
        }
        return packet;
    }

    private static ItemStack processItemSend(ItemStack stack, Player player) {
        if (stack == null || stack.isEmpty()) return stack;

        ItemStack untranslated = untranslateItem(stack, player);
        boolean wasUntranslated = (untranslated != stack);

        net.minecraft.network.chat.Component customName = untranslated.get(DataComponents.CUSTOM_NAME);
        net.minecraft.network.chat.Component itemName = untranslated.get(DataComponents.ITEM_NAME);
        ItemLore lore = untranslated.get(DataComponents.LORE);

        if (MODIFIERS.isEmpty() && customName == null && itemName == null && lore == null) {
            return wasUntranslated ? untranslated : stack;
        }

        ItemStack workingCopy = null;
        org.bukkit.inventory.ItemStack bukkitStack;
        boolean modified = false;

        if (!MODIFIERS.isEmpty()) {
            workingCopy = untranslated.copy();
            //? if <=26.2 {
            /*bukkitStack = CraftItemStack.asCraftMirror(workingCopy);
             *///?} else
            bukkitStack = CraftItemStack.asBukkitMirror(workingCopy);

            for (ClientItemModifier modifier : MODIFIERS) {
                if (modifier.modify(bukkitStack, player)) {
                    modified = true;
                }
            }

            if (modified) {
                customName = workingCopy.get(DataComponents.CUSTOM_NAME);
                itemName = workingCopy.get(DataComponents.ITEM_NAME);
                lore = workingCopy.get(DataComponents.LORE);
            }
        } else {
            //? if <=26.2 {
            /*bukkitStack = CraftItemStack.asCraftMirror(untranslated);
             *///?} else
            bukkitStack = CraftItemStack.asBukkitMirror(untranslated);
        }

        boolean needsTranslation = false;

        net.minecraft.network.chat.Component translatedCustomName = customName;
        if (customName != null) {
            translatedCustomName = translateItemNMS(customName, player, bukkitStack, ItemTranslationContext.CUSTOM_NAME);
            if (translatedCustomName != customName) {
                needsTranslation = true;
            }
        }

        net.minecraft.network.chat.Component translatedItemName = itemName;
        if (itemName != null) {
            translatedItemName = translateItemNMS(itemName, player, bukkitStack, ItemTranslationContext.NAME);
            if (translatedItemName != itemName) {
                needsTranslation = true;
            }
        }

        List<net.minecraft.network.chat.Component> translatedLines = null;
        boolean loreChanged = false;
        if (lore != null) {
            List<net.minecraft.network.chat.Component> originalLines = lore.lines();
            if (!originalLines.isEmpty()) {
                translatedLines = new ArrayList<>(originalLines.size());
                for (net.minecraft.network.chat.Component line : originalLines) {
                    net.minecraft.network.chat.Component translatedLine = translateItemNMS(line, player, bukkitStack, ItemTranslationContext.LORE);
                    translatedLines.add(translatedLine);
                    if (translatedLine != line) {
                        loreChanged = true;
                    }
                }
                if (loreChanged) {
                    needsTranslation = true;
                }
            }
        }

        if (modified || needsTranslation) {
            if (workingCopy == null) {
                workingCopy = untranslated.copy();
            }
            if (translatedCustomName != customName) {
                workingCopy.set(DataComponents.CUSTOM_NAME, translatedCustomName);
            }
            if (translatedItemName != itemName) {
                workingCopy.set(DataComponents.ITEM_NAME, translatedItemName);
            }
            if (loreChanged) {
                workingCopy.set(DataComponents.LORE, new ItemLore(translatedLines));
            }

            CustomData existing = workingCopy.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            CompoundTag rootTag = existing.copyTag();

            UUID id = ITEM_UUID_CACHE.getIfPresent(untranslated);
            if (id == null) {
                id = UUID.randomUUID();
                ITEM_UUID_CACHE.put(untranslated, id);
                ORIGINAL_ITEMS.put(id, untranslated.copy());
            }

            rootTag.putString("OriginalItemId", id.toString());
            rootTag.remove("OriginalItem");

            workingCopy.set(DataComponents.CUSTOM_DATA, CustomData.of(rootTag));
            return workingCopy;
        }

        return wasUntranslated ? untranslated : stack;
    }

    private static ItemStack untranslateItem(ItemStack stack, Player player) {
        if (stack == null || stack.isEmpty()) return stack;

        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return stack;

        boolean hasId = customData.contains("OriginalItemId");
        boolean hasLegacy = !hasId && customData.contains("OriginalItem");
        if (!hasId && !hasLegacy) return stack;

        CompoundTag rootTag = customData.copyTag();

        if (hasId) {
            Optional<String> idOpt = rootTag.getString("OriginalItemId");
            if (idOpt.isPresent()) {
                try {
                    UUID id = UUID.fromString(idOpt.get());
                    ItemStack original = ORIGINAL_ITEMS.getIfPresent(id);
                    if (original != null) {
                        ItemStack restored = original.copy();
                        restored.setCount(stack.getCount());
                        return restored;
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        } else {
            Optional<byte[]> optBytes = rootTag.getByteArray("OriginalItem");
            if (optBytes.isPresent() && optBytes.get().length > 0) {
                try {
                    org.bukkit.inventory.ItemStack restoredBukkit = org.bukkit.inventory.ItemStack.deserializeBytes(optBytes.get());
                    ItemStack restored = CraftItemStack.asNMSCopy(restoredBukkit);
                    restored.setCount(stack.getCount());
                    return restored;
                } catch (Exception ignored) {
                }
            }
        }

        return stack;
    }

    private static boolean containsTagChar(Component component) {
        if (component instanceof TextComponent tc && tc.content().indexOf('<') >= 0) {
            return true;
        }
        if (component instanceof TranslatableComponent tr) {
            for (TranslationArgument arg : tr.arguments()) {
                if (arg.value() instanceof Component comp && containsTagChar(comp)) {
                    return true;
                }
            }
        }
        for (Component child : component.children()) {
            if (containsTagChar(child)) {
                return true;
            }
        }
        return false;
    }

    private static Component preProcessTags(Component component) {
        if (!containsTagChar(component)) return component;
        return component
            .replaceText(b -> b.match(LANG_PATTERN)
                .replacement((match, ignored) -> Component.translatable(match.group(1))))
            .replaceText(b -> b.match(LANG_OR_PATTERN)
                .replacement((match, ignored) -> Component.translatable(match.group(1)).fallback(match.group(2))));
    }

    public static net.minecraft.network.chat.Component translateItemNMS(net.minecraft.network.chat.Component vanilla, Player player, ItemStack stack, ItemTranslationContext context) {
        if (vanilla == null) return null;
        //? if <=26.2 {
        /*org.bukkit.inventory.ItemStack bukkitStack = CraftItemStack.asCraftMirror(stack);
         *///?} else
        org.bukkit.inventory.ItemStack bukkitStack = CraftItemStack.asBukkitMirror(stack);
        return translateItemNMS(vanilla, player, bukkitStack, context);
    }

    private static net.minecraft.network.chat.Component translateItemNMS(net.minecraft.network.chat.Component vanilla, Player player, org.bukkit.inventory.ItemStack bukkitStack, ItemTranslationContext context) {
        if (vanilla == null) return null;
        Component original = PaperAdventure.asAdventure(vanilla);
        Component adventure = preProcessTags(original);
        Component translated = ServerTranslator.translateItemComponent(adventure, player, bukkitStack, context);
        if (translated.equals(original)) return vanilla;
        return PaperAdventure.asVanilla(translated);
    }

    public static net.minecraft.network.chat.Component translateNMS(net.minecraft.network.chat.Component vanilla, Player player) {
        if (vanilla == null) return null;
        Component original = PaperAdventure.asAdventure(vanilla);
        Component adventure = preProcessTags(original);
        Component translated = ServerTranslator.translate(adventure, player);
        if (translated.equals(original)) return vanilla;
        return PaperAdventure.asVanilla(translated);
    }
}