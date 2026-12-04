package com.mrmcclean.betapt.mixin;

import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(CraftingManager.class)
public interface CraftingManagerAccessor {
    @Accessor("recipes")
    List<Recipe> betapt$recipes();
}
