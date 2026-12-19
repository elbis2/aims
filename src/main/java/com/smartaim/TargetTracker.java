package com.smartaim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Runs every client tick: decides IF the aim may be active, WHO the target is (sticky, combo-aware)
 * and WHERE on the hitbox to hit (reliable + pushes the enemy into walls/corners).
 */
public final class TargetTracker {
	private static final double[] SIDE = {0.2, 0.5, 0.8};
	private static final double[] HEIGHT = {0.45, 0.68, 0.88};

	private Player target;
	/** Player you locked yourself (lock key). Beats all automatic target picking. */
	private Player manual;
	private int manualLost;
	private ClientLevel lastLevel;
	private String message;
	private int lostTicks;
	private int comboTicks;
	private boolean active;
	// aim point inside the target hitbox, as fractions of the box (x, y, z)
	private double fx = 0.5, fy = 0.68, fz = 0.5;

	public boolean active() {
		return active && target != null;
	}

	public Player target() {
		return target;
	}

	public Player manualTarget() {
		return manual;
	}

	/** One-shot text for the action bar (lock lost, etc.), or null. */
	public String pollMessage() {
		String m = message;
		message = null;
		return m;
	}

	/** Lock key: grab the player closest to your crosshair, or release the current lock. */
	public String toggleLock(Minecraft mc, AimConfig cfg) {
		LocalPlayer me = mc.player;
		ClientLevel level = mc.level;
		if (me == null || level == null) return null;
		if (manual != null) {
			String name = manual.getName().getString();
			manual = null;
			manualLost = 0;
			return "Lock released: " + name + (cfg.manualOnly ? "" : " (auto mode)");
		}
		Vec3 eye = me.getEyePosition();
		Vec3 look = lookVector(me.getYRot(), me.getXRot());
		double maxAngle = Math.toRadians(cfg.lockAngle);
		Player best = null;
		double bestScore = Double.MAX_VALUE;
		for (Player p : level.players()) {
			if (!valid(me, p, cfg)) continue;
			AABB box = p.getBoundingBox();
			double dist = distanceToBox(eye, box);
			if (dist > cfg.range + 6.0) continue;
			double angle = angleToBox(eye, look, box);
			if (angle > maxAngle) continue;
			double score = angle + dist * 0.002;
			if (score < bestScore) {
				bestScore = score;
				best = p;
			}
		}
		if (best == null) return "No player near the crosshair";
		setManual(best);
		return "LOCK: " + best.getName().getString();
	}

	/** Cycle key: jump to the next visible player (nearest first). */
	public String cycle(Minecraft mc, AimConfig cfg) {
		LocalPlayer me = mc.player;
		ClientLevel level = mc.level;
		if (me == null || level == null) return null;
		final Vec3 eye = me.getEyePosition();
		List<Player> list = new ArrayList<>();
		for (Player p : level.players()) {
			if (!valid(me, p, cfg)) continue;
			AABB box = p.getBoundingBox();
			if (distanceToBox(eye, box) > cfg.range + 2.0) continue;
			if (!canSee(level, me, eye, box)) continue;
			list.add(p);
		}
		if (list.isEmpty()) return "No target in sight";
		list.sort(Comparator.comparingDouble(q -> distanceToBox(eye, q.getBoundingBox())));
		Player current = manual != null ? manual : target;
		int idx = list.indexOf(current);
		Player next = list.get((idx + 1) % list.size());
		setManual(next);
		return "LOCK: " + next.getName().getString();
	}

	private void setManual(Player p) {
		manual = p;
		manualLost = 0;
		target = p;
		lostTicks = 0;
		comboTicks = 0;
		resetAim();
	}

