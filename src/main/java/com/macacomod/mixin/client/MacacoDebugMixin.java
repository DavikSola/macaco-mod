package com.macacomod.mixin.client;

import com.macacomod.MacacoEntity;
import com.macacomod.collision.MacacoHitboxes;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityHitboxDebugRenderer.class)
abstract class MacacoDebugMixin {
    @Inject(method = "showHitboxes", at = @At("HEAD"), cancellable = true)
    private void macaco$debug(
            Entity entity, float partialTicks, boolean server, CallbackInfo ci
    ) {
        if (!(entity instanceof MacacoEntity monkey)) return;

        var offset = server
                ? net.minecraft.world.phys.Vec3.ZERO
                : entity.getPosition(partialTicks).subtract(entity.position());

        for (var volume : MacacoHitboxes.volumes(monkey)) {
            for (int index = 0; index < 8; index++) {
                for (int bit : new int[]{1, 2, 4}) {
                    if ((index & bit) == 0) {
                        Gizmos.line(
                                volume.corner(index).add(offset),
                                volume.corner(index | bit).add(offset),
                                server ? 0xff00ff00 : 0xffffffff
                        );
                    }
                }
            }
        }
        ci.cancel();
    }
}
