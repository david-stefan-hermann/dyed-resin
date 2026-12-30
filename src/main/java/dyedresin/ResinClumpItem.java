package dyedresin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A dyed clump. Placed where a clump of another colour (or a plain one) sticks, it makes the old clumps drop. */
final class ResinClumpItem extends BlockItem {
    ResinClumpItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        BlockState old = context.getLevel().getBlockState(context.getClickedPos());
        if (!super.placeBlock(context, state)) {
            return false;
        }
        boolean clump = old.is(Blocks.RESIN_CLUMP) || old.getBlock() instanceof ResinClumpBlock;
        if (clump && !old.is(state.getBlock()) && context.getLevel() instanceof ServerLevel level
                && dropsFor(context.getPlayer())) {
            Block.dropResources(old, level, context.getClickedPos(), null, context.getPlayer(), ItemStack.EMPTY);
        }
        return true;
    }

    /** As with breaking a block: nothing drops for a player in creative mode. */
    static boolean dropsFor(Player player) {
        return player == null || !player.preventsBlockDrops();
    }
}
