package com.mavmavcat.domkredit.power;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class SocketBlockEntity extends BlockEntity {
    private ItemStack device = ItemStack.EMPTY;

    public SocketBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SOCKET_BE, pos, state);
    }

    public ItemStack device() {
        return this.device;
    }

    public void put(ItemStack s) {
        this.device = s;
        this.setChanged();
        this.refresh();
    }

    public ItemStack takeDevice() {
        ItemStack d = this.device;
        this.device = ItemStack.EMPTY;
        this.setChanged();
        this.refresh();
        return d;
    }

    public void deviceChanged() {
        this.setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SocketBlockEntity be) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), 20L) == 0L) {
            be.update(true);
        }
    }

    public void refresh() {
        this.update(false);
    }

    private void update(boolean charge) {
        if (this.level instanceof ServerLevel sl) {
            BlockState st = this.getBlockState();
            if (st.is(ModBlocks.SOCKET)) {
                boolean charger = st.getValue(SocketBlock.CHARGER);
                boolean on = charger && PowerGrid.at(sl, this.worldPosition) == PowerGrid.State.ON;
                if (charge && on && !this.device.isEmpty()) {
                    int c = Battery.get(this.device);
                    int cap = Battery.cap(this.device);
                    if (c < cap) {
                        Battery.set(this.device, c + Battery.wallRate(this.device, c) * Battery.speed);
                        this.setChanged();
                    }
                }

                SocketBlock.Device d = Battery.isPhone(this.device)
                    ? SocketBlock.Device.PHONE
                    : (Battery.isBank(this.device) ? SocketBlock.Device.BANK : SocketBlock.Device.NONE);
                SocketBlock.Led led;
                if (!charger || !on) {
                    led = SocketBlock.Led.OFF;
                } else if (d == SocketBlock.Device.NONE) {
                    led = SocketBlock.Led.ON;
                } else {
                    led = Battery.get(this.device) >= Battery.cap(this.device) ? SocketBlock.Led.FULL : SocketBlock.Led.CHARGING;
                }

                BlockState want = st.setValue(SocketBlock.DEVICE, charger ? d : SocketBlock.Device.NONE).setValue(SocketBlock.LED, led);
                if (want != st) {
                    this.level.setBlock(this.worldPosition, want, 2);
                }
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (!this.device.isEmpty()) {
            out.store("device", ItemStack.CODEC, this.device);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        this.device = in.read("device", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (this.level != null) {
            if (!this.device.isEmpty()) {
                Containers.dropItemStack(this.level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, this.device);
                this.device = ItemStack.EMPTY;
            }

            if (state.hasProperty(SocketBlock.CHARGER) && state.getValue(SocketBlock.CHARGER)) {
                Containers.dropItemStack(this.level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, new ItemStack(ModItems.CHARGER));
            }
        }
    }
}
