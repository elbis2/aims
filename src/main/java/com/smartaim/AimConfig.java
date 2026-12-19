package com.smartaim;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/** Settings, stored in .minecraft/config/smartaim.properties */
public final class AimConfig {
	public boolean enabled = true;
	/** Pick the hit point that pushes the enemy into walls / corners (KB sword pushes along your yaw). */
	public boolean pinAssist = true;
	/** Targets farther than this (blocks) are ignored. */
	public double range = 6.0;
	/** Melee reach (blocks). Vanilla = 3.0. */
	public double reach = 3.0;
	/** Field of view (degrees, total) used when picking a NEW target. */
	public double fov = 240.0;
	/** Aim speed. 30 = very fast, 200+ = instant snap. */
	public double speed = 30.0;
	/** Mouse speed (deg/s) at which the aim assist fully lets go of the camera. */
	public double releaseSpeed = 450.0;
	/** How many ticks ahead the enemy movement is predicted. */
	public double leadTicks = 1.5;
	/** Ticks the lock stays on a target after it was hurt (combo lock). */
	public int comboHoldTicks = 14;
	/** Ticks the lock survives when the target is briefly out of sight. */
	public int lostGraceTicks = 8;
	/** How much better a new target has to be (in score) to steal the lock. */
	public double switchMargin = 1.5;
	/** Prefer targets stuck in cobwebs. */
	public boolean webbedFirst = true;
	public boolean aimInvisible = true;
	/** Manual-only mode: the aim ONLY works on the player you locked with the lock key. */
	public boolean manualOnly = false;
	/** Max angle (degrees) between crosshair and a player for the lock key to grab him. */
	public double lockAngle = 40.0;
	/** Ticks a locked target may stay out of sight before the lock is released (20 ticks = 1 s). */
	public int manualLostTicks = 60;
	/** Comma separated. Item id endings that count as an aim weapon: sword,axe,mace,spear,stick ... */
	public String weapons = "sword";
	/** Comma separated player names that are never targeted. */
	public String friends = "";

	private transient Set<String> weaponSet = new HashSet<>();
	private transient Set<String> friendSet = new HashSet<>();

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("smartaim.properties");
	}

	public static AimConfig load() {
		AimConfig c = new AimConfig();
		Path p = path();
		if (Files.exists(p)) {
			Properties props = new Properties();
			try (InputStream in = Files.newInputStream(p)) {
				props.load(in);
				c.enabled = bool(props, "enabled", c.enabled);
				c.pinAssist = bool(props, "pinAssist", c.pinAssist);
				c.range = num(props, "range", c.range);
				c.reach = num(props, "reach", c.reach);
				c.fov = num(props, "fov", c.fov);
				c.speed = num(props, "speed", c.speed);
				c.releaseSpeed = num(props, "releaseSpeed", c.releaseSpeed);
				c.leadTicks = num(props, "leadTicks", c.leadTicks);
				c.comboHoldTicks = (int) num(props, "comboHoldTicks", c.comboHoldTicks);
				c.lostGraceTicks = (int) num(props, "lostGraceTicks", c.lostGraceTicks);
				c.switchMargin = num(props, "switchMargin", c.switchMargin);
				c.webbedFirst = bool(props, "webbedFirst", c.webbedFirst);
				c.aimInvisible = bool(props, "aimInvisible", c.aimInvisible);
				c.manualOnly = bool(props, "manualOnly", c.manualOnly);
				c.lockAngle = num(props, "lockAngle", c.lockAngle);
				c.manualLostTicks = (int) num(props, "manualLostTicks", c.manualLostTicks);
				c.weapons = props.getProperty("weapons", c.weapons);
				c.friends = props.getProperty("friends", c.friends);
			} catch (IOException | RuntimeException ignored) {
				// broken file -> defaults
			}
		}
		c.rebuild();
		c.save();
		return c;
	}

	public void save() {
		Properties props = new Properties();
		props.setProperty("enabled", String.valueOf(enabled));
		props.setProperty("pinAssist", String.valueOf(pinAssist));
		props.setProperty("range", String.valueOf(range));
		props.setProperty("reach", String.valueOf(reach));
		props.setProperty("fov", String.valueOf(fov));
		props.setProperty("speed", String.valueOf(speed));
		props.setProperty("releaseSpeed", String.valueOf(releaseSpeed));
		props.setProperty("leadTicks", String.valueOf(leadTicks));
		props.setProperty("comboHoldTicks", String.valueOf(comboHoldTicks));
		props.setProperty("lostGraceTicks", String.valueOf(lostGraceTicks));
		props.setProperty("switchMargin", String.valueOf(switchMargin));
		props.setProperty("webbedFirst", String.valueOf(webbedFirst));
		props.setProperty("aimInvisible", String.valueOf(aimInvisible));
		props.setProperty("manualOnly", String.valueOf(manualOnly));
		props.setProperty("lockAngle", String.valueOf(lockAngle));
		props.setProperty("manualLostTicks", String.valueOf(manualLostTicks));
		props.setProperty("weapons", weapons);
		props.setProperty("friends", friends);
		try (OutputStream out = Files.newOutputStream(path())) {
			props.store(out, "SmartAim settings - weapons: sword,axe,mace,spear,stick | friends: name1,name2 | speed 200+ = instant snap");
		} catch (IOException ignored) {
		}
	}

	private void rebuild() {
		weaponSet = split(weapons);
		friendSet = split(friends);
	}

	private static Set<String> split(String s) {
		Set<String> out = new HashSet<>();
		for (String part : s.split(",")) {
			String t = part.trim().toLowerCase();
			if (!t.isEmpty()) out.add(t);
		}
		return out;
	}

	public Set<String> weaponKeys() {
		return weaponSet;
	}

	public boolean isFriend(String name) {
		return friendSet.contains(name.toLowerCase());
	}

	private static double num(Properties p, String key, double def) {
		try {
			return Double.parseDouble(p.getProperty(key, String.valueOf(def)).trim());
		} catch (NumberFormatException e) {
			return def;
		}
	}

	private static boolean bool(Properties p, String key, boolean def) {
		String v = p.getProperty(key);
		return v == null ? def : Boolean.parseBoolean(v.trim());
	}
}
