package com.macacomod.collision;

import com.macacomod.MacacoEntity;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** Volumes orientados calculados a partir do modelo e da animação ativa. */
public final class MacacoHitboxes {
    private MacacoHitboxes() {}

    private static final String ROOT = "/assets/macaco-mod/geckolib/";
    private static final String[] POSES = {
        "animation.macaco.idle",
        "animation.macaco.run",
        "animation.macaco.jump",
        "animation.macaco.sleep_start",
        "animation.macaco.sleep_hold",
        "animation.macaco.sleep_end",
        "animation.macaco.run_pe",
        "animation.macaco.run",
        "animation.macaco.eating"
    };

    private record Bone(String parent, Vec3 pivot, Vec3 rotation, JsonArray cubes) {}

    private static JsonObject load(String name) {
        try (var stream = MacacoHitboxes.class.getResourceAsStream(ROOT + name)) {
            if (stream == null) {
                throw new IllegalStateException("Recurso ausente: " + name);
            }
            return JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)
            ).getAsJsonObject();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static Map<String, Bone> loadBones(String model) {
        var out = new LinkedHashMap<String, Bone>();
        var bones = load(model)
                .getAsJsonArray("minecraft:geometry")
                .get(0).getAsJsonObject()
                .getAsJsonArray("bones");

        for (var element : bones) {
            var bone = element.getAsJsonObject();
            out.put(
                    bone.get("name").getAsString(),
                    new Bone(
                            bone.has("parent") ? bone.get("parent").getAsString() : null,
                            vector(bone.get("pivot")),
                            vector(bone.get("rotation")),
                            bone.has("cubes") ? bone.getAsJsonArray("cubes") : new JsonArray()
                    )
            );
        }
        return Collections.unmodifiableMap(out);
    }

    private static final Map<String, Bone> NORMAL_BONES =
            loadBones("models/entity/macaco.geo.json");
    private static final Map<String, Bone> CLIMB_BONES =
            loadBones("models/entity/macaco.run.pe.geo.json");
    private static final Map<String, Bone> SLEEP_BONES =
            loadBones("models/entity/macaco.sleep.geo.json");
    private static final JsonObject ANIMATIONS =
            load("animations/entity/macaco.animation.json").getAsJsonObject("animations");

    private static Vec3 vector(JsonElement element) {
        if (element == null || element.isJsonNull()) return Vec3.ZERO;
        if (element.isJsonObject()) {
            return vector(element.getAsJsonObject().get("vector"));
        }
        var array = element.getAsJsonArray();
        return new Vec3(
                array.get(0).getAsDouble(),
                array.get(1).getAsDouble(),
                array.get(2).getAsDouble()
        );
    }

    static Vec3 sample(JsonElement channel, double time) {
        if (channel == null || channel.isJsonNull()) return Vec3.ZERO;
        if (channel.isJsonArray()) return vector(channel);
        if (channel.isJsonObject() && channel.getAsJsonObject().has("vector")) {
            return vector(channel);
        }

        var frames = new TreeMap<Double, Vec3>();
        for (var entry : channel.getAsJsonObject().entrySet()) {
            frames.put(Double.parseDouble(entry.getKey()), vector(entry.getValue()));
        }
        if (frames.isEmpty()) return Vec3.ZERO;

        var before = frames.floorEntry(time);
        var after = frames.ceilingEntry(time);
        if (before == null) return frames.firstEntry().getValue();
        if (after == null || before.getKey().equals(after.getKey())) {
            return before.getValue();
        }

        double amount = (time - before.getKey()) / (after.getKey() - before.getKey());
        return before.getValue().add(
                after.getValue().subtract(before.getValue()).scale(amount)
        );
    }

    // Convenção de coordenadas do modelo Bedrock usado pelo GeckoLib.
    private static Vec3 mirror(Vec3 point) {
        return new Vec3(-point.x, point.y, point.z);
    }

    private static Vec3 rotate(Vec3 point, Vec3 rotation) {
        // GeckoLib converte as rotações Bedrock para o espaço Java assim:
        // X e Y invertidos; Z mantido. A hitbox precisa usar a mesma convenção.
        return point
                .xRot((float) Math.toRadians(-rotation.x))
                .yRot((float) Math.toRadians(-rotation.y))
                .zRot((float) Math.toRadians(rotation.z));
    }

