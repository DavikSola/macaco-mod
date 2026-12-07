package com.macacomod.collision;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GeometryCheck {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(
                MacacoHitboxes.sample(
                        com.google.gson.JsonParser.parseString("{\"vector\":[1,2,3]}"),
                        0.5
                ).equals(new Vec3(1, 2, 3)),
                "vetor constante em objeto"
        );
        check(
                MacacoHitboxes.sample(
                        com.google.gson.JsonParser.parseString("[1,2,3]"),
                        0.5
                ).equals(new Vec3(1, 2, 3)),
                "vetor constante em array"
        );
        check(
                MacacoHitboxes.sample(
                        com.google.gson.JsonParser.parseString(
                                "{\"0\":{\"vector\":[0,0,0]},\"1\":{\"vector\":[2,4,6]}}"
                        ),
                        0.5
                ).equals(new Vec3(1, 2, 3)),
                "interpolação de keyframes"
        );

        var volume = new MacacoHitboxes.Volume(
                Vec3.ZERO,
                new Vec3(1, 0, 0),
                new Vec3(0, 1, 0),
                new Vec3(0, 0, 1)
        );
        check(
                Math.abs(volume.hit(new Vec3(-1, 0.5, 0.5), new Vec3(1, 0.5, 0.5)) - 0.5) < 1.0e-9,
                "raio"
        );
        check(
                !Double.isFinite(volume.hit(new Vec3(-1, 2, 0.5), new Vec3(1, 2, 0.5))),
                "vão"
        );
        check(
                MacacoHitboxes.overlaps(volume, new AABB(0.5, 0.5, 0.5, 2, 2, 2)),
                "contato"
        );
        check(
                !MacacoHitboxes.overlaps(volume, new AABB(2, 2, 2, 3, 3, 3)),
                "separação"
        );

        for (int pose = 0; pose < 9; pose++) {
            for (int tick = 0; tick < 40; tick++) {
                var shapes = MacacoHitboxes.pose(
                        pose, tick / 20.0, Vec3.ZERO, 0, false, 0.78
                );
                check(shapes.size() == 16, "16 volumes na pose " + pose);
                for (var shape : shapes) {
                    check(
                            shape.x().lengthSqr() > 0
                                    && shape.y().lengthSqr() > 0
                                    && shape.z().lengthSqr() > 0,
                            "volume válido"
                    );
                }
            }
        }

        check(
                !MacacoHitboxes.pose(1, 0, Vec3.ZERO, 0, false, 0.78)
                        .equals(MacacoHitboxes.pose(1, 0.5, Vec3.ZERO, 0, false, 0.78)),
                "animação"
        );
        System.out.println("Geometria: 9 poses, 360 amostras e testes de interseção OK.");
    }
}
