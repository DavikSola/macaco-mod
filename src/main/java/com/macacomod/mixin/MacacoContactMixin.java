package com.macacomod.mixin;

import com.macacomod.MacacoEntity;
import com.macacomod.collision.MacacoHitboxes;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class MacacoContactMixin {
    @Inject(
            method = "push(Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void macaco$contact(Entity other, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;

        if (self instanceof MacacoEntity monkey
                && MacacoHitboxes.volumes(monkey).stream()
                        .noneMatch(volume -> MacacoHitboxes.overlaps(
                                volume, other.getBoundingBox()
                        ))) {
            ci.cancel();
        } else if (other instanceof MacacoEntity monkey
                && MacacoHitboxes.volumes(monkey).stream()
                        .noneMatch(volume -> MacacoHitboxes.overlaps(
                                volume, self.getBoundingBox()
                        ))) {
            ci.cancel();
        }
    }
}