	private void checkManual(ClientLevel level, LocalPlayer me, Vec3 eye, AimConfig cfg) {
		String name = manual.getName().getString();
		if (!valid(me, manual, cfg)) {
			manual = null;
			message = "Lock lost: " + name + " (gone / dead)";
			return;
		}
		AABB box = manual.getBoundingBox();
		if (distanceToBox(eye, box) > Math.max(cfg.range + 6.0, 12.0)) {
			manual = null;
			message = "Lock lost: " + name + " (too far)";
			return;
		}
		if (canSee(level, me, eye, box)) {
			manualLost = 0;
		} else if (++manualLost > cfg.manualLostTicks) {
			manual = null;
			message = "Lock lost: " + name + " (out of sight)";
		}
	}

	private void reset() {
		target = null;
		lostTicks = 0;
		comboTicks = 0;
		active = false;
		resetAim();
	}

	private void resetAim() {
		fx = 0.5;
		fy = 0.68;
		fz = 0.5;
	}

	/** True when the situation allows aiming at all: weapon in hand, not eating/placing, no menu open. */
	public static boolean allowed(Minecraft mc, AimConfig cfg) {
		LocalPlayer me = mc.player;
		return me != null && mc.level != null && cfg.enabled && mc.screen == null
				&& !me.isSpectator() && !me.isDeadOrDying()
				&& !me.isUsingItem() && !mc.options.keyUse.isDown()
				&& WeaponFilter.holdingWeapon(me, cfg);
	}

	public void tick(Minecraft mc, AimConfig cfg) {
		active = false;
		LocalPlayer me = mc.player;
		ClientLevel level = mc.level;
		if (level != lastLevel) { // new world / server: forget everything
			lastLevel = level;
			manual = null;
			manualLost = 0;
			reset();
		}
		if (me == null || level == null) {
			manual = null;
			reset();
			return;
		}
		Vec3 eye = me.getEyePosition();
		if (manual != null) checkManual(level, me, eye, cfg);

		if (!allowed(mc, cfg)) {
			reset(); // the manual lock survives eating / placing webs / swapping items
			return;
		}

		// ---- manual lock: you decide who gets the aim
		if (manual != null) {
			if (target != manual) {
				target = manual;
				lostTicks = 0;
				comboTicks = 0;
				resetAim();
			}
			active = true;
			planAim(level, me, eye, target, cfg);
			return;
		}
		if (cfg.manualOnly) {
			reset();
			return;
		}

		// ---- automatic target picking
		Vec3 look = lookVector(me.getYRot(), me.getXRot());
		double halfFov = Math.toRadians(cfg.fov / 2.0);

		Player best = null;
		double bestScore = Double.MAX_VALUE;
		boolean bestVisible = false;

		for (Player p : level.players()) {
			if (!valid(me, p, cfg)) continue;
			boolean current = p == target;
			AABB box = p.getBoundingBox();
			double d = distanceToBox(eye, box);
			if (d > (current ? cfg.range + 1.5 : cfg.range)) continue;

			if (!current) {
				Vec3 toCenter = box.getCenter().subtract(eye);
				double len = toCenter.length();
				if (len > 1.0E-4 && Math.acos(clamp(toCenter.dot(look) / len, -1.0, 1.0)) > halfFov) continue;
			}

			boolean visible = canSee(level, me, eye, box);
			if (!visible && !current) continue;

			double score = d;
			if (cfg.webbedFirst && inWeb(level, p)) score -= 1.8;
			if (p.hurtTime > 0) score -= 0.8;
			float maxHp = p.getMaxHealth();
			if (maxHp > 0.0F) score -= (1.0 - Math.min(1.0, p.getHealth() / maxHp)) * 1.2;
			if (!visible) score += 3.0;
			if (current) {
				score -= cfg.switchMargin;          // sticky: a new target has to be clearly better
				if (comboTicks > 0) score -= 100.0; // combo lock: never let go while the enemy is in hit-stun
			}
			if (score < bestScore) {
				bestScore = score;
				best = p;
				bestVisible = visible;
			}
		}

		if (best == null) {
			reset();
			return;
		}
		if (best != target) {
			target = best;
			lostTicks = 0;
			comboTicks = 0;
			resetAim();
		}
		if (bestVisible) lostTicks = 0;
		else lostTicks++;
		if (lostTicks > cfg.lostGraceTicks) {
			reset();
			return;
		}
		if (target.hurtTime > 0) comboTicks = cfg.comboHoldTicks;
		else if (comboTicks > 0) comboTicks--;

		active = true;
		planAim(level, me, eye, target, cfg);
	}

