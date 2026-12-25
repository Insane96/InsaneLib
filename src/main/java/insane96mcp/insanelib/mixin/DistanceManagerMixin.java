package insane96mcp.insanelib.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import insane96mcp.insanelib.InsaneLib;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import javax.annotation.Nullable;

/**
 * Debug only, doesn't change any behaviour.
 * runAllUpdates iterates the chunks whose status changes, and while doing so fires entity callbacks (e.g. EntityLeaveLevelEvent when a chunk unloads).
 * A mod that loads a chunk from there (getChunk, getBlockState of an unloaded position, killing or spawning entities) makes it run again inside itself,
 * which crashes the server with a ConcurrentModificationException in DistanceManager.runAllUpdates once the outer loop resumes.
 * By then the mod is no longer in the stack trace, so the nested call is logged with its own stack trace, which shows the mod.
 */
@Mixin(DistanceManager.class)
public abstract class DistanceManagerMixin {
	@Unique
	@Nullable
	private Thread insanelib$updatingThread;

	@WrapMethod(method = "runAllUpdates")
	private boolean insanelib$logNestedUpdates(ChunkMap chunkMap, Operation<Boolean> original) {
		Thread currentThread = Thread.currentThread();
		Thread updatingThread = this.insanelib$updatingThread;
		if (updatingThread != null) {
			if (updatingThread == currentThread)
				InsaneLib.LOGGER.error("Chunk updates ran while the server was already running them (a mod loaded a chunk while chunks were being loaded or unloaded): this crashes the server with a ConcurrentModificationException. The mod is in the stack trace below", new Throwable("Nested DistanceManager#runAllUpdates"));
			else
				InsaneLib.LOGGER.error("Chunk updates ran from thread {} while {} was running them: this can crash the server with a ConcurrentModificationException. The mod is in the stack trace below", currentThread.getName(), updatingThread.getName(), new Throwable("Concurrent DistanceManager#runAllUpdates"));
			return original.call(chunkMap);
		}
		this.insanelib$updatingThread = currentThread;
		try {
			return original.call(chunkMap);
		}
		finally {
			this.insanelib$updatingThread = null;
		}
	}
}
