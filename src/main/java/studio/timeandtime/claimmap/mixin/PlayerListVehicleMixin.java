package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.ClaimMap;

/**
 * Takes a leaving player off their boat/minecart before the player is saved.
 *
 * <p>{@code PlayerList#remove} saves the player first, which writes the ridden
 * vehicle into {@code RootVehicle} NBT, then calls {@code unRide()} and, when
 * the vehicle carried exactly one player, discards it. The saved {@code
 * RootVehicle} is only re-spawned by {@code loadAndSpawnParentVehicle} during
 * login — after this mod has already moved the player into the lobby on the
 * {@code placeNewPlayer} HEAD — so the boat was created in, or immediately
 * discarded from, the wrong level: riding a boat, logging out and back in lost
 * the boat.</p>
 *
 * <p>Dismounting at HEAD means the player is no longer a passenger when vanilla
 * saves, so nothing is written to {@code RootVehicle}, the vehicle is not
 * discarded, and the boat stays a normal entity in the chunk it was left in.</p>
 */
@Mixin(PlayerList.class)
public abstract class PlayerListVehicleMixin {

	@Inject(method = "remove", at = @At("HEAD"))
	private void timesmp$parkVehicleBeforeSave(ServerPlayer player, CallbackInfo ci) {
		if (player == null) return;
		// Record the dimension first: even a passenger has a real position, and
		// the login restore needs it before vanilla clears anything.
		ClaimMap mod = ClaimMap.instance();
		var wm = mod == null ? null : mod.worldManager();
		if (wm != null) {
			try {
				wm.recordPlayerCurrentWorldPosition(player);
			} catch (RuntimeException e) {
				ClaimMap.LOGGER.warn("[timesmp] could not record where {} logged out: {}",
						player.getScoreboardName(), e.getMessage());
			}
		}
		if (!player.isPassenger()) return;
		Entity root = player.getRootVehicle();
		try {
			player.stopRiding();
		} catch (Exception e) {
			ClaimMap.LOGGER.warn("[timesmp] could not release {} from their vehicle on logout: {}",
					player.getScoreboardName(), e.getMessage());
			return;
		}
		// The boat stays in its chunk, at its own position, and is saved with
		// the level; the player is saved standing where they logged out.
		if (root != null && !root.isRemoved()) {
			ClaimMap.LOGGER.debug("[timesmp] {} left a {} parked at {}",
					player.getScoreboardName(), root.getType().toShortString(), root.blockPosition());
		}
	}
}