	/** Where to aim this frame (interpolated target position + movement prediction), or null. */
	public Vec3 aimPoint(float partial, AimConfig cfg) {
		Player t = target;
		if (t == null) return null;
		double ix = t.xo + (t.getX() - t.xo) * partial;
		double iy = t.yo + (t.getY() - t.yo) * partial;
		double iz = t.zo + (t.getZ() - t.zo) * partial;
		AABB box = t.getBoundingBox().move(ix - t.getX(), iy - t.getY(), iz - t.getZ());
		Vec3 p = pointIn(box, fx, fy, fz);

		double vx = t.getX() - t.xo;
		double vy = t.getY() - t.yo;
		double vz = t.getZ() - t.zo;
		double hv = Math.hypot(vx, vz);
		if (hv > 1.0) { // teleport / lag spike, ignore
			vx = 0.0;
			vz = 0.0;
		}
		if (Math.abs(vy) > 1.0) vy = 0.0;

		double x = clamp(p.x + vx * cfg.leadTicks, box.minX - 0.1, box.maxX + 0.1);
		double y = clamp(p.y + vy * cfg.leadTicks * 0.5, box.minY + 0.2, box.maxY - 0.1);
		double z = clamp(p.z + vz * cfg.leadTicks, box.minZ - 0.1, box.maxZ + 0.1);
		return new Vec3(x, y, z);
	}

	// ---------------------------------------------------------------- aim point planning

	private void planAim(ClientLevel level, LocalPlayer me, Vec3 eye, Player t, AimConfig cfg) {
		AABB box = t.getBoundingBox();
		if (!cfg.pinAssist || distanceToBox(eye, box) > cfg.reach + 0.6) {
			resetAim();
			return;
		}
		double currentScore = scorePoint(level, me, eye, t, box, fx, fy, fz, cfg);
		double bestScore = -1.0E9;
		double bx = fx, by = fy, bz = fz;
		for (double sx : SIDE) {
			for (double sz : SIDE) {
				for (double h : HEIGHT) {
					double s = scorePoint(level, me, eye, t, box, sx, h, sz, cfg);
					if (s > bestScore) {
						bestScore = s;
						bx = sx;
						by = h;
						bz = sz;
					}
				}
			}
		}
		if (bestScore > currentScore + 0.3) { // hysteresis: no jittering between points
			fx = bx;
			fy = by;
			fz = bz;
		}
	}

