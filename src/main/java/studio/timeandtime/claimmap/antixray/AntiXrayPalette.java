package studio.timeandtime.claimmap.antixray;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/**
 * Precomputed O(1) lookup tables over {@link Block#BLOCK_STATE_REGISTRY} for
 * zero-allocation chunk packet obfuscation.
 */
public final class AntiXrayPalette {
	private static final Set<Block> HIDDEN_ORES = Set.of(
			Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE,
			Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
			Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
			Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
			Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE,
			Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
			Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
			Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
			Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.ANCIENT_DEBRIS,
			Blocks.RAW_IRON_BLOCK, Blocks.RAW_COPPER_BLOCK, Blocks.RAW_GOLD_BLOCK,
			Blocks.AMETHYST_BLOCK, Blocks.BUDDING_AMETHYST
	);

	private static final Set<Block> HIDDEN_CONTAINERS = Set.of(
			Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL,
			Blocks.ENDER_CHEST, Blocks.SPAWNER, Blocks.TRIAL_SPAWNER,
			Blocks.VAULT, Blocks.SHULKER_BOX
	);

	/** Water and lava — the freecam guard hides flooded mines and hidden pools. */
	private static final Set<Block> HIDDEN_FLUIDS = Set.of(
			Blocks.WATER, Blocks.LAVA
	);

	private static final Set<Block> REPLACEABLE_BASE = Set.of(
			Blocks.STONE, Blocks.DEEPSLATE, Blocks.NETHERRACK,
			Blocks.TUFF, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE,
			Blocks.DIRT, Blocks.GRAVEL, Blocks.BLACKSTONE, Blocks.BASALT
	);

	private final boolean[] hiddenOre;
	private final boolean[] hiddenContainer;
	private final boolean[] hiddenFluid;
	private final boolean[] buildBlock;
	private final boolean[] replaceableBase;
	private final boolean[] opaqueOccluder;

	private final BlockState stone;
	private final BlockState deepslate;
	private final BlockState netherrack;

	public AntiXrayPalette() {
		int size = Block.BLOCK_STATE_REGISTRY.size();
		this.hiddenOre = new boolean[size];
		this.hiddenContainer = new boolean[size];
		this.hiddenFluid = new boolean[size];
		this.buildBlock = new boolean[size];
		this.replaceableBase = new boolean[size];
		this.opaqueOccluder = new boolean[size];

		for (int id = 0; id < size; id++) {
			BlockState state = Block.BLOCK_STATE_REGISTRY.byId(id);
			if (state == null) continue;
			Block block = state.getBlock();
			if (HIDDEN_ORES.contains(block)) hiddenOre[id] = true;
			if (HIDDEN_CONTAINERS.contains(block)) hiddenContainer[id] = true;
			if (HIDDEN_FLUIDS.contains(block)) hiddenFluid[id] = true;
			if (looksLikeBuildBlock(block)) buildBlock[id] = true;
			if (REPLACEABLE_BASE.contains(block)) replaceableBase[id] = true;
			if (!state.isAir() && state.isSolidRender() && state.canOcclude()
					&& state.getFluidState().isEmpty()
					&& Block.isShapeFullBlock(state.getOcclusionShape())
					&& !HIDDEN_CONTAINERS.contains(block)) {
				opaqueOccluder[id] = true;
			}
		}

		this.stone = Blocks.STONE.defaultBlockState();
		this.deepslate = Blocks.DEEPSLATE.defaultBlockState();
		this.netherrack = Blocks.NETHERRACK.defaultBlockState();
	}

	/**
	 * Name-based "player would build with this" test. Names are stable across
	 * Minecraft releases, so no fragile {@code Blocks.*} constants are needed for
	 * the long tail of building materials (planks, wool, concrete, bricks,
	 * glass, metal blocks, furniture, and every stair/slab/wall variant).
	 */
	private static boolean looksLikeBuildBlock(Block block) {
		String id = block.getDescriptionId();
		int dot = id.lastIndexOf('.');
		String p = dot >= 0 ? id.substring(dot + 1) : id;
		return p.contains("planks")
				|| p.endsWith("_log") || p.endsWith("_wood") || p.startsWith("stripped_")
				|| p.endsWith("_wool") || p.contains("carpet")
				|| p.contains("concrete")
				|| p.contains("terracotta")
				|| p.contains("glass")
				|| p.contains("brick")
				|| p.contains("purpur")
				|| p.contains("prismarine")
				|| p.contains("quartz")
				|| p.contains("copper")
				|| p.contains("stone_brick")
				|| p.contains("polished_") || p.contains("chiseled_")
				|| p.contains("smooth_") || p.contains("cut_")
				|| p.contains("_stairs") || p.contains("_slab") || p.contains("_fence")
				|| p.contains("_door") || p.contains("_trapdoor") || p.contains("_wall")
				|| p.endsWith("_block")
				|| p.contains("bookshelf") || p.contains("crafting") || p.contains("furnace")
				|| p.contains("smoker") || p.contains("smithing") || p.contains("grindstone")
				|| p.contains("loom") || p.contains("cartography") || p.contains("composter")
				|| p.contains("anvil") || p.contains("beacon") || p.contains("conduit")
				|| p.contains("lodestone") || p.contains("respawn_anchor") || p.contains("bell");
	}

	public boolean isHidden(BlockState state, boolean includeContainers) {
		int id = Block.getId(state);
		if (id < 0 || id >= hiddenOre.length) return false;
		return hiddenOre[id] || (includeContainers && hiddenContainer[id]);
	}

	/** @return true when the freecam guard should consider hiding this block. */
	public boolean isViewHidable(BlockState state, boolean includeBuilds, boolean includeFluids) {
		int id = Block.getId(state);
		if (id < 0 || id >= hiddenOre.length) return false;
		if (hiddenOre[id] || hiddenContainer[id]) return true;
		if (includeFluids && hiddenFluid[id]) return true;
		return includeBuilds && buildBlock[id];
	}

	public boolean isContainer(BlockState state) {
		int id = Block.getId(state);
		return id >= 0 && id < hiddenContainer.length && hiddenContainer[id];
	}

	public boolean isOpaque(BlockState state) {
		int id = Block.getId(state);
		return id >= 0 && id < opaqueOccluder.length && opaqueOccluder[id];
	}

	/** A cell the visibility flood-fill can pass through (not a full opaque cube). */
	public boolean isPassable(BlockState state) {
		return !isOpaque(state);
	}

	public BlockState baseStone(boolean isNether, int worldY) {
		if (isNether) return netherrack;
		return worldY < 0 ? deepslate : stone;
	}
}
