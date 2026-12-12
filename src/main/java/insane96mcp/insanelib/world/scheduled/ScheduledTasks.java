package insane96mcp.insanelib.world.scheduled;

import insane96mcp.insanelib.InsaneLib;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = InsaneLib.MOD_ID)
public class ScheduledTasks {
	public static List<ScheduledTickTask> scheduledTickTasks = new ArrayList<>();

	@SubscribeEvent
	static void onServerTick(ServerTickEvent.Post event) {
		List<ScheduledTickTask> listCopy = new ArrayList<>(scheduledTickTasks);
		for (ScheduledTickTask task : listCopy)
			task.tick();
		scheduledTickTasks.removeIf(ScheduledTickTask::hasBeenExecuted);
	}

    @SubscribeEvent
    static void onServerStop(ServerStoppedEvent event) {
        scheduledTickTasks.clear();
    }

	/**
	 * Schedules a task to run on the server thread after its tick delay.
	 * Must be called from the server thread: tasks are run on server tick, so scheduling one from the client (e.g. a projectile hit
	 * running on both sides) would make the server thread touch the client level.
	 *
	 * @throws IllegalStateException if called outside the server thread
	 */
	public static void schedule(ScheduledTickTask task) {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null || !server.isSameThread())
			throw new IllegalStateException("Tried to schedule %s from thread '%s', but scheduled tasks can only be scheduled from the server thread. Was it scheduled on the client side?".formatted(task.getClass().getName(), Thread.currentThread().getName()));
		scheduledTickTasks.add(task);
	}
}
