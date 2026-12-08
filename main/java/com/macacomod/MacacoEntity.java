
package com.macacomod;


import net.minecraft.world.phys.Vec3;
import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;

public class MacacoEntity extends Animal implements GeoEntity {

    private static final EntityDataAccessor<Boolean> ANDANDO_INVERTIDO =
            SynchedEntityData.defineId(
                    MacacoEntity.class,
                    EntityDataSerializers.BOOLEAN
            );

    private static final RawAnimation IDLE =
            RawAnimation.begin().thenLoop("idle");

    private static final RawAnimation RUN =
            RawAnimation.begin().thenLoop("run");

    private static final RawAnimation JUMP =
            RawAnimation.begin().thenPlay("jump");

    private static final RawAnimation SLEEP_START =
            RawAnimation.begin().thenPlay("sleep_start");

    private static final RawAnimation SLEEP_HOLD =
            RawAnimation.begin().thenLoop("sleep_hold");

    private static final RawAnimation SLEEP_END =
            RawAnimation.begin().thenPlay("sleep_end");

    private final AnimatableInstanceCache cache =
            GeckoLibUtil.createInstanceCache(this);

    private int crumbTimer = 0;
    private int eatingParticleTicks = 0;
    private int sleepPhase = 0;
    private int sleepAnimationTicks = 0;
    private int soundTimer = 200;
    private int treeSearchTimer = 0;
    private int foodSearchTimer = 0;
    private int foodPathTimer = 0;
    private ItemEntity targetFood = null;
    private ItemStack eatingParticleStack = ItemStack.EMPTY;
    private int leafDirectionTimer = 0;
    private Vec3 leafDirection = Vec3.ZERO;

    // 0 = andando embaixo das folhas
    // 1 = subindo pela borda das folhas
    // 2 = andando sobre a parte superior
    private int leafClimbPhase = 0;
    private double leafClimbTargetY = 0;
    private double leafClimbStartX = 0;
    private double leafClimbStartZ = 0;

    private static final int SLEEP_ANIMATION_TICKS = 36;

    public MacacoEntity(
            EntityType<? extends Animal> entityType,
            Level level
    ) {
        super(entityType, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANDANDO_INVERTIDO, false);
    }
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));

        this.goalSelector.addGoal(
                1,
                new WaterAvoidingRandomStrollGoal(this, 1.4)
        );
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.38);
    }