    private static Vec3 around(Vec3 point, Vec3 pivot, Vec3 rotation) {
        return rotate(point.subtract(pivot), rotation).add(pivot);
    }

    private record Transform(Vec3 rotation, Vec3 offset) {}

    private static Vec3 point(
            Vec3 raw,
            JsonObject cube,
            String boneName,
            Map<String, Bone> bones,
            Map<String, Transform> transforms,
            Vec3 feet,
            float yaw,
            boolean inverted,
            double height
    ) {
        Vec3 result = mirror(raw);
        result = around(
                result,
                mirror(vector(cube.get("pivot"))),
                vector(cube.get("rotation"))
        );

        String current = boneName;
        while (current != null) {
            Bone bone = bones.get(current);
            if (bone == null) break;

            Transform transform = transforms.get(current);
            result = around(
                    result,
                    mirror(bone.pivot),
                    bone.rotation.add(transform.rotation)
            ).add(mirror(transform.offset));

            current = bone.parent;
        }

        result = result.scale(1.0 / 16.0);
        if (inverted) {
            // Mesmo pivô usado por MacacoRenderer: translada para cima e
            // gira 180 graus no eixo Z para deixar o corpo de cabeça para baixo.
            result = result.zRot((float) Math.PI).add(0, height + 0.45, 0);
        }

        return result.yRot((float) Math.toRadians(180 - yaw)).add(feet);
    }

    public record Volume(Vec3 origin, Vec3 x, Vec3 y, Vec3 z) {
        public Vec3 corner(int index) {
            return origin
                    .add((index & 1) != 0 ? x : Vec3.ZERO)
                    .add((index & 2) != 0 ? y : Vec3.ZERO)
                    .add((index & 4) != 0 ? z : Vec3.ZERO);
        }

        public double hit(Vec3 from, Vec3 to) {
            Vec3 relative = from.subtract(origin);
            Vec3 direction = to.subtract(from);
            double low = 0;
            double high = 1;

            for (Vec3 axis : new Vec3[]{x, y, z}) {
                double lengthSquared = axis.lengthSqr();
                if (lengthSquared < 1.0e-12) return Double.POSITIVE_INFINITY;

                double start = relative.dot(axis) / lengthSquared;
                double delta = direction.dot(axis) / lengthSquared;
                if (Math.abs(delta) < 1.0e-10) {
                    if (start < 0 || start > 1) return Double.POSITIVE_INFINITY;
                    continue;
                }

                double first = -start / delta;
                double second = (1 - start) / delta;
                low = Math.max(low, Math.min(first, second));
                high = Math.min(high, Math.max(first, second));
                if (low > high) return Double.POSITIVE_INFINITY;
            }
            return low;
        }
    }

    public static List<Volume> volumes(MacacoEntity entity) {
        Map<String, Bone> bones;
        int pose = entity.collisionPose();
        if (entity.isSleepingForTexture() || (pose >= 3 && pose <= 5)) {
            bones = SLEEP_BONES;
        } else if (entity.isClimbingLeafWall() || entity.onClimbable()
                || pose == 6 || pose == 7) {
            bones = CLIMB_BONES;
        } else {
            bones = NORMAL_BONES;
        }

        return pose(
                entity.collisionPose(),
                entity.collisionPoseTicks() / 20.0,
                entity.position(),
                entity.yBodyRot,
                entity.isWalkingUnderLeaves(),
                entity.getBbHeight(),
                bones
        );
    }

    private static Map<String, Bone> geometryForPose(int pose) {
        if (pose >= 3 && pose <= 5) return SLEEP_BONES;
        if (pose == 6 || pose == 7) return CLIMB_BONES;
        return NORMAL_BONES;
    }

    public static List<Volume> pose(
            int id,
            double time,
            Vec3 feet,
            float yaw,
            boolean inverted,
            double height
    ) {
        return pose(id, time, feet, yaw, inverted, height, geometryForPose(id));
    }

