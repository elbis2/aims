package com.smartaim;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Runs every rendered frame (and once per tick as a fallback) and steers the camera toward the aim point.
 * The assist backs off smoothly the moment YOU move the mouse, so it never fights you.
 */
public final class AimController {
	private long lastNanos;
	private boolean haveTime;
	private boolean haveLast;
	private float lastYaw;
	private float lastPitch;
	private double engage = 1.0;

	public void frame(Minecraft mc, AimConfig cfg, TargetTracker tracker, float partial) {
		long now = System.nanoTime();
		double dt = haveTime ? (now - lastNanos) / 1.0E9 : 0.016;
		haveTime = true;
		lastNanos = now;
		if (dt < 1.0E-4) return;
		dt = Math.min(dt, 0.1);

		LocalPlayer me = mc.player;
		if (me == null || !tracker.active() || !TargetTracker.allowed(mc, cfg)) {
			haveLast = false;
			engage = 1.0;
			return;
		}
		Vec3 point = tracker.aimPoint(partial, cfg);
		if (point == null) return;

		float yaw = me.getYRot();
		float pitch = me.getXRot();

		// how fast did YOU move the mouse since the last frame? (my own rotation is subtracted via lastYaw/lastPitch)
		double userSpeed = 0.0;
		if (haveLast) {
			double dyaw = wrap(yaw - lastYaw);
			double dpitch = pitch - lastPitch;
			userSpeed = Math.hypot(dyaw, dpitch) / dt;
		}
		double allowed = 1.0 - TargetTracker.clamp(userSpeed / Math.max(1.0, cfg.releaseSpeed), 0.0, 1.0);
		if (allowed < engage) engage = allowed;                         // let go instantly
		else engage = Math.min(allowed, engage + dt / 0.12);            // take back over in ~0.12 s

		Vec3 eye = me.getEyePosition(partial);
		double dx = point.x - eye.x;
		double dy = point.y - eye.y;
		double dz = point.z - eye.z;
		double targetYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
		double targetPitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));

		double errYaw = wrap(targetYaw - yaw);
		double errPitch = targetPitch - pitch;

		double alpha = cfg.speed >= 200.0 ? 1.0 : 1.0 - Math.exp(-Math.max(0.0, cfg.speed) * dt);
		alpha *= engage;

		float stepYaw = (float) (errYaw * alpha);
		float newPitch = (float) TargetTracker.clamp(pitch + errPitch * alpha, -90.0, 90.0);
		float stepPitch = newPitch - pitch;

		me.setYRot(yaw + stepYaw);
		me.setXRot(newPitch);
		// keep the render interpolation smooth, exactly like the mouse does
		me.yRotO += stepYaw;
		me.xRotO += stepPitch;

		lastYaw = me.getYRot();
		lastPitch = me.getXRot();
		haveLast = true;
	}

	private static double wrap(double a) {
		a %= 360.0;
		if (a >= 180.0) a -= 360.0;
		if (a < -180.0) a += 360.0;
		return a;
	}
}
