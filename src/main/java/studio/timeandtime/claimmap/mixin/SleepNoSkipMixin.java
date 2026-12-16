package studio.timeandtime.claimmap.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.ClockTimeMarker;
import net.minecraft.world.clock.ServerClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.ActionBar;

/**
 * Sleeping never skips the night.
 *
 * <p>Vanilla's {@code ServerLevel#tick} calls
 * {@code ServerClockManager#moveToTimeMarker(clock, WAKE_UP_FROM_SLEEP)} once
 * enough players are asleep, which jumps the world clock to morning. On an open
 * world that removes the whole night in one click (and with it every mob,
 * phantom and PvP window), so the jump is dropped: the clock keeps running at
 * its own pace and the players simply wake up where they are.
 *
 * <p>Sleeping still does its job — {@code ServerPlayer#startSleeping} resets the
 * {@code time_since_rest} statistic, which is what the phantom spawner reads, so
 * whoever sleeps stops being a phantom target.
 */
@Mixin(ServerLevel.class)
public abstract class SleepNoSkipMixin {

	/** Drops the morning jump: the clock is left exactly where it was. */
	@Redirect(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/clock/ServerClockManager;moveToTimeMarker(Lnet/minecraft/core/Holder;Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/world/clock/ServerClockManager$MoveResult;"))
	private ServerClockManager.MoveResult timesmp$noSleepSkip(ServerClockManager manager,
			net.minecraft.core.Holder<net.minecraft.world.clock.WorldClock> clock,
			ResourceKey<ClockTimeMarker> marker) {
		return ServerClockManager.MoveResult.NOT_MOVED;
	}

	/** Replaces "1/2 players sleeping" with a short line without any numbers. */
	@Inject(method = "announceSleepStatus", at = @At("HEAD"), cancellable = true)
	private void timesmp$sleepingMessage(CallbackInfo ci) {
		ServerLevel self = (ServerLevel) (Object) this;
		for (var player : java.util.List.copyOf(self.players())) {
			ActionBar.send(player, "§eกำลังนอน... §7(กด Shift เพื่อตื่น)");
		}
		ci.cancel();
	}
}
