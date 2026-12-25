package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.inv.InvControls;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.game.inventory.CraftingResultSlot;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuSlot;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Modern inventory controls in Alpha's inventory screens (InvControls; config/inventorycontrols.properties). */
@Mixin(InventoryMenuScreen.class)
public abstract class InventoryControlsMixin extends Screen implements InvControls.Menu {
    @Shadow protected int backgroundWidth;
    @Shadow protected int backgroundHeight;
    @Shadow protected List<InventorySlot> menuSlots;
    @Shadow private InventorySlot getSlot(int x, int y) { return null; }
    @Shadow protected void mouseClicked(int x, int y, int button) {}

    private int betapt$mx, betapt$my;

    private boolean betapt$on() {
        if (minecraft == null || minecraft.world == null || minecraft.world.isMultiplayer) return false;
        return InvControls.on(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().toFile());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void betapt$click(int x, int y, int button, CallbackInfo ci) {
        if (betapt$on() && InvControls.mouseDown(this, x, y, button)) ci.cancel();
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void betapt$release(int x, int y, int button, CallbackInfo ci) {
        if (betapt$on()) InvControls.mouseUp(this, x, y, button);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void betapt$render(int x, int y, float delta, CallbackInfo ci) {
        betapt$mx = x; betapt$my = y;
        if (betapt$on()) InvControls.mouseAt(this, x, y);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void betapt$key(char c, int code, CallbackInfo ci) {
        if (betapt$on() && InvControls.keyDown(this, code, betapt$mx, betapt$my)) ci.cancel();
    }

    @Override public List<?> slots() { return menuSlots; }
    @Override public Object slotAt(int x, int y) { return getSlot(x, y); }
    private PlayerInventory betapt$inv() { return minecraft.player.inventory; }

    @Override public int[] slotPos(Object slot) {
        if (!(slot instanceof InventoryMenuSlot ms)) return null;
        return new int[]{(width - backgroundWidth) / 2 + ms.x + 8, (height - backgroundHeight) / 2 + ms.y + 8};
    }

    @Override public void vanillaClick(Object slot, int button) {
        int[] at = slotPos(slot);
        if (at != null) mouseClicked(at[0], at[1], button);
    }

    @Override public ItemStack cursor() { return betapt$inv().cursorItem; }
    @Override public void setCursor(ItemStack s) { betapt$inv().cursorItem = s; }
    @Override public ItemStack get(Object slot) { return ((InventorySlot) slot).getItem(); }
    @Override public void set(Object slot, ItemStack s) { ((InventorySlot) slot).setItem(s); ((InventorySlot) slot).markDirty(); }
    @Override public boolean allowed(Object slot, ItemStack s) { return ((InventorySlot) slot).isItemAllowed(s); }
    @Override public int limit(Object slot, ItemStack s) { return Math.min(s.getMaxSize(), ((InventorySlot) slot).inventory.getMaxStackSize()); }
    @Override public int maxSize(ItemStack s) { return s.getMaxSize(); }
    @Override public ItemStack copy(ItemStack s, int size) { ItemStack c = s.copy(); c.size = size; return c; }
    @Override public int playerIndex(Object slot) { InventorySlot s = (InventorySlot) slot; return s.inventory == betapt$inv() ? s.id : -1; }
    @Override public ItemStack playerItem(int i) { return betapt$inv().getItem(i); }
    @Override public void setPlayerItem(int i, ItemStack s) { betapt$inv().setItem(i, s); betapt$inv().markDirty(); }

    @Override public boolean isResult(Object slot) { InventorySlot s = (InventorySlot) slot; return s instanceof CraftingResultSlot || (s.inventory instanceof FurnaceBlockEntity && s.id == 2); }
    @Override public boolean isGrid(Object slot) { return ((InventorySlot) slot).inventory instanceof CraftingInventory; }
    @Override public int furnaceSlot(Object slot) { InventorySlot s = (InventorySlot) slot; return s.inventory instanceof FurnaceBlockEntity ? s.id : -1; }

    private FurnaceBlockEntity betapt$furnace() {
        for (InventorySlot s : menuSlots) if (s.inventory instanceof FurnaceBlockEntity f) return f;
        return null;
    }
    @Override public boolean smelts(ItemStack s) { FurnaceBlockEntity f = betapt$furnace(); return f != null && ((FurnaceInvoker) f).betapt$getResult(s.id) != -1; }
    @Override public boolean isFuel(ItemStack s) { FurnaceBlockEntity f = betapt$furnace(); return f != null && ((FurnaceInvoker) f).betapt$getFuelTime(s) > 0; }
    @Override public int armorType(ItemStack s) { return s.getItem() instanceof ArmorItem a ? a.slot : -1; }
}
