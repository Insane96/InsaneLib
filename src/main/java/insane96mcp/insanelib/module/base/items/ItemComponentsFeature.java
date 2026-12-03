package insane96mcp.insanelib.module.base.items;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import insane96mcp.insanelib.InsaneLib;
import insane96mcp.insanelib.core.feature.Feature;
import insane96mcp.insanelib.core.feature.LoadFeature;
import insane96mcp.insanelib.core.feature.config.Config;
import insane96mcp.insanelib.network.message.ItemComponentsSyncMessage;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

import javax.annotation.Nullable;
import java.util.*;

@LoadFeature(description = "Allows modifying item data components via data packs", canBeDisabled = false)
public class ItemComponentsFeature extends Feature {

    @Config(description = "Vanilla limits max stack sizes to 99 for some reasons. This increases that limit to 1073741823 (half the max integer value, so that two stacks can be summed without overflowing). For items with stack > 99 the number showing the count is shrunk. Items with count > 999 will show 1k, 1m, 1b. Requires MC restart.")
    public static Boolean increaseStackLimit = true;
    @Config(description = "Always render the item stack count at a smaller scale, even when it's 99 or below")
    public static Boolean alwaysShrinkStackCount = false;
    @Config
    public static Boolean disableShrinkStackCount = false;

    /**
     * {@link #increaseStackLimit} as read the first time the config is loaded. Changing it while the game is running
     * isn't supported, as stacks over the new limit would fail to be saved and loaded.
     */
    @Nullable
    private static Boolean stackLimitIncreased = null;

    @Override
    public void readConfig(ModConfigEvent event) {
        super.readConfig(event);
        if (stackLimitIncreased == null)
            stackLimitIncreased = increaseStackLimit;
    }

    /**
     * Half of {@link Integer#MAX_VALUE}, as vanilla sums the counts of two stacks in an int when merging them
     * (e.g. {@code AbstractContainerMenu#moveItemStackTo}), which would overflow and delete the items
     */
    public static final int INCREASED_STACK_LIMIT = Integer.MAX_VALUE / 2;

