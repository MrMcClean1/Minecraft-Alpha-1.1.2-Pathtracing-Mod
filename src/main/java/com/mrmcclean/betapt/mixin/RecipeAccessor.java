package com.mrmcclean.betapt.mixin;

import net.minecraft.crafting.Recipe;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Recipe.class)
public interface RecipeAccessor {
    @Accessor("width")
    int betapt$width();

    @Accessor("height")
    int betapt$height();

    @Accessor("ingredients")
    int[] betapt$ingredients();

    @Accessor("result")
    ItemStack betapt$result();
}
