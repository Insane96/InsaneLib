package insane96mcp.insanelib.data.predicate;

import com.mojang.serialization.MapCodec;
import insane96mcp.insanelib.module.base.Wetness;
import net.minecraft.advancements.critereon.EntitySubPredicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Entity sub predicate that matches wet entities, see {@link Wetness#isWet(Entity)}. Usable wherever entity predicates are (loot tables, advancements, enchantments, {@code execute if predicate}).
 * <p>
 * JSON example:
 * <pre>{@code
 * { "condition": "minecraft:entity_properties", "entity": "this", "predicate": { "type_specific": { "type": "insanelib:wet" } } }
 * }</pre>
 */
public record WetPredicate() implements EntitySubPredicate {
    public static final MapCodec<WetPredicate> CODEC = MapCodec.unit(new WetPredicate());

    @Override
    public MapCodec<WetPredicate> codec() {
        return CODEC;
    }

    @Override
    public boolean matches(Entity entity, ServerLevel level, @Nullable Vec3 position) {
        return Wetness.isWet(entity);
    }
}
