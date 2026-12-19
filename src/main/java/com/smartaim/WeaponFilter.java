package com.smartaim;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** The aim only wakes up when one of these is in the main hand. Webs, TNT, food, chorus fruit... never count. */
public final class WeaponFilter {
	private WeaponFilter() {
	}

	public static boolean holdingWeapon(LocalPlayer player, AimConfig cfg) {
		ItemStack stack = player.getMainHandItem();
		if (stack.isEmpty()) return false;
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		for (String key : cfg.weaponKeys()) {
			if (path.equals(key) || path.endsWith("_" + key)) return true;
		}
		return false;
	}
}