@Override
    public boolean causeFallDamage(
            double fallDistance,
            float multiplier,
            DamageSource source
    ) {
        return false;
    }

    private boolean isDroppedFruit(ItemStack stack) {
        return stack.is(Items.APPLE)
                || stack.is(Items.GOLDEN_APPLE)
                || stack.is(Items.ENCHANTED_GOLDEN_APPLE)
                || stack.is(Items.MELON_SLICE)
                || stack.is(Items.SWEET_BERRIES)
                || stack.is(Items.GLOW_BERRIES)
                || stack.is(Items.CHORUS_FRUIT)
                || stack.is(Items.COCOA_BEANS);
    }

    private void searchForDroppedFruit() {
        if (sleepPhase != 0) {
            targetFood = null;
            foodPathTimer = 0;
            return;
        }

        if (targetFood != null
                && (!targetFood.isAlive()
                || targetFood.getItem().isEmpty()
                || !isDroppedFruit(targetFood.getItem()))) {
            targetFood = null;
            foodPathTimer = 0;
            this.getNavigation().stop();
        }

        if (targetFood == null) {
            if (foodSearchTimer > 0) {
                foodSearchTimer--;
                return;
            }

            foodSearchTimer = 5;
            targetFood = this.level().getEntitiesOfClass(
                    ItemEntity.class,
                    this.getBoundingBox().inflate(16.0),
                    item -> item.isAlive()
                            && !item.getItem().isEmpty()
                            && isDroppedFruit(item.getItem())
            ).stream()
                    .min(java.util.Comparator.comparingDouble(this::distanceToSqr))
                    .orElse(null);
        }

        if (targetFood == null) {
            return;
        }

        // Considera a distancia horizontal e a altura separadamente.
        // Isso evita que a diferenca vertical do item impeça a coleta.
        double dx = targetFood.getX() - this.getX();
        double dz = targetFood.getZ() - this.getZ();
        double horizontalDistanceSqr = dx * dx + dz * dz;
        double verticalDistance = Math.abs(targetFood.getY() - this.getY());

        if (horizontalDistanceSqr <= 2.25 && verticalDistance <= 2.5) {
            ItemStack droppedStack = targetFood.getItem();

            if (!droppedStack.isEmpty() && isDroppedFruit(droppedStack)) {
                ItemStack eaten = droppedStack.copyWithCount(1);
                droppedStack.shrink(1);

                if (droppedStack.isEmpty()) {
                    targetFood.discard();
                }

                eatingParticleStack = eaten;
                eatingParticleTicks = 20;
                crumbTimer = 0;
            }

            targetFood = null;
            foodPathTimer = 0;
            this.getNavigation().stop();
            return;
        }

        // Navega para a posicao do item pelo chao, em vez de perseguir
        // a entidade ItemEntity, cuja altura pode atrapalhar o pathfinding.
        if (foodPathTimer > 0) {
            foodPathTimer--;
        } else {
            this.getNavigation().stop();
            BlockPos foodPos = targetFood.blockPosition();
            this.getNavigation().moveTo(
                    foodPos.getX() + 0.5,
                    foodPos.getY(),
                    foodPos.getZ() + 0.5,
                    1.25
            );
            foodPathTimer = 10;
        }
    }

    private boolean isNightTime() {
        return this.level().isDarkOutside();
    }

    private void updateSleep() {
        boolean night = isNightTime();

        if (night) {
            if (sleepPhase == 0 || sleepPhase == 3) {
                sleepPhase = 1;
                sleepAnimationTicks = 0;
            }
        } else {
            if (sleepPhase == 1 || sleepPhase == 2) {
                sleepPhase = 3;
                sleepAnimationTicks = 0;
            }
        }

        if (sleepPhase == 1 || sleepPhase == 3) {
            sleepAnimationTicks++;

            if (sleepAnimationTicks >= SLEEP_ANIMATION_TICKS) {
                if (sleepPhase == 1) {
                    sleepPhase = 2;
                } else {
                    sleepPhase = 0;
                }

                sleepAnimationTicks = 0;
            }
        }

        boolean sleepingOrWaking = sleepPhase != 0;

        // MantÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â©m a gravidade sempre ativada.
        this.setNoGravity(false);

        // Desativa a IA durante o sono.
        this.setNoAi(sleepingOrWaking);

        if (sleepingOrWaking) {
            // Impede que o macaco caminhe sozinho.
            this.getNavigation().stop();
        }
    }

    private void updateMonkeySound() {
        if (this.level().isClientSide()) {
            return;
        }

        if (sleepPhase != 0) {
            return;
        }

        if (soundTimer > 0) {
            soundTimer--;
            return;
        }

        this.level().playSound(
                null,
                this.getX(),
                this.getY(),
                this.getZ(),
                SoundEvent.createVariableRangeEvent(
                        Identifier.fromNamespaceAndPath(
                                "macaco-mod",
                                "macaco_grunt"
                        )
                ),
                net.minecraft.sounds.SoundSource.NEUTRAL,
                1.0F,
                0.9F + this.random.nextFloat() * 0.2F
        );

        soundTimer = 200 + this.random.nextInt(401);
    }
    private Vec3 getAdjacentLogDirection() {
        if (sleepPhase != 0) return null;
        double[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (double[] direction : directions) {
            for (int height = 0; height <= 2; height++) {
                BlockPos pos = BlockPos.containing(
                    this.getX() + direction[0] * 0.55,
                    this.getY() + 0.5 + height * 0.8,
                    this.getZ() + direction[1] * 0.55
                );
                if (this.level().getBlockState(pos).is(BlockTags.LOGS)) {
                    return new Vec3(direction[0], 0, direction[1]);
                }
            }
        }
        return null;
    }

    private BlockPos getLeafSupportAbove() {
        if (sleepPhase != 0) {
            return null;
        }

        double headY = this.getY() + this.getBbHeight() + 0.02;

        double[][] offsets = {
            {0, 0},
            {0.25, 0},
            {-0.25, 0},
            {0, 0.25},
            {0, -0.25}
        };

        for (double[] offset : offsets) {
            BlockPos pos = BlockPos.containing(
                    this.getX() + offset[0],
                    headY,
                    this.getZ() + offset[1]
            );

            if (this.level().getBlockState(pos).is(BlockTags.LEAVES)) {
                return pos;
            }
        }

        return null;
    }

    private Vec3 findAdjacentLeafDirection(BlockPos support) {
        int[][] directions = {
            {1, 0},
            {-1, 0},
            {0, 1},
            {0, -1}
        };

        // Primeiro tenta continuar na direção atual.
        if (leafDirection.lengthSqr() > 0.001) {
            int oldX = (int) Math.round(leafDirection.x);
            int oldZ = (int) Math.round(leafDirection.z);

            BlockPos next = support.offset(oldX, 0, oldZ);

            if (this.level().getBlockState(next).is(BlockTags.LEAVES)) {
                return new Vec3(oldX, 0, oldZ);
            }
        }

        // Depois procura uma direção disponível, sem sorteio.
        for (int[] direction : directions) {
            BlockPos neighbor = support.offset(
                    direction[0], 0, direction[1]
            );

            if (this.level().getBlockState(neighbor).is(BlockTags.LEAVES)) {
                return new Vec3(direction[0], 0, direction[1]);
            }
        }

        return Vec3.ZERO;
    }

    private void updateLeafCrawling() {
        BlockPos support = getLeafSupportAbove();

        // Subida vertical iniciada na ultima folha.
        if (leafClimbPhase == 1) {
            if (this.getY() >= leafClimbTargetY - 0.03) {
                leafClimbPhase = 2;
                this.setWalkingUnderLeaves(false);
            }
            return;
        }

        // Caminha sobre a parte superior na mesma direcao.
        if (leafClimbPhase == 2) {
            double dx = this.getX() - leafClimbStartX;
            double dz = this.getZ() - leafClimbStartZ;
            double distance = Math.sqrt(dx * dx + dz * dz);

            if (distance >= 0.8) {
                leafClimbPhase = 0;
                leafDirectionTimer = 0;
                this.setWalkingUnderLeaves(false);
                this.setNoGravity(false);
            }
            return;
        }

        if (support == null) return;

        // Escolhe a direcao uma unica vez.
        // Nao procura outra direcao quando chega ao fim das folhas.
        if (leafDirection.lengthSqr() < 0.001) {
            double yaw = Math.toRadians(this.getYRot());
            int dx = (int) Math.round(-Math.sin(yaw));
            int dz = (int) Math.round(Math.cos(yaw));

            if (dx == 0 && dz == 0) {
                dz = 1;
            }

            leafDirection = new Vec3(dx, 0, dz);
        }

        int dx = (int) Math.round(leafDirection.x);
        int dz = (int) Math.round(leafDirection.z);

        BlockPos ahead = support.offset(dx, 0, dz);

        if (!this.level().getBlockState(ahead).is(BlockTags.LEAVES)) {
            // A ultima folha inicia a subida.
            // Nao precisa existir madeira na borda.
            leafClimbStartX = this.getX();
            leafClimbStartZ = this.getZ();

            leafClimbTargetY = support.getY() + 1.0;
            leafClimbPhase = 1;

            this.setWalkingUnderLeaves(true);
            this.setNoGravity(true);
            return;
        }

        float yaw = (float) (
                Math.atan2(-leafDirection.x, leafDirection.z)
                * 180.0 / Math.PI
        );

        this.setYRot(yaw);
    }

    private void seekNearbyTree() {
        // A fruta no chao tem prioridade sobre procurar uma arvore.
        if (targetFood != null && targetFood.isAlive()) {
            return;
        }

        if (!this.onGround() || this.getNavigation().isInProgress()) {
            return;
        }

        BlockPos origin = this.blockPosition();
        BlockPos bestLog = null;
        double bestDistance = Double.MAX_VALUE;

        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-8, -2, -8),
                origin.offset(8, 5, 8))) {

            if (!this.level().getBlockState(pos).is(BlockTags.LOGS)) {
                continue;
            }

            double distance = this.distanceToSqr(
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5
            );

            if (distance < bestDistance) {
                bestDistance = distance;
                bestLog = pos.immutable();
            }
        }

        if (bestLog != null) {
            this.getNavigation().moveTo(
                    bestLog.getX() + 1.5,
                    bestLog.getY(),
                    bestLog.getZ() + 0.5,
                    1.25
            );
        }
    }
    @Override
    public boolean onClimbable() {
        return this.isWalkingUnderLeaves()
                || (this.horizontalCollision && getAdjacentLogDirection() != null);
    }
    @Override
    public void travel(Vec3 travelVector) {
        if (sleepPhase != 0) {
            super.travel(travelVector);
            return;
        }

        if (leafClimbPhase == 1) {
            // Sobe a partir da ultima folha.
            double nextY = Math.min(
                    this.getY() + 0.08,
                    leafClimbTargetY
            );

            this.setPos(this.getX(), nextY, this.getZ());
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (leafClimbPhase == 2) {
            // Continua na mesma direcao sobre a copa.
            Vec3 direction = leafDirection.normalize();

            this.setPos(
                    this.getX() + direction.x * 0.06,
                    this.getY(),
                    this.getZ() + direction.z * 0.06
            );

            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (this.isWalkingUnderLeaves()) {
            if (leafDirection.lengthSqr() > 0.001) {
                Vec3 movement = leafDirection.normalize().scale(0.06);
                this.move(MoverType.SELF, movement);
            }

            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (this.horizontalCollision && getAdjacentLogDirection() != null) {
            Vec3 movement = this.getDeltaMovement();
            this.setDeltaMovement(movement.x, 0.22, movement.z);
        }

        super.travel(travelVector);
    }

    @Override
    public InteractionResult mobInteract(
            Player player,
            InteractionHand hand
    ) {
        if (sleepPhase != 0) {
            return InteractionResult.FAIL;
        }

        ItemStack stack = player.getItemInHand(hand);

        if (stack.is(Items.COCOA_BEANS)
                && eatingParticleTicks <= 0) {

            eatingParticleTicks = 10;
            crumbTimer = 0;

            if (!this.level().isClientSide()) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }

            return InteractionResult.SUCCESS;
        }

        return super.mobInteract(player, hand);
    }

    @Override
    public void tick() {
        this.setNoGravity(false);
        super.tick();

        updateSleep();

        if (!this.level().isClientSide()) {
            searchForDroppedFruit();
            if (leafClimbPhase == 0) {
                boolean underLeaves =
                        sleepPhase == 0 && getLeafSupportAbove() != null;

                this.setWalkingUnderLeaves(underLeaves);

                if (underLeaves) {
                    updateLeafCrawling();
                } else {
                    leafDirection = Vec3.ZERO;
                    leafDirectionTimer = 0;
                }
            } else {
                updateLeafCrawling();
            }
        }

        this.setNoGravity(
                sleepPhase == 0 &&
                (this.isWalkingUnderLeaves() || leafClimbPhase == 1)
        );
if (!this.level().isClientSide() && sleepPhase == 0
                && !this.isWalkingUnderLeaves() && leafClimbPhase == 0) {
            if (treeSearchTimer > 0) {
                treeSearchTimer--;
            } else {
                seekNearbyTree();
                treeSearchTimer = 40;
            }
        }
        Vec3 logDirection = getAdjacentLogDirection();
        if (logDirection != null) {
            float yaw = (float)(Math.atan2(-logDirection.x, logDirection.z) * 180.0 / Math.PI);
            this.setYRot(yaw);
        }
        updateMonkeySound();

        if (eatingParticleTicks <= 0) {
            return;
        }

        eatingParticleTicks--;

        crumbTimer++;

        if (!this.level().isClientSide()) {
            if (crumbTimer % 4 == 0 && !eatingParticleStack.isEmpty()
                    && this.level() instanceof ServerLevel serverLevel) {
                double yaw = this.getYRot() * Math.PI / 180.0;
                double particleX = this.getX() - Math.sin(yaw) * 0.55
                        + Math.cos(yaw) * 0.25;
                double particleZ = this.getZ() + Math.cos(yaw) * 0.55
                        + Math.sin(yaw) * 0.25;
                double particleY = this.getY() + this.getBbHeight() * 0.68;

                serverLevel.sendParticles(
                        new ItemParticleOption(ParticleTypes.ITEM, eatingParticleStack),
                        particleX, particleY, particleZ,
                        2, 0.025, 0.025, 0.025, 0.04
                );
            }
            return;
        }

        if (crumbTimer % 4 == 0) {
            ItemParticleOption particle =
                    new ItemParticleOption(
                            ParticleTypes.ITEM,
                            eatingParticleStack.isEmpty() ? Items.COCOA_BEANS : eatingParticleStack
                    );

            double yaw = this.getYRot() * Math.PI / 180.0;

            double forwardX = -Math.sin(yaw);
            double forwardZ = Math.cos(yaw);

            double rightX = Math.cos(yaw);
            double rightZ = Math.sin(yaw);

            double particleX =
                    this.getX() + forwardX * 0.55 + rightX * 0.25;

            double particleZ =
                    this.getZ() + forwardZ * 0.55 + rightZ * 0.25;

            double particleY =
                    this.getY() + this.getBbHeight() * 0.68;

            this.level().addParticle(
                    particle,
                    particleX,
                    particleY,
                    particleZ,
                    forwardX * 0.08 + rightX * 0.04,
                    0.06,
                    forwardZ * 0.08 + rightZ * 0.04
            );
        }
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public AgeableMob getBreedOffspring(
            ServerLevel level,
            AgeableMob otherParent
    ) {
        return null;
    }

    @Override
    public void registerControllers(
            AnimatableManager.ControllerRegistrar controllers
    ) {
        controllers.add(
                new AnimationController<>("macaco_controller", state -> {

                    if (sleepPhase == 1) {
                        return state.setAndContinue(SLEEP_START);
                    }

                    if (sleepPhase == 2) {
                        return state.setAndContinue(SLEEP_HOLD);
                    }

                    if (sleepPhase == 3) {
                        return state.setAndContinue(SLEEP_END);
                    }

                    if (leafClimbPhase != 0 || this.onClimbable()) {
                        return state.setAndContinue(RUN);
                    }

                    if (!this.onGround()) {
                        return state.setAndContinue(JUMP);
                    }

                    if (this.getNavigation().isInProgress()
                            || this.getDeltaMovement()
                                    .horizontalDistanceSqr() > 0.0001) {
                        return state.setAndContinue(RUN);
                    }

                    return state.setAndContinue(IDLE);
                })
        );
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public boolean isWalkingUnderLeaves() {
        return this.entityData.get(ANDANDO_INVERTIDO);
    }

    public void setWalkingUnderLeaves(boolean value) {
        this.entityData.set(ANDANDO_INVERTIDO, value);
    }
    public boolean isSleepingForTexture() {
        return sleepPhase != 0;
    }
}

