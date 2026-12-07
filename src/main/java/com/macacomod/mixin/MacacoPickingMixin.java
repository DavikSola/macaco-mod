package com.macacomod.mixin;

import com.macacomod.MacacoEntity;
import com.macacomod.collision.MacacoHitboxes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ProjectileUtil.class)
abstract class MacacoPickingMixin {
    @Inject(
            method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void macaco$pick(
            Entity source, Vec3 from, Vec3 to, AABB area,
            Predicate<Entity> matching, double limit,
            CallbackInfoReturnable<EntityHitResult> cir
    ) {
        var targets = source.level().getEntities(source, area.inflate(1.5), matching);
        if (targets.stream().noneMatch(entity -> entity instanceof MacacoEntity)) return;

        EntityHitResult best = null;
        double nearest = limit;

        for (Entity target : targets) {
            Vec3 point;
            if (target instanceof MacacoEntity monkey) {
                point = MacacoHitboxes.intersection(monkey, from, to);
            } else {
                if (!target.getBoundingBox().intersects(area)) continue;
                AABB bounds = target.getBoundingBox().inflate(target.getPickRadius());
                point = bounds.contains(from) ? from : bounds.clip(from, to).orElse(null);
            }

            if (point == null) continue;
            double distance = from.distanceToSqr(point);
            if (distance == 0 && !target.canBePickedFromInside()) continue;
            if (distance > limit || (best != null && distance >= nearest)) continue;
            if (target.getRootVehicle() == source.getRootVehicle() && nearest != 0) continue;

            best = new EntityHitResult(target, point);
            nearest = distance;
        }
        cir.setReturnValue(best);
    }

    private static boolean macaco$arrow(Entity entity) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        return id.equals("minecraft:arrow") || id.equals("minecraft:spectral_arrow");
    }

    @Inject(
            method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void macaco$arrowHit(
            Level level, Entity source, Vec3 from, Vec3 to, AABB area,
            Predicate<Entity> matching, float margin,
            CallbackInfoReturnable<EntityHitResult> cir
    ) {
        if (!macaco$arrow(source)) return;

        var candidates = level.getEntities(source, area.inflate(1.5), matching);
        if (candidates.stream().noneMatch(entity -> entity instanceof MacacoEntity)) return;

        EntityHitResult best = null;
        double nearest = Double.POSITIVE_INFINITY;

        for (Entity target : candidates) {
            Vec3 point;
            if (target instanceof MacacoEntity monkey) {
                point = MacacoHitboxes.intersection(monkey, from, to);
            } else {
                if (!target.getBoundingBox().intersects(area)) continue;
                point = target.getBoundingBox().inflate(margin).clip(from, to).orElse(null);
            }

            if (point == null) continue;
            double distance = from.distanceToSqr(point);
            if (distance < nearest) {
                best = new EntityHitResult(target, point);
                nearest = distance;
            }
        }
        cir.setReturnValue(best);
    }

    @Inject(
            method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;ZZ)Ljava/util/Collection;",
            at = @At("RETURN"),
            cancellable = true
    )
    private static void macaco$many(
            Level level, Entity source, Vec3 from, Vec3 to, AABB area,
            Predicate<Entity> matching, float margin, ClipContext.Block clipType,
            boolean includeFromEntity, boolean projectSurface,
            CallbackInfoReturnable<Collection<EntityHitResult>> cir
    ) {
        if (!(source instanceof Player) && !macaco$arrow(source)) return;
        if (projectSurface) return;

        var targets = level.getEntities(source, area.inflate(1.5), matching);
        if (targets.stream().noneMatch(entity -> entity instanceof MacacoEntity)) return;

        var hits = new ArrayList<EntityHitResult>();
        for (var hit : cir.getReturnValue()) {
            if (!(hit.getEntity() instanceof MacacoEntity)) hits.add(hit);
        }

        Vec3 end = level.clip(new ClipContext(
                from, to, clipType, ClipContext.Fluid.NONE, source
        )).getLocation();

        for (Entity target : targets) {
            if (target instanceof MacacoEntity monkey) {
                Vec3 point = MacacoHitboxes.intersection(monkey, from, end);
                if (point != null
                        && (includeFromEntity || point.distanceToSqr(from) > 1.0e-12)) {
                    hits.add(new EntityHitResult(target, point));
                }
            }
        }

        hits.sort(Comparator.comparingDouble(
                hit -> from.distanceToSqr(hit.getLocation())
        ));
        cir.setReturnValue(hits);
    }
}
