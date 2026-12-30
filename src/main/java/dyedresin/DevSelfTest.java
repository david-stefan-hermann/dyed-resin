package dyedresin;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dev only ({@code -Ddyedresin.dev.selftest}, `./gradlew runServer -PselfTest`): two seconds or more after the server
 * starts, crafts through the real recipe manager, places and breaks clumps, logs SELFTEST PASS/FAIL per check and
 * stops the server.
 */
final class DevSelfTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("DyedResin");
    private static final BlockPos SPOT = new BlockPos(8, 100, 7);
    private static int passed, failed;

    private DevSelfTest() {
    }

    static void init() {
        if (System.getProperty("dyedresin.dev.selftest") == null) {
            return;
        }
        int[] ticks = {0};
        boolean[] done = {false};
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks[0] == 1) {
                // without a player nothing is loaded, and dropped items would not be found
                server.overworld().setChunkForced(0, 0, true);
                server.overworld().setChunkForced(0, -1, true);
            }
            if (!done[0] && ticks[0] >= 40 && server.overworld().isPositionEntityTicking(SPOT)) {
                done[0] = true;
                run(server);
            }
        });
    }

    private static void run(MinecraftServer server) {
        ServerLevel level = server.overworld();
        for (DyeColor colour : DyeColor.values()) {
            Item dye = Items.DYE.pick(colour);
            Item clump = DyedResin.CLUMPS.pick(colour);
            check(colour + ": resin clump + dye", craft(level, Items.RESIN_CLUMP, dye), new ItemStack(clump));
            check(colour + ": dyed clump alone washes out", craft(level, clump), new ItemStack(Items.RESIN_CLUMP));
            DyeColor other = DyeColor.byId((colour.getId() + 5) % 16);
            check(colour + ": re-dyed " + other, craft(level, clump,
                    Items.DYE.pick(other)),
                    new ItemStack(DyedResin.CLUMPS.pick(other)));
            List<Item> ring = new ArrayList<>(Collections.nCopies(9, Items.RESIN_CLUMP));
            ring.set(4, dye);
            check(colour + ": eight around a dye", craft(level, ring.toArray(Item[]::new)), new ItemStack(clump, 8));
        }
        List<Item> mixed = new ArrayList<>(Collections.nCopies(9, DyedResin.CLUMPS.pick(DyeColor.RED)));
        mixed.set(0, Items.RESIN_CLUMP);
        mixed.set(4, Items.DYE.blue());
        check("eight mixed clumps around a dye", craft(level, mixed.toArray(Item[]::new)),
                new ItemStack(DyedResin.CLUMPS.pick(DyeColor.BLUE), 8));
        check("a plain clump alone makes nothing", craft(level, Items.RESIN_CLUMP), ItemStack.EMPTY);
        check("two dyed clumps make nothing", craft(level, DyedResin.CLUMPS.pick(DyeColor.RED),
                DyedResin.CLUMPS.pick(DyeColor.RED)), ItemStack.EMPTY);
        placeAndBreak(level);
        for (DyeColor colour : DyeColor.values()) {
            check(colour + ": washed_away_by_fluids", DyedResin.CLUMP_BLOCKS.pick(colour).defaultBlockState()
                    .is(BlockTags.WASHED_AWAY_BY_FLUIDS), true);
        }
        replace(level);
        level.setChunkForced(0, 0, false);
        level.setChunkForced(0, -1, false);
        LOGGER.info("SELFTEST done: {} passed, {} failed", passed, failed);
        server.halt(false);
    }

    /** A fake player puts a clump on the side of a stone block and another on its top, then the clump is broken. */
    private static void placeAndBreak(ServerLevel level) {
        BlockPos stone = new BlockPos(0, 100, 0), at = stone.north();
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(stone.below().north(), Blocks.STONE.defaultBlockState());
        level.removeBlock(at, false);
        FakePlayer player = FakePlayer.get(level);
        player.setPos(0.5, 100, -3.5);
        Block block = DyedResin.CLUMP_BLOCKS.pick(DyeColor.CYAN);
        ItemStack stack = new ItemStack(DyedResin.CLUMPS.pick(DyeColor.CYAN), 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(stone).add(0, 0, -0.5), Direction.NORTH, stone, false)));
        BlockState state = level.getBlockState(at);
        check("placed on the side of a block", state.is(block) && MultifaceBlock.hasFace(state, Direction.SOUTH), true);
        BlockPos floor = at.below();
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        state = level.getBlockState(at);
        check("a second face on the same block", state.is(block) && MultifaceBlock.hasFace(state, Direction.DOWN)
                && MultifaceBlock.hasFace(state, Direction.SOUTH), true);
        check("two clumps used", stack.getCount() == 2, true);
        List<ItemStack> drops = Block.getDrops(state, level, at, null, null, ItemStack.EMPTY);
        check("broken, it drops both clumps", drops.size() == 1 && ItemStack.matches(drops.get(0),
                new ItemStack(DyedResin.CLUMPS.pick(DyeColor.CYAN), 2)), true);
        check("breaks at once", state.getDestroySpeed(level, at) == 0, true);
        level.removeBlock(at, false);
    }

    /** A clump of another colour takes the place of the clumps on a spot: all of them drop, once. */
    private static void replace(ServerLevel level) {
        Item cyan = DyedResin.CLUMPS.pick(DyeColor.CYAN), red = DyedResin.CLUMPS.pick(DyeColor.RED);
        for (Item[] pair : new Item[][]{{cyan, red}, {Items.RESIN_CLUMP, red}, {cyan, Items.RESIN_CLUMP}}) {
            String name = pair[1] + " over " + pair[0];
            for (boolean water : new boolean[]{false, true}) {
                String where = name + (water ? " under water" : "");
                check(where + " is placed", placeOver(level, pair[0], pair[1], GameType.SURVIVAL, water, true), true);
                BlockState now = level.getBlockState(SPOT);
                check(where + ": the new clump alone, on the clicked side", now.is(Block.byItem(pair[1]))
                        && MultifaceBlock.hasFace(now, Direction.SOUTH) && !MultifaceBlock.hasFace(now, Direction.DOWN)
                        && now.getValue(MultifaceBlock.WATERLOGGED) == water, true);
                check(where + ": both old clumps drop -> " + dropped(level), dropped(level).equals(List.of("2 " + pair[0])), true);
            }
            placeOver(level, pair[0], pair[1], GameType.CREATIVE, false, true);
            check(name + " in creative: replaced, nothing drops", level.getBlockState(SPOT).is(Block.byItem(pair[1]))
                    && dropped(level).isEmpty(), true);
            check(name + " without a side to stick to: refused, nothing drops",
                    !placeOver(level, pair[0], pair[1], GameType.SURVIVAL, false, false)
                            && level.getBlockState(SPOT).is(Block.byItem(pair[0])) && dropped(level).isEmpty(), true);
        }
        placeOver(level, cyan, cyan, GameType.SURVIVAL, false, true);
        BlockState more = level.getBlockState(SPOT);
        check("the same colour adds a side, nothing drops -> " + more + " " + dropped(level), more.is(Block.byItem(cyan)) && MultifaceBlock.hasFace(more, Direction.UP)
                && MultifaceBlock.hasFace(more, Direction.DOWN) && MultifaceBlock.hasFace(more, Direction.SOUTH)
                && dropped(level).isEmpty(), true);
        clearSpot(level);
    }

    /** Two old clumps (floor and ceiling) at SPOT; the new one goes onto the stone to the south, or nowhere without stone. */
    private static boolean placeOver(ServerLevel level, Item old, Item item, GameType mode, boolean water, boolean stone) {
        clearSpot(level);
        BlockPos side = SPOT.south();
        level.setBlock(SPOT, Block.byItem(old).defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true)
                .setValue(MultifaceBlock.getFaceProperty(Direction.UP), true).setValue(MultifaceBlock.WATERLOGGED, water),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (stone) {
            for (BlockPos pos : List.of(side, SPOT.above(), SPOT.below())) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        FakePlayer player = FakePlayer.get(level);
        player.setGameMode(mode);
        ItemStack stack = new ItemStack(item, 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        boolean placed = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, stone
                ? new BlockHitResult(Vec3.atCenterOf(side).add(0, 0, -0.5), Direction.NORTH, side, false)
                : new BlockHitResult(Vec3.atCenterOf(SPOT), Direction.NORTH, SPOT, false)).consumesAction();
        player.setGameMode(GameType.SURVIVAL);
        return placed;
    }

    private static void clearSpot(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(SPOT.offset(-1, -1, -1), SPOT.offset(1, 1, 1))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        items(level).forEach(ItemEntity::discard);
    }

    private static List<ItemEntity> items(ServerLevel level) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(SPOT).inflate(3));
    }

    private static List<String> dropped(ServerLevel level) {
        return items(level).stream().map(entity -> entity.getItem().toString()).toList();
    }

    /** Crafts the items, row by row in a 3x3 grid (fewer than nine fill the first slots). */
    private static ItemStack craft(ServerLevel level, Item... items) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        for (int i = 0; i < items.length; i++) {
            grid.set(i, new ItemStack(items[i]));
        }
        CraftingInput input = CraftingInput.of(3, 3, grid);
        return level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static void check(String name, ItemStack actual, ItemStack expected) {
        check(name + " -> " + actual, ItemStack.matches(actual, expected), true);
    }

    private static void check(String name, boolean actual, boolean expected) {
        if (actual == expected) {
            passed++;
            LOGGER.info("SELFTEST PASS {}", name);
        } else {
            failed++;
            LOGGER.info("SELFTEST FAIL {}", name);
        }
    }
}
