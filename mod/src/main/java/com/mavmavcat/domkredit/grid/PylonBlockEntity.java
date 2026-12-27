package com.mavmavcat.domkredit.grid;

import com.mavmavcat.domkredit.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Опора помнит, от какой соседней опоры к ней идут провода, и как та стоит (сосед может быть не загружен). */
public class PylonBlockEntity extends BlockEntity {
    private BlockPos link;
    private boolean alongX;
    private int reach = 2;

    public PylonBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.PYLON_BE, pos, state);
    }

    public BlockPos link() {
        return this.link;
    }

    /** Траверса соседней опоры стоит вдоль оси X. */
    public boolean alongX() {
        return this.alongX;
    }

    /** Насколько широко расходятся провода у соседа. */
    public int reach() {
        return this.reach;
    }

    public void link(BlockPos to, boolean alongX, int reach) {
        this.link = to;
        this.alongX = alongX;
        this.reach = reach;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 2);
        }
    }

    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(Provider provider) {
        return this.saveCustomOnly(provider);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (this.link != null) {
            out.putLong("link", this.link.asLong());
            out.putBoolean("ax", this.alongX);
            out.putInt("reach", this.reach);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        this.link = in.getLong("link").map(BlockPos::of).orElse(null);
        this.alongX = in.getBooleanOr("ax", false);
        this.reach = in.getIntOr("reach", 2);
    }
}