    public static int getStackLimit() {
        boolean increased = stackLimitIncreased != null ? stackLimitIncreased : increaseStackLimit;
        return increased ? INCREASED_STACK_LIMIT : Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    /**
     * Replaces vanilla's {@code ExtraCodecs.intRange(min, 99)}. The max is checked on each decode/encode instead of being
     * baked in the codec, as the codecs are built while bootstrapping Minecraft, before the config is loaded.
     */
    public static Codec<Integer> stackSizeCodec(int min) {
        return Codec.INT.validate(value -> value >= min && value <= getStackLimit()
                ? DataResult.success(value)
                : DataResult.error(() -> "Value must be within range [" + min + ";" + getStackLimit() + "]: " + value));
    }

    /**
     * Default components are bound to the item holders after tags ({@link net.neoforged.neoforge.event.TagsUpdatedEvent}
     * fires before), so patches are computed here. Only the server computes them; clients receive them through
     * {@link ItemComponentsSyncMessage}.
     */
    @SubscribeEvent
    public void onDefaultComponentsBound(DefaultDataComponentsBoundEvent event) {
        if (event.getUpdateCause() != DefaultDataComponentsBoundEvent.UpdateCause.SERVER_DATA_LOAD) {
            // Remote clients bind components while joining, before receiving the patches: clear the ones of the previous server
            if (event.shouldUpdateStaticData()) {
                ItemComponentsReloadListener.PATCHED_COMPONENTS = Map.of();
                ItemComponentsReloadListener.SYNCED_PATCHES = Map.of();
            }
            return;
        }

        int affectedItems = recomputePatches();
        InsaneLib.LOGGER.info("ItemComponents: applied components to {} items", affectedItems);
    }

    /**
     * When the world is loaded default components are bound before the {@code MinecraftServer} exists, so before SERVER configs are
     * loaded: programmatic providers of SERVER features saw the default values (or the ones of the previous world).
     * SERVER configs are loaded right before this event. No sync needed, as no player is connected yet.
     * Low priority so that {@code JsonFeature}s of SERVER features have already re-read their jsons.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        int affectedItems = recomputePatches();
        InsaneLib.LOGGER.debug("ItemComponents: applied components to {} items after SERVER configs were loaded", affectedItems);
    }

    /**
     * Called by {@code ILModConfig} on the server thread when a SERVER config is reloaded while the server is running
     * (e.g. the file edited by hand), as programmatic providers may read its values. Clients are synced only if the
     * patches changed.
     */
    public static void onServerConfigReloaded(MinecraftServer server) {
        Map<Identifier, DataComponentPatch> previousPatches = ItemComponentsReloadListener.SYNCED_PATCHES;
        int affectedItems = recomputePatches();
        if (ItemComponentsReloadListener.SYNCED_PATCHES.equals(previousPatches))
            return;
        InsaneLib.LOGGER.info("ItemComponents: SERVER config reloaded, applied components to {} items", affectedItems);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            ItemComponentsSyncMessage.sync(ItemComponentsReloadListener.SYNCED_PATCHES, player);
    }

    /**
     * Replaces {@link ItemComponentsReloadListener#PATCHED_COMPONENTS} and {@link ItemComponentsReloadListener#SYNCED_PATCHES}
     * with the programmatic patches, the data pack definitions applied on top and finally the post processors.
     * @return the number of items patched
     */
    private static int recomputePatches() {
        HolderLookup.Provider registries = ItemComponentsReloadListener.registries;
        if (registries == null) {
            InsaneLib.LOGGER.error("ItemComponents: registries not available, skipping");
            return 0;
        }
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);

        // Collect merged components per item (higher priority wins per component type)
        Map<Item, Map<DataComponentType<?>, Object>> allComponents = new HashMap<>();
        Map<Item, Set<DataComponentType<?>>> allRemovals = new HashMap<>();

        // Seed with programmatic patches first (lowest priority — data pack definitions overwrite these)
        for (var provider : ItemComponentsReloadListener.PROGRAMMATIC_PROVIDERS) {
            Map<Item, DataComponentPatch> programmatic = new HashMap<>();
            provider.accept(registries, programmatic);

            for (Map.Entry<Item, DataComponentPatch> entry : programmatic.entrySet()) {
                Item item = entry.getKey();
                Map<DataComponentType<?>, Object> setMap = allComponents.computeIfAbsent(item, k -> new LinkedHashMap<>());
                Set<DataComponentType<?>> removeSet = allRemovals.computeIfAbsent(item, k -> new HashSet<>());
                entry.getValue().entrySet().forEach(e -> {
                    if (e.getValue().isPresent()) {
                        removeSet.remove(e.getKey());
                        setMap.put(e.getKey(), e.getValue().get());
                    } else {
                        setMap.remove(e.getKey());
                        removeSet.add(e.getKey());
                    }
                });
            }
        }

        if (ItemComponentsReloadListener.DEFINITIONS.isEmpty() && ItemComponentsReloadListener.POST_PROCESSORS.isEmpty() && allComponents.isEmpty() && allRemovals.isEmpty()) {
            ItemComponentsReloadListener.PATCHED_COMPONENTS = Map.of();
            ItemComponentsReloadListener.SYNCED_PATCHES = Map.of();
            return 0;
        }

        // Sort by priority ascending so higher priority definitions are applied last and win
        List<ItemComponent> sorted = new ArrayList<>(ItemComponentsReloadListener.DEFINITIONS);
        sorted.sort(Comparator.comparingInt(ItemComponent::priority));

        for (ItemComponent definition : sorted) {
            if (!definition.item().isValid()) {
                InsaneLib.LOGGER.warn("ItemComponents: item '{}' not found in registry, skipping", definition.item().toSerializedString());
                continue;
            }
            if (definition.componentsRaw().isEmpty() && definition.mergeComponentsRaw().isEmpty() && definition.removeComponents().isEmpty())
                continue;

            Map<DataComponentType<?>, Object> decoded = decodeComponents(definition.componentsRaw(), ops);

            for (Item item : BuiltInRegistries.ITEM) {
                if (!definition.item().matches(item))
                    continue;

                Map<DataComponentType<?>, Object> setMap = allComponents.computeIfAbsent(item, k -> new LinkedHashMap<>());
                Set<DataComponentType<?>> removeSet = allRemovals.computeIfAbsent(item, k -> new HashSet<>());

                // Set operations: remove from removals, add to set map (last wins)
                decoded.forEach((type, value) -> {
                    removeSet.remove(type);
                    setMap.put(type, value);
                });

                // Remove operations: remove from set map, add to removals (last wins)
                for (Identifier id : definition.removeComponents()) {
                    DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
                    if (type == null) {
                        InsaneLib.LOGGER.warn("ItemComponents: unknown component type '{}' in remove_components, skipping", id);
                        continue;
                    }
                    setMap.remove(type);
                    removeSet.add(type);
                }

                // Merge operations: deep-merge JSON into existing value (arrays concatenated, objects recursively merged).
                // A component removed by a previous definition counts as absent: the merge JSON alone becomes the new value,
                // and if it fails to decode the removal is kept

                for (Map.Entry<Identifier, JsonElement> entry : definition.mergeComponentsRaw().entrySet()) {
                    DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(entry.getKey());
                    if (type == null) {
                        InsaneLib.LOGGER.warn("ItemComponents: unknown component type '{}' in merge_components, skipping", entry.getKey());
                        continue;
                    }
                    if (type.codec() == null) {
                        InsaneLib.LOGGER.warn("ItemComponents: component type '{}' in merge_components is transient (no codec), skipping", entry.getKey());
                        continue;
                    }
                    Object existingValue;
                    if (setMap.containsKey(type))
                        existingValue = setMap.get(type);
                    else if (removeSet.contains(type))
                        existingValue = null;
                    else
                        existingValue = ItemComponentsReloadListener.getUnpatchedComponents(item).get(type);
                    try {
                        Object mergedValue;
                        if (existingValue == null) {
                            mergedValue = decodeComponent(type, entry.getValue(), ops);
                        } else {
                            JsonElement existingJson = encodeComponent(type, existingValue, ops);
                            JsonElement merged = deepMerge(existingJson, entry.getValue());
                            mergedValue = decodeComponent(type, merged, ops);
                        }
                        removeSet.remove(type);
                        setMap.put(type, mergedValue);
                    } catch (Exception e) {
                        InsaneLib.LOGGER.error("ItemComponents: failed to merge component '{}' on item '{}'{}: {}", entry.getKey(), BuiltInRegistries.ITEM.getKey(item), removeSet.contains(type) ? " (component was removed by a previous definition and is kept removed)" : "", e.getMessage());
                    }
                }
            }
        }

        // Post processors: transform the final values, after both programmatic patches and data pack definitions
        for (ItemComponentsReloadListener.PostProcessor<?> postProcessor : ItemComponentsReloadListener.POST_PROCESSORS)
            applyPostProcessor(postProcessor, registries, allComponents, allRemovals);

        Set<Item> affectedItems = new HashSet<>();
        affectedItems.addAll(allComponents.keySet());
        affectedItems.addAll(allRemovals.keySet());

        Map<Item, DataComponentMap> patchedComponents = new HashMap<>();
        Map<Identifier, DataComponentPatch> syncedPatches = new HashMap<>();
        for (Item item : affectedItems) {
            Map<DataComponentType<?>, Object> toSet = allComponents.getOrDefault(item, Map.of());
            Set<DataComponentType<?>> toRemove = allRemovals.getOrDefault(item, Set.of());
            DataComponentPatch patch = buildPatch(toSet, toRemove);
            patchedComponents.put(item, PatchedDataComponentMap.fromPatch(ItemComponentsReloadListener.getUnpatchedComponents(item), patch));
            syncedPatches.put(BuiltInRegistries.ITEM.getKey(item), patch);
        }
        ItemComponentsReloadListener.PATCHED_COMPONENTS = Map.copyOf(patchedComponents);
        ItemComponentsReloadListener.SYNCED_PATCHES = Map.copyOf(syncedPatches);
        return affectedItems.size();
    }

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        if (ItemComponentsReloadListener.SYNCED_PATCHES.isEmpty())
            return;