    private static List<Volume> pose(
            int id,
            double time,
            Vec3 feet,
            float yaw,
            boolean inverted,
            double height,
            Map<String, Bone> bones
    ) {
        int pose = Math.max(0, Math.min(id, POSES.length - 1));
        JsonObject animation = ANIMATIONS.getAsJsonObject(POSES[pose]);
        double length = animation.get("animation_length").getAsDouble();

        boolean loops = pose == 0 || pose == 1 || pose == 2
                || pose == 4 || pose == 6 || pose == 7 || pose == 8;
        time = loops ? time % length : Math.min(time, length);

        Map<String, Transform> transforms = new HashMap<>();
        for (String name : bones.keySet()) {
            JsonObject channels = animation.getAsJsonObject("bones").getAsJsonObject(name);
            transforms.put(
                    name,
                    channels == null
                            ? new Transform(Vec3.ZERO, Vec3.ZERO)
                            : new Transform(
                                    sample(channels.get("rotation"), time),
                                    sample(channels.get("position"), time)
                            )
            );
        }

        List<Volume> result = new ArrayList<>();
        for (var entry : bones.entrySet()) {
            for (var element : entry.getValue().cubes) {
                JsonObject cube = element.getAsJsonObject();
                Vec3 origin = vector(cube.get("origin"));
                Vec3 size = vector(cube.get("size"));
                if (size.x <= 0 || size.y <= 0 || size.z <= 0) continue;

                Vec3 start = point(
                        origin, cube, entry.getKey(), bones, transforms,
                        feet, yaw, inverted, height
                );
                result.add(new Volume(
                        start,
                        point(origin.add(size.x, 0, 0), cube, entry.getKey(), bones,
                                transforms, feet, yaw, inverted, height).subtract(start),
                        point(origin.add(0, size.y, 0), cube, entry.getKey(), bones,
                                transforms, feet, yaw, inverted, height).subtract(start),
                        point(origin.add(0, 0, size.z), cube, entry.getKey(), bones,
                                transforms, feet, yaw, inverted, height).subtract(start)
                ));
            }
        }
        return result;
    }

    public static Vec3 intersection(MacacoEntity entity, Vec3 from, Vec3 to) {
        double nearest = Double.POSITIVE_INFINITY;
        for (Volume volume : volumes(entity)) {
            nearest = Math.min(nearest, volume.hit(from, to));
        }
        return Double.isFinite(nearest)
                ? from.add(to.subtract(from).scale(nearest))
                : null;
    }

    // SAT: volume orientado do macaco contra a AABB da outra entidade.
    public static boolean overlaps(Volume volume, AABB box) {
        Vec3 center = volume.origin.add(
                volume.x.add(volume.y).add(volume.z).scale(0.5)
        );
        Vec3 delta = center.subtract(new Vec3(
                (box.minX + box.maxX) * 0.5,
                (box.minY + box.maxY) * 0.5,
                (box.minZ + box.maxZ) * 0.5
        ));
        Vec3 half = new Vec3(
                (box.maxX - box.minX) * 0.5,
                (box.maxY - box.minY) * 0.5,
                (box.maxZ - box.minZ) * 0.5
        );

        Vec3[] axes = {volume.x.normalize(), volume.y.normalize(), volume.z.normalize()};
        Vec3[] world = {
                new Vec3(1, 0, 0),
                new Vec3(0, 1, 0),
                new Vec3(0, 0, 1)
        };

        for (Vec3 axis : axes) {
            if (separated(axis, delta, volume, half)) return false;
        }
        for (Vec3 axis : world) {
            if (separated(axis, delta, volume, half)) return false;
        }
        for (Vec3 a : axes) {
            for (Vec3 b : world) {
                if (separated(a.cross(b), delta, volume, half)) return false;
            }
        }
        return true;
    }

    private static boolean separated(Vec3 axis, Vec3 delta, Volume volume, Vec3 half) {
        if (axis.lengthSqr() < 1.0e-12) return false;

        double radius = (
                Math.abs(volume.x.dot(axis))
                + Math.abs(volume.y.dot(axis))
                + Math.abs(volume.z.dot(axis))
        ) * 0.5
                + Math.abs(axis.x) * half.x
                + Math.abs(axis.y) * half.y
                + Math.abs(axis.z) * half.z;

        return Math.abs(delta.dot(axis)) > radius + 1.0e-8;
    }
}
