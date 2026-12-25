package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class RouterBlockEntity extends BlockEntity {
    public static final int CORD = 4;
    private BlockPos link;
    private boolean boughtCable;
    private boolean unplugged;

    public RouterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ROUTER_BE, pos, state);
    }

    public BlockPos link() {
        return this.link;
    }

    public boolean boughtCable() {
        return this.boughtCable;
    }

    public void link(BlockPos socket, boolean bought) {
        this.boughtCable = socket != null && bought;
        if (socket != null) {
            this.unplugged = false;
        }

        this.link(socket);
    }

    public void unplug() {
        this.unplugged = true;
        this.boughtCable = false;
        this.link(null);
    }

    public boolean unplugged() {
        return this.unplugged;
    }

    public void link(BlockPos socket) {
        this.link = socket == null ? null : socket.immutable();
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(Provider provider) {
        return this.saveCustomOnly(provider);
    }

    public static boolean inReach(BlockPos router, BlockPos socket) {
        return Math.abs(router.getX() - socket.getX()) <= 4 && Math.abs(router.getY() - socket.getY()) <= 4 && Math.abs(router.getZ() - socket.getZ()) <= 4;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RouterBlockEntity be) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), 20L) == 0L && level instanceof ServerLevel sl) {
            if (be.link != null && level.isLoaded(be.link) && !level.getBlockState(be.link).is(ModBlocks.SOCKET)) {
                if (be.boughtCable) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, new ItemStack(ModItems.CABLE));
                }

                be.link(null, false);
            }

            if (be.link == null && !be.unplugged) {
                BlockPos sock = RouterBlock.freeSocketNear(level, pos);
                if (sock != null) {
                    be.link(sock, false);
                    level.playSound(null, sock, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.6F, 1.4F);
                }
            }

            boolean on = be.link != null && PowerGrid.at(sl, be.link) == PowerGrid.State.ON;
            if (on) {
                Network.routerAlive(sl, pos);
            } else {
                Network.routerGone(sl, pos);
            }

            if (state.getValue(RouterBlock.POWERED) != on) {
                level.setBlock(pos, state.setValue(RouterBlock.POWERED, on), 2);
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (this.link != null) {
            out.putLong("link", this.link.asLong());
        }

        out.putBoolean("bought", this.boughtCable);
        out.putBoolean("unplugged", this.unplugged);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        this.link = in.getLong("link").map(BlockPos::of).orElse(null);
        this.boughtCable = in.getBooleanOr("bought", this.link != null && in.getBooleanOr("unplugged", true));
        this.unplugged = in.getBooleanOr("unplugged", false);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (this.level != null && this.link != null) {
            if (this.boughtCable) {
                Containers.dropItemStack(this.level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, new ItemStack(ModItems.CABLE));
            }

            this.link = null;
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (this.level instanceof ServerLevel sl) {
            Network.routerGone(sl, this.worldPosition);
        }
    }
}
