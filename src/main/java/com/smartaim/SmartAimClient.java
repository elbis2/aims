package com.smartaim;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

public class SmartAimClient implements ClientModInitializer {
	public static final String MOD_ID = "smartaim";

	private static AimConfig config;
	private static KeyMapping toggleKey;
	private static KeyMapping pinKey;
	private static KeyMapping lockKey;
	private static KeyMapping cycleKey;
	private static KeyMapping manualKey;
	private static final TargetTracker TRACKER = new TargetTracker();
	private static final AimController CONTROLLER = new AimController();

	@Override
	public void onInitializeClient() {
		config = AimConfig.load();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		toggleKey = register("key.smartaim.toggle", GLFW.GLFW_KEY_R, category);     // SmartAim on/off
		pinKey = register("key.smartaim.pin", GLFW.GLFW_KEY_G, category);           // corner-pin aim on/off
		lockKey = register("key.smartaim.lock", GLFW.GLFW_KEY_V, category);         // lock / unlock the player under the crosshair
		cycleKey = register("key.smartaim.cycle", GLFW.GLFW_KEY_Z, category);       // jump to the next visible player
		manualKey = register("key.smartaim.manual", GLFW.GLFW_KEY_H, category);     // manual-only mode on/off

		ClientTickEvents.END_CLIENT_TICK.register(SmartAimClient::onTick);

		// runs every rendered frame -> buttery smooth camera movement + small lock indicator
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "aim_frame"), (graphics, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			CONTROLLER.frame(mc, config, TRACKER, delta.getGameTimeDeltaPartialTick(false));
			drawHud(graphics, mc);
		});
	}

	private static KeyMapping register(String name, int key, KeyMapping.Category category) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, key, category));
	}

	private static void say(Minecraft mc, String text) {
		if (text != null && mc.player != null) {
			mc.player.displayClientMessage(Component.literal(text), true);
		}
	}

	private static void onTick(Minecraft mc) {
		if (mc.player == null) return;

		while (toggleKey.consumeClick()) {
			config.enabled = !config.enabled;
			config.save();
			say(mc, "SmartAim: " + (config.enabled ? "ON" : "OFF"));
		}
		while (pinKey.consumeClick()) {
			config.pinAssist = !config.pinAssist;
			config.save();
			say(mc, "SmartAim corner-pin: " + (config.pinAssist ? "ON" : "OFF"));
		}
		while (manualKey.consumeClick()) {
			config.manualOnly = !config.manualOnly;
			config.save();
			say(mc, config.manualOnly
					? "SmartAim MANUAL: aims only at the player you lock (V)"
					: "SmartAim AUTO: picks targets for you, V still locks");
		}
		while (lockKey.consumeClick()) {
			say(mc, TRACKER.toggleLock(mc, config));
		}
		while (cycleKey.consumeClick()) {
			say(mc, TRACKER.cycle(mc, config));
		}

		TRACKER.tick(mc, config);
		say(mc, TRACKER.pollMessage());
		CONTROLLER.frame(mc, config, TRACKER, 1.0F); // fallback in case no frame callback ran
	}

	private static void drawHud(GuiGraphics graphics, Minecraft mc) {
		if (mc.player == null || config == null || !config.enabled || mc.options.hideGui) return;
		String text = null;
		Player locked = TRACKER.manualTarget();
		if (locked != null) {
			text = "LOCK: " + locked.getName().getString() + "  " + (int) Math.ceil(locked.getHealth()) + " HP";
		} else if (config.manualOnly) {
			text = "MANUAL MODE: aim at a player and press V";
		}
		if (text == null) return;
		int x = (graphics.guiWidth() - mc.font.width(text)) / 2;
		graphics.drawString(mc.font, text, x, 14, 0xFFFF5555, true);
	}
}
