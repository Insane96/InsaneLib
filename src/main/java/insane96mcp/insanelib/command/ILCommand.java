package insane96mcp.insanelib.command;

import com.google.gson.JsonElement;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.serialization.JsonOps;
import insane96mcp.insanelib.module.base.Wetness;
import insane96mcp.insanelib.module.base.items.ItemComponentsReloadListener;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.TimeArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.function.ToIntFunction;

public class ILCommand {
    private static final SimpleCommandExceptionType NOT_LIVING_ENTITY = new SimpleCommandExceptionType(Component.literal("Only living entities can be wet"));

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
        dispatcher.register(Commands.literal("insanelib").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("set_time_played")
                        .then(Commands.argument("players", EntityArgument.players())
                                .then(Commands.argument("time", IntegerArgumentType.integer(0))
                                        .executes(ctx -> {
                                            int time = IntegerArgumentType.getInteger(ctx, "time");
                                            EntityArgument.getPlayers(ctx, "players").forEach(player ->
                                                    player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), time));
                                            ctx.getSource().sendSuccess(() -> Component.literal("Set time played to " + time), false);
                                            return 1;
                                        }))))
                .then(Commands.literal("get_data_components")
                        .then(Commands.argument("item", ItemArgument.item(context))
                                .executes(ctx -> {
                                    ItemInput input = ItemArgument.getItem(ctx, "item");
                                    Item item = input.item().value();
                                    Identifier id = BuiltInRegistries.ITEM.getKey(item);

                                    RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, ctx.getSource().registryAccess());
                                    boolean isPatched = ItemComponentsReloadListener.PATCHED_COMPONENTS.containsKey(item);
                                    String header = id + (isPatched ? " [patched by ItemComponents]" : "");
                                    ctx.getSource().sendSuccess(() -> Component.literal("=== " + header + " ==="), false);

                                    // item.components() returns the patched map when available (via ItemMixin)
                                    DataComponentMap components = item.components();
                                    for (TypedDataComponent<?> component : components) {
                                        Identifier typeId = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(component.type());
                                        String value = encodeComponent(component, ops);
                                        ctx.getSource().sendSuccess(() -> Component.literal("  " + typeId + ": " + value), false);
                                    }
                                    return 1;
                                })))
                .then(wetness()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> wetness() {
        return Commands.literal("wetness")
                .then(Commands.literal("get")
                        .then(Commands.argument("entity", EntityArgument.entity())
                                .executes(ctx -> {
                                    if (!(EntityArgument.getEntity(ctx, "entity") instanceof LivingEntity living))
                                        throw NOT_LIVING_ENTITY.create();
                                    int ticks = Wetness.getTicks(living);
                                    ctx.getSource().sendSuccess(() -> living.getDisplayName().copy()
                                            .append(Wetness.isWet(living) ? " is wet (%d ticks left)".formatted(ticks) : " is not wet"), false);
                                    return ticks;
                                })))
                .then(Commands.literal("set")
                        .then(Commands.argument("entities", EntityArgument.entities())
                                .then(Commands.argument("time", TimeArgument.time())
                                        .executes(ctx -> {
                                            int time = IntegerArgumentType.getInteger(ctx, "time");
                                            return setWetness(ctx, living -> time);
                                        }))))
                .then(Commands.literal("add")
                        .then(Commands.argument("entities", EntityArgument.entities())
                                .then(Commands.argument("time", TimeArgument.time())
                                        .executes(ctx -> {
                                            int time = IntegerArgumentType.getInteger(ctx, "time");
                                            return setWetness(ctx, living -> Math.clamp((long) Wetness.getTicks(living) + time, 0, Integer.MAX_VALUE));
                                        }))))
                .then(Commands.literal("clear")
                        .then(Commands.argument("entities", EntityArgument.entities())
                                .executes(ctx -> setWetness(ctx, living -> 0))));
    }

    /**
     * @return the amount of living entities changed
     */
    private static int setWetness(CommandContext<CommandSourceStack> ctx, ToIntFunction<LivingEntity> ticks) throws CommandSyntaxException {
        List<LivingEntity> livingEntities = EntityArgument.getEntities(ctx, "entities").stream()
                .filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .toList();
        if (livingEntities.isEmpty())
            throw NOT_LIVING_ENTITY.create();
        livingEntities.forEach(living -> Wetness.setTicks(living, ticks.applyAsInt(living)));
        ctx.getSource().sendSuccess(() -> Component.literal("Changed the wetness of %d entities".formatted(livingEntities.size())), true);
        return livingEntities.size();
    }

    private static <T> String encodeComponent(TypedDataComponent<T> component, RegistryOps<JsonElement> ops) {
        var codec = component.type().codec();
        if (codec == null)
            return "<transient>";
        return codec.encodeStart(ops, component.value())
                .result()
                .map(JsonElement::toString)
                .orElse("<encode error>");
    }
}