        if (event.getPlayer() == null) {
            for (ServerPlayer player : event.getPlayerList().getPlayers())
                ItemComponentsSyncMessage.sync(ItemComponentsReloadListener.SYNCED_PATCHES, player);
        }
        else {
            ItemComponentsSyncMessage.sync(ItemComponentsReloadListener.SYNCED_PATCHES, event.getPlayer());
        }
    }

    /**
     * Runs the post processor on every item having the component, either set by a patch or unpatched. Items whose
     * component was removed are skipped. Only items whose value actually changes get an entry in {@code allComponents}.
     */
    @SuppressWarnings("unchecked")
    private static <T> void applyPostProcessor(ItemComponentsReloadListener.PostProcessor<T> postProcessor, HolderLookup.Provider registries, Map<Item, Map<DataComponentType<?>, Object>> allComponents, Map<Item, Set<DataComponentType<?>>> allRemovals) {
        DataComponentType<T> type = postProcessor.type();
        for (Item item : BuiltInRegistries.ITEM) {
            if (allRemovals.getOrDefault(item, Set.of()).contains(type))
                continue;
            Map<DataComponentType<?>, Object> setMap = allComponents.get(item);
            T value = setMap != null && setMap.containsKey(type)
                    ? (T) setMap.get(type)
                    : ItemComponentsReloadListener.getUnpatchedComponents(item).get(type);
            if (value == null)
                continue;
            T processed;
            try {
                processed = postProcessor.processor().process(registries, item, value);
            } catch (Exception e) {
                InsaneLib.LOGGER.error("ItemComponents: post processor for component '{}' failed on item {}: {}", BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type), BuiltInRegistries.ITEM.getKey(item), e.getMessage());
                continue;
            }
            if (processed == null || processed.equals(value))
                continue;
            allComponents.computeIfAbsent(item, k -> new LinkedHashMap<>()).put(type, processed);
        }
    }

    private static Map<DataComponentType<?>, Object> decodeComponents(Map<Identifier, JsonElement> raw, RegistryOps<JsonElement> ops) {
        Map<DataComponentType<?>, Object> decoded = new LinkedHashMap<>();
        for (Map.Entry<Identifier, JsonElement> entry : raw.entrySet()) {
            DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(entry.getKey());
            if (type == null) {
                InsaneLib.LOGGER.warn("ItemComponents: unknown data component type '{}', skipping", entry.getKey());
                continue;
            }
            if (type.codec() == null) {
                InsaneLib.LOGGER.warn("ItemComponents: data component type '{}' is transient (no codec), skipping", entry.getKey());
                continue;
            }
            try {
                decoded.put(type, decodeComponent(type, entry.getValue(), ops));
            } catch (Exception e) {
                InsaneLib.LOGGER.error("ItemComponents: failed to decode component '{}': {}", entry.getKey(), e.getMessage());
            }
        }
        return decoded;
    }

    private static <T> T decodeComponent(DataComponentType<T> type, JsonElement json, RegistryOps<JsonElement> ops) {
        return type.codec().parse(ops, json).getOrThrow();
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonElement encodeComponent(DataComponentType<T> type, Object value, RegistryOps<JsonElement> ops) {
        return type.codec().encodeStart(ops, (T) value).getOrThrow();
    }

    private static JsonElement deepMerge(JsonElement base, JsonElement override) {
        if (base.isJsonObject() && override.isJsonObject()) {
            JsonObject result = base.getAsJsonObject().deepCopy();
            for (Map.Entry<String, JsonElement> e : override.getAsJsonObject().entrySet())
                result.add(e.getKey(), result.has(e.getKey()) ? deepMerge(result.get(e.getKey()), e.getValue()) : e.getValue());
            return result;
        } else if (base.isJsonArray() && override.isJsonArray()) {
            JsonArray result = new JsonArray();
            result.addAll(base.getAsJsonArray());
            result.addAll(override.getAsJsonArray());
            return result;
        }
        return override;
    }

    @SuppressWarnings("unchecked")
    private static DataComponentPatch buildPatch(Map<DataComponentType<?>, Object> toSet, Set<DataComponentType<?>> toRemove) {
        DataComponentPatch.Builder builder = DataComponentPatch.builder();
        toSet.forEach((type, value) -> builder.set((DataComponentType<Object>) type, value));
        toRemove.forEach(builder::remove);
        return builder.build();
    }
}
