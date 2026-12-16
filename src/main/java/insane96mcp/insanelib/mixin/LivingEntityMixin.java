package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import insane96mcp.insanelib.core.feature.Feature;
import insane96mcp.insanelib.event.ILEventFactory;
import insane96mcp.insanelib.module.base.Fixes;
import insane96mcp.insanelib.module.base.NbtTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends Entity {
    /**
     * Health read from NBT that was capped by the max health (MC-17876): when loading, the max health doesn't include
     * the equipment's attribute modifiers yet. Restored after the equipment is detected in the first tick.
     */
    @Unique
    @Nullable
    private Float insanelib$healthToRestore = null;

    public LivingEntityMixin(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    @WrapOperation(method = "readAdditionalSaveData", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
    private void insanelib$storeCappedHealth(LivingEntity entity, float health, Operation<Void> original) {
        original.call(entity, health);
        if (health > entity.getHealth() && Fixes.shouldFixHealthAboveMaxOnLoad())
            this.insanelib$healthToRestore = health;
    }

    @Inject(method = "detectEquipmentUpdates", at = @At("RETURN"))
    private void insanelib$restoreCappedHealth(CallbackInfo ci) {
        if (this.insanelib$healthToRestore == null)
            return;
        if (this.insanelib$healthToRestore > self().getHealth())
            self().setHealth(this.insanelib$healthToRestore);
        this.insanelib$healthToRestore = null;
    }

    @ModifyExpressionValue(method = "jumpFromGround", at = @At(value = "CONSTANT", args = "doubleValue=0.2"))
    private double insanelib$changeForwardJumpStrengthWhenSprinting(double original) {
        if (!(self() instanceof Player player) || !Feature.isEnabled(Fixes.class) || !Fixes.fixAirSpeed$sprintingJumpSlowdown)
            return original;
        return Fixes.getFlyingSpeed(player, (float) original);
    }

    @Inject(method = "addEatEffect", at = @At("HEAD"), cancellable = true)
    private void onAddEatEffect(FoodProperties foodProperties, CallbackInfo ci) {
        if (ILEventFactory.onAddEatEffect(self(), foodProperties))
            ci.cancel();
    }

    @WrapOperation(method = "dropFromLootTable", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;JLjava/util/function/Consumer;)V"))
    private void insanelib$applyDropsMultiplier(LootTable lootTable, LootParams params, long seed, Consumer<ItemStack> output, Operation<Void> original) {
        original.call(lootTable, params, seed, NbtTags.applyDropsMultiplier(self(), output));
    }

    @Unique
    public LivingEntity self() {
        return (LivingEntity) (Object) this;
    }
}
