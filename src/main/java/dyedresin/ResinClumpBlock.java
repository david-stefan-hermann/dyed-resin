package dyedresin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A dyed clump on the sides of a block. {@link ResinClumpItem} makes the clumps it replaces drop; a plain clump is
 * vanilla's item, so when one replaces a dyed clump the dyed one has to notice it itself: the game asks it first
 * whether it can be replaced, then tells it, within the same call, that it was removed.
 */
final class ResinClumpBlock extends MultifaceBlock {
    /** The last time a plain clump was about to replace a dyed one. Server thread only. */
    private static Replacement pending;

    private record Replacement(Object dimension, BlockPos pos, long time, boolean drops) {
    }

    ResinClumpBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (context.getLevel() instanceof ServerLevel level && context.getItemInHand().is(Items.RESIN_CLUMP)) {
            pending = new Replacement(level.dimension(), context.getClickedPos().immutable(), level.getGameTime(),
                    ResinClumpItem.dropsFor(context.getPlayer()));
        }
        return super.canBeReplaced(state, context);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (pending != null && level.getBlockState(pos).is(Blocks.RESIN_CLUMP)
                && pending.equals(new Replacement(level.dimension(), pos, level.getGameTime(), true))) {
            pending = null;
            Block.dropResources(state, level, pos);
        }
    }
}
