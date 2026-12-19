package com.smartaim;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class SmartAimClient implements ClientModInitializer {
	public static final String MOD_ID = "smartaim";

	private static AimConfig config;
	private static KeyMapping toggleKey;
	private static KeyMapping pinKey;
	private static final TargetTracker TRACKER = new TargetTracker();
	private static final AimController CONTROLLER = new AimController();

	@Override
	public void onInitializeClient() {
		config = AimConfig.load();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		toggleKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.smartaim.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));
		pinKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.smartaim.pin", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));

		ClientTickEvents.END_CLIENT_TICK.register(SmartAimClient::onTick);

		// runs every rendered frame -> buttery smooth camera movement
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "aim_frame"),
				(graphics, delta) -> CONTROLLER.frame(Minecraft.getInstance(), config, TRACKER,
						delta.getGameTimeDeltaPartialTick(false)));
	}

	private static void onTick(Minecraft mc) {
		if (mc.player == null) return;

		while (toggleKey.consumeClick()) {
			config.enabled = !config.enabled;
			config.save();
			mc.player.displayClientMessage(Component.literal("SmartAim: " + (config.enabled ? "ON" : "OFF")), true);
		}
		while (pinKey.consumeClick()) {
			config.pinAssist = !config.pinAssist;
			config.save();
			mc.player.displayClientMessage(Component.literal("SmartAim corner-pin: " + (config.pinAssist ? "ON" : "OFF")), true);
		}

		TRACKER.tick(mc, config);
		CONTROLLER.frame(mc, config, TRACKER, 1.0F); // fallback in case no frame callback ran
	}
}
