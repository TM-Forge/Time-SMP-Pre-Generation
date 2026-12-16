package studio.timeandtime.claimmap.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.world.WorldStoragePaths;

import java.nio.file.Path;

/**
 * Managed worlds are complete saves in their own folder. Route chunk storage
 * for marked storage sessions to the save itself:
 *
 * <ul>
 *   <li>The managed overworld ({@code timesmp:<name>}) uses the save's
 *       overworld folder: {@code dimensions/minecraft/overworld} when it
 *       exists (modern saves), otherwise the save root (older saves).</li>
 *   <li>Any other dimension falls through to vanilla so it never shares the
 *       overworld region files.</li>
 * </ul>
 */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStoragePathMixin {

	@Inject(method = "getDimensionPath", at = @At("HEAD"), cancellable = true)
	private void claimmap$managedDimensionPath(ResourceKey<Level> dimension,
			CallbackInfoReturnable<Path> cir) {
		LevelStorageSource.LevelStorageAccess self = (LevelStorageSource.LevelStorageAccess) (Object) this;
		String worldName = WorldStoragePaths.managedWorldName(self);
		if (worldName == null) return;
		Path resolved = WorldStoragePaths.managedDimensionPath(self, worldName, dimension);
		if (resolved != null) {
			cir.setReturnValue(resolved);
		}
	}
}
