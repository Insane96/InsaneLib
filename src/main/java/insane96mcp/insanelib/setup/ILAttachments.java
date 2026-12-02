package insane96mcp.insanelib.setup;

import insane96mcp.insanelib.InsaneLib;
import insane96mcp.insanelib.util.KillCredit;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public class ILAttachments {
    public static final DeferredRegister<AttachmentType<?>> REGISTRY = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, InsaneLib.MOD_ID);

    /** Last hit taken by a living entity. Not saved, see {@link KillCredit} */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<KillCredit.LastHit>> LAST_HIT = REGISTRY.register("last_hit", () -> AttachmentType.builder(() -> KillCredit.LastHit.NONE).build());
    /** Item credited for the kills of an entity. Not saved, see {@link KillCredit#setWeapon} */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ItemStack>> WEAPON = REGISTRY.register("weapon", () -> AttachmentType.builder(() -> ItemStack.EMPTY).build());
}