	/**
	 * Higher = better hit point.
	 * - the hit has to land (inside reach, nothing in the way)
	 * - closer to the middle of the hitbox = safer against lag/strafing
	 * - Knockback / sprint knockback pushes the enemy along YOUR yaw, which is the horizontal direction
	 *   of this ray. If that push ends in a wall within ~3 blocks, the enemy stays pinned and the combo continues.
	 */
	private double scorePoint(ClientLevel level, LocalPlayer me, Vec3 eye, Player t, AABB box,
							  double sx, double sy, double sz, AimConfig cfg) {
		Vec3 p = pointIn(box, sx, sy, sz);
		Vec3 dir = p.subtract(eye);
		double len = dir.length();
		if (len < 1.0E-4) return -1.0E9;

		Optional<Vec3> hit = box.clip(eye, eye.add(dir.scale(8.0 / len)));
		if (hit.isEmpty()) return -1.0E9;
		Vec3 entry = hit.get();
		double hitDist = eye.distanceTo(entry);

		BlockHitResult blocked = level.clip(new ClipContext(eye, entry, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
		if (blocked.getType() != HitResult.Type.MISS) return -1.0E9;

		double score = 0.0;
		if (hitDist > cfg.reach) score -= 4.0;
		score -= 0.15 * hitDist;
		score -= 0.9 * (Math.abs(sx - 0.5) + Math.abs(sz - 0.5));
		score -= 0.5 * Math.abs(sy - 0.68);

		double hl = Math.hypot(dir.x, dir.z);
		if (hl > 1.0E-4) {
			double hx = dir.x / hl;
			double hz = dir.z / hl;
			for (int i = 1; i <= 5; i++) {
				double k = i * 0.55;
				double px = t.getX() + hx * k;
				double pz = t.getZ() + hz * k;
				if (solidAt(level, px, t.getY() + 0.1, pz) || solidAt(level, px, t.getY() + 1.1, pz)) {
					score += 3.2 - k; // wall right behind the enemy = big bonus
					break;
				}
			}
		}
		return score;
	}

	// ---------------------------------------------------------------- helpers

	private static boolean valid(LocalPlayer me, Player p, AimConfig cfg) {
		if (p == me || p.isRemoved() || p.isSpectator() || p.isDeadOrDying()) return false;
		if (!cfg.aimInvisible && p.isInvisible()) return false;
		return !cfg.isFriend(p.getName().getString());
	}

	private static boolean inWeb(ClientLevel level, Player p) {
		BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.1, p.getZ());
		BlockPos chest = BlockPos.containing(p.getX(), p.getY() + 1.1, p.getZ());
		return level.getBlockState(feet).is(Blocks.COBWEB) || level.getBlockState(chest).is(Blocks.COBWEB);
	}

	private static boolean solidAt(ClientLevel level, double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y, z);
		BlockState state = level.getBlockState(pos);
		return !state.getCollisionShape(level, pos, CollisionContext.empty()).isEmpty();
	}

	private static boolean canSee(ClientLevel level, LocalPlayer me, Vec3 eye, AABB box) {
		Vec3 c = box.getCenter();
		Vec3[] points = {
				c,
				new Vec3(c.x, box.maxY - 0.15, c.z),
				new Vec3(c.x, box.minY + 0.3, c.z)
		};
		for (Vec3 pt : points) {
			BlockHitResult r = level.clip(new ClipContext(eye, pt, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
			if (r.getType() == HitResult.Type.MISS) return true;
		}
		return false;
	}

	private static Vec3 pointIn(AABB box, double fx, double fy, double fz) {
		return new Vec3(
				box.minX + (box.maxX - box.minX) * fx,
				box.minY + (box.maxY - box.minY) * fy,
				box.minZ + (box.maxZ - box.minZ) * fz);
	}

	private static double distanceToBox(Vec3 p, AABB b) {
		double dx = Math.max(Math.max(b.minX - p.x, 0.0), p.x - b.maxX);
		double dy = Math.max(Math.max(b.minY - p.y, 0.0), p.y - b.maxY);
		double dz = Math.max(Math.max(b.minZ - p.z, 0.0), p.z - b.maxZ);
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Angle (radians) between the crosshair and the player, minus the angular size of his body. */
	private static double angleToBox(Vec3 eye, Vec3 look, AABB box) {
		Vec3 c = box.getCenter().subtract(eye);
		double len = c.length();
		if (len < 1.0E-4) return 0.0;
		double angle = Math.acos(clamp(c.dot(look) / len, -1.0, 1.0));
		return Math.max(0.0, angle - Math.atan2(0.45, len));
	}

	static Vec3 lookVector(float yawDeg, float pitchDeg) {
		double yaw = Math.toRadians(yawDeg);
		double pitch = Math.toRadians(pitchDeg);
		double cp = Math.cos(pitch);
		return new Vec3(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp);
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : Math.min(v, hi);
	}
}
