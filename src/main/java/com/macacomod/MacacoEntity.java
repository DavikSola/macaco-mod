
package com.macacomod;


import net.minecraft.world.phys.Vec3;
import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.BiomeTags;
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
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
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
    private static final EntityDataAccessor<Boolean> MOVENDO_NAS_FOLHAS =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ESCALANDO_LATERAL =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SLEEP_PHASE_SYNC =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> STOLEN_ITEM_SYNC =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> EATING_ITEM_SYNC =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> EATING_TICKS_SYNC =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLLISION_POSE =
            SynchedEntityData.defineId(MacacoEntity.class, EntityDataSerializers.INT);

    private static final RawAnimation IDLE =
            RawAnimation.begin().thenLoop("animation.macaco.idle");

    private static final RawAnimation RUN =
            RawAnimation.begin().thenLoop("animation.macaco.run");

    private static final RawAnimation RUN_PE =
            RawAnimation.begin().thenLoop("animation.macaco.run_pe");

    private static final RawAnimation JUMP =
            RawAnimation.begin().thenPlay("animation.macaco.jump");

    private static final RawAnimation SLEEP_START =
            RawAnimation.begin().thenPlay("animation.macaco.sleep_start");

    private static final RawAnimation SLEEP =
            RawAnimation.begin().thenLoop("animation.macaco.sleep_hold");

    private static final RawAnimation SLEEP_END =
            RawAnimation.begin().thenPlay("animation.macaco.sleep_end");

    private final AnimatableInstanceCache cache =
            GeckoLibUtil.createInstanceCache(this);

    private int crumbTimer = 0;
    private int eatingParticleTicks = 0;
    private int sleepPhase = 0;
    private int sleepAnimationTicks = 0;
    private int sleepStartDelay = -1;
    private int wakeDelay = -1;
    // Impede que volte a deitar depois de acordar antes do amanhecer.
    private boolean sleepFinishedThisNight = false;
    // Se decidir dormir enquanto estiver na copa, primeiro cai e só dorme no chão.
    private boolean sleepAfterFalling = false;
    // Impede que o detector de folhas religue a suspensão enquanto cai da copa.
    private boolean fallingFromCanopy = false;
    private int soundTimer = 200;
    // Item roubado: permanece com o macaco até ele ser atingido.
    private ItemStack stolenItem = ItemStack.EMPTY;
    private int stolenAtTick = -1;
    private int leafDirectionTimer = 0;
    private Vec3 leafDirection = Vec3.ZERO;
    // A IA pode parar na copa e decidir depois se volta a caminhar.
    // Enquanto não escolher retomar, permanece em IDLE sem se deslocar.
    private boolean canopyPaused = false;
    private int canopyDecisionTicks = 0;
    private int canopyWalkTicks = 0;
    private int canopyNextPauseAt = 100 + random.nextInt(101);

    // 0 = andando embaixo das folhas
    // 1 = subindo pela borda das folhas
    // 2 = andando sobre a parte superior
    private int leafClimbPhase = 0;
    private int leafClimbStuckTicks = 0;
    private double leafClimbLastX = Double.NaN;
    private double leafClimbLastY = Double.NaN;
    private double leafClimbLastZ = Double.NaN;
    private double leafClimbTargetY = 0;
    // Distância horizontal obrigatória antes de iniciar a subida pela borda.
    private double edgeForwardRemaining = 0;
    private double leafClimbStartX = 0;
    private double leafClimbStartZ = 0;
    private double leafClimbStartY = 0;
    private boolean leavingCanopyEdge = false;
    private boolean autoClimbingTree = false;
    // Direção travada durante toda a subida vertical no tronco.
    private float treeClimbYaw = 0.0F;
    private int edgeExitAttempts = 0;
    // Evita alternar a pose por um único tick quando a detecção da copa falha.
    private int leafSupportGraceTicks = 0;
    // Aguarda um pouco quando não encontra rota sob a copa; depois solta e cai.
    private int leafNoRouteTicks = 0;
    private static final int LEAF_ROUTE_TIMEOUT_TICKS = 60;
    // Evita insistir na mesma árvore depois de uma copa sem rota.
    private int rejectedTreeTicks = 0;
    private int rejectedTreeX = Integer.MIN_VALUE;
    private int rejectedTreeZ = Integer.MIN_VALUE;
    private int activeTreeX = Integer.MIN_VALUE;
    private int activeTreeZ = Integer.MIN_VALUE;
    private int activeTreeTopY = Integer.MIN_VALUE;
    private Vec3 preferredCanopyDirection = Vec3.ZERO;
    // Ponto seguro encontrado atrás do macaco para pousar sobre a copa.
    private double leafLandingX = 0;
    private double leafLandingY = 0;
    private double leafLandingZ = 0;
    private boolean hasLeafLandingTarget = false;
    // Mantém a mesma coluna horizontal durante toda a subida lateral.
    private boolean leafWallPositionLocked = false;
    // Quando uma lateral é impossível, volta ao topo e procura outra borda.
    private boolean searchAlternateCanopyEdge = false;
    private int leafClimbTopRetries = 0;
    private double leafWallLockedX = 0;
    private double leafWallLockedZ = 0;

    private static final int SLEEP_ANIMATION_TICKS = 36;
    // 48 ticks dão tempo para o macaco terminar de levantar sem acelerar a pose.
    private static final int SLEEP_WAKE_ANIMATION_TICKS = 36;

    public MacacoEntity(
            EntityType<? extends Animal> entityType,
            Level level
    ) {
        super(entityType, level);
    }

    // A hitbox do Minecraft é sempre retangular; estas medidas aproximam
    // melhor o contorno visível do corpo sem deixar uma caixa larga demais.
    private int lastHitboxMode = -1;
    private int collisionPoseTicks;
    private int collisionPoseId;

    public int collisionPose() {
        return this.entityData.get(COLLISION_POSE) >>> 24;
    }

    public int collisionPoseTicks() {
        return this.entityData.get(COLLISION_POSE) & 0xffffff;
    }

    private void updateCollisionPose() {
        if (this.level().isClientSide()) return;

        int next;
        if (sleepPhase != 0) {
            next = sleepPhase + 2;
        } else if (leafClimbPhase == 1
                || (isClimbingLeafWall() && !this.onClimbable())) {
            next = 6;
        } else if (leafClimbPhase == 2) {
            next = 1;
        } else if (isWalkingUnderLeaves()) {
            next = isLeafMoving() ? 1 : 0;
        } else if (this.onClimbable()) {
            next = 7;
        } else if (!this.onGround()) {
            next = 2;
        } else if (this.getNavigation().isInProgress()
                || this.getDeltaMovement().horizontalDistanceSqr() > 0.0001) {
            next = 1;
        } else {
            next = 0;
        }

        if (next != collisionPoseId) {
            collisionPoseId = next;
            collisionPoseTicks = 0;
        } else if (collisionPoseTicks < 0xffffff) {
            collisionPoseTicks++;
        }

        this.entityData.set(
                COLLISION_POSE,
                (collisionPoseId << 24) | collisionPoseTicks
        );
    }

    private int getHitboxMode() {
        if (sleepPhase != 0) return 1;
        return isWalkingUnderLeaves() ? 2 : 0;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (getHitboxMode() == 1) {
            // Deitado, inclusive pendurado de cabeça para baixo.
            return EntityDimensions.scalable(0.62F, 0.38F);
        }

        // Caixa mais justa ao corpo nas poses normais e invertidas.
        return EntityDimensions.scalable(0.62F, 0.72F);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANDANDO_INVERTIDO, false);
        builder.define(MOVENDO_NAS_FOLHAS, false);
        builder.define(ESCALANDO_LATERAL, false);
        builder.define(SLEEP_PHASE_SYNC, 0);
        builder.define(STOLEN_ITEM_SYNC, ItemStack.EMPTY);
        builder.define(EATING_ITEM_SYNC, new ItemStack(Items.COCOA_BEANS));
        builder.define(EATING_TICKS_SYNC, 0);
        builder.define(COLLISION_POSE, 0);
    }
    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new FleeFromThreatGoal());
        this.goalSelector.addGoal(1, new TheftGoal());
        this.goalSelector.addGoal(1, new FleeToTreeGoal());
        this.goalSelector.addGoal(2, new TreeClimbGoal());
        this.goalSelector.addGoal(4, new FollowMonkeyGroupGoal());
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.4));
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

    private boolean isNightTime() {
        return this.level().isDarkOutside();
    }

    private boolean hasSolidSupportBelow() {
        BlockPos supportPos = BlockPos.containing(getX(), getY() - 0.06, getZ());
        return !level().getBlockState(supportPos)
                .getCollisionShape(level(), supportPos).isEmpty();
    }

    public ItemStack getStolenItemForRender() {
        return this.entityData.get(STOLEN_ITEM_SYNC);
    }

    private boolean hasEmptyHotbar(Player player) {
        for (int slot = 0; slot < 9; slot++) {
            if (!player.getInventory().getItem(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private boolean isFruit(ItemStack stack) {
        return stack.is(Items.COCOA_BEANS)
                || stack.is(Items.APPLE)
                || stack.is(Items.GOLDEN_APPLE)
                || stack.is(Items.ENCHANTED_GOLDEN_APPLE)
                || stack.is(Items.MELON_SLICE)
                || stack.is(Items.SWEET_BERRIES)
                || stack.is(Items.GLOW_BERRIES)
                || stack.is(Items.CHORUS_FRUIT);
    }

    private void startEating(ItemStack food) {
        eatingParticleTicks = 40;
        crumbTimer = 0;
        this.entityData.set(EATING_ITEM_SYNC, food.copyWithCount(1));
        this.entityData.set(EATING_TICKS_SYNC, 40);
    }

    private void setSleepPhase(int phase) {
        sleepPhase = phase;
        this.entityData.set(SLEEP_PHASE_SYNC, phase);
    }

    private void updateSleep() {
        // O servidor controla os tempos aleatórios e sincroniza a fase
        // para que todos os clientes vejam exatamente a mesma animação.
        if (this.level().isClientSide()) {
            sleepPhase = this.entityData.get(SLEEP_PHASE_SYNC);
        } else {
            boolean night = isNightTime();
            if (!night) {
                sleepFinishedThisNight = false;
            }
            // À noite não inicia escaladas novas nem força a saída da copa.
            // Se já estiver sob as folhas, pode continuar andando livremente por elas.

            boolean safeToSleep = hasSolidSupportBelow() && onGround()
                    && !isWalkingUnderLeaves()
                    && leafClimbPhase == 0 && !autoClimbingTree
                    && !onClimbable();

            if (sleepPhase == 0 && night && safeToSleep && !sleepFinishedThisNight) {
                if (sleepAfterFalling) {
                    // A decisão já foi tomada na copa: ao tocar o chão, deita.
                    sleepAfterFalling = false;
                    setSleepPhase(1);
                    sleepAnimationTicks = 0;
                    sleepStartDelay = -1;
                } else {
                    // No chão, mantém o atraso aleatório normal antes de dormir.
                    if (sleepStartDelay < 0) {
                        sleepStartDelay = this.random.nextInt(201);
                    }
                    if (sleepStartDelay > 0) {
                        sleepStartDelay--;
                    } else {
                        setSleepPhase(1);
                        sleepAnimationTicks = 0;
                        sleepStartDelay = -1;
                    }
                }
            } else if (sleepPhase == 0 && !sleepAfterFalling
                    && !isWalkingUnderLeaves()) {
                sleepStartDelay = -1;
            }

            // Depois que começar a deitar durante a noite, termina a animação
            // normalmente e não acorda por perder a condição de apoio.
            // O despertar só pode começar quando amanhecer.
            if (sleepPhase == 1 && !night) {
                setSleepPhase(3);
                sleepAnimationTicks = 0;
                sleepStartDelay = -1;
            }

            // Durante a noite permanece dormindo. Ao amanhecer, cada macaco
            // recebe seu próprio atraso antes de iniciar a animação de acordar.
            if (sleepPhase == 2 && !night) {
                if (wakeDelay < 0) {
                    wakeDelay = this.random.nextInt(201);
                }
                if (wakeDelay > 0) {
                    wakeDelay--;
                } else {
                    setSleepPhase(3);
                    sleepAnimationTicks = 0;
                    wakeDelay = -1;
                }
            } else if (sleepPhase == 2 && night) {
                wakeDelay = -1;
            }

            if (sleepPhase == 1 || sleepPhase == 3) {
                sleepAnimationTicks++;
                // A animação de levantar (sleep_end) é mais lenta que a de deitar.
                int transitionDuration = sleepPhase == 3
                        ? SLEEP_WAKE_ANIMATION_TICKS : SLEEP_ANIMATION_TICKS;
                if (sleepAnimationTicks >= transitionDuration) {
                    if (sleepPhase == 3 && night) {
                        // Já acordou nesta noite: só poderá dormir novamente na próxima.
                        sleepFinishedThisNight = true;
                    }
                    setSleepPhase(sleepPhase == 1 ? 2 : 0);
                    sleepAnimationTicks = 0;
                }
            }
        }

        boolean sleepingOrWaking = sleepPhase != 0;
        setNoGravity(sleepingOrWaking && isWalkingUnderLeaves());
        setNoAi(sleepingOrWaking || sleepAfterFalling);
        if (sleepingOrWaking || sleepAfterFalling) {
            getNavigation().stop();
            setLeafMoving(false);
        }

        // Durante a queda para dormir, mantém a gravidade normal do Minecraft.
        // A IA fica pausada, mas o macaco cai com aceleração natural.
        if (sleepAfterFalling && sleepPhase == 0) {
            setNoGravity(false);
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
    // Confirma a árvore pelo tronco e pelas folhas próximas da parte superior.
    // A copa pode ser larga e ficar deslocada do centro do tronco.
    private boolean isQualifiedTree(BlockPos log) {
        if (!level().getBlockState(log).is(BlockTags.LOGS)) return false;
        int baseY = log.getY();
        int topY = log.getY();
        while (baseY > level().getMinY()
                && level().getBlockState(new BlockPos(log.getX(), baseY - 1, log.getZ()))
                        .is(BlockTags.LOGS)) baseY--;
        while (topY < level().getMaxY() - 1
                && level().getBlockState(new BlockPos(log.getX(), topY + 1, log.getZ()))
                        .is(BlockTags.LOGS)) topY++;
        if (topY - baseY + 1 < 2) return false;

        int canopyLeaves = 0;
        for (int y = Math.max(level().getMinY(), topY - 1);
             y <= Math.min(level().getMaxY(), topY + 12); y++) {
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > 11) continue;
                    if (level().getBlockState(new BlockPos(
                            log.getX() + dx, y, log.getZ() + dz
                    )).is(BlockTags.LEAVES) && ++canopyLeaves >= 2) return true;
                }
            }
        }
        return false;
    }

    private Vec3 getAdjacentLogDirection() {
        if (sleepPhase != 0) return null;

        // A detecção acompanha toda a altura do corpo e considera a lateral
        // real do tronco. A amostragem antiga verificava só três alturas fixas,
        // podendo não encontrar a madeira entre esses pontos.
        double[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
        };
        double[] distances = {0.42, 0.55, 0.70, 0.82};
        double minY = getY() + 0.08;
        double maxY = getY() + Math.max(0.8, getBbHeight() - 0.08);

        for (double[] direction : directions) {
            for (double distance : distances) {
                double sampleX = getX() + direction[0] * distance;
                double sampleZ = getZ() + direction[1] * distance;
                for (double sampleY = minY; sampleY <= maxY; sampleY += 0.30) {
                    BlockPos pos = BlockPos.containing(sampleX, sampleY, sampleZ);
                    if (level().getBlockState(pos).is(BlockTags.LOGS)) {
                        return new Vec3(direction[0], 0, direction[1]);
                    }
                }
            }
        }
        return null;
    }

    private Vec3 findAlternateLogDirection(Vec3 blockedDirection) {
        int[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };
        Vec3 best = Vec3.ZERO;
        double bestScore = Double.MAX_VALUE;
        for (int[] d : directions) {
            Vec3 candidate = new Vec3(d[0], 0, d[1]).normalize();
            if (blockedDirection != null && candidate.dot(blockedDirection) > 0.8) {
                continue;
            }
            double mx = candidate.x * getMovementStep();
            double mz = candidate.z * getMovementStep();
            if (!hasClearance(mx, 0, mz)) continue;

            boolean connectedLog = false;
            for (int dy = 0; dy <= 2 && !connectedLog; dy++) {
                BlockPos check = BlockPos.containing(
                        getX() + candidate.x * 0.70,
                        getY() + 0.5 + dy * 0.8,
                        getZ() + candidate.z * 0.70);
                connectedLog = level().getBlockState(check).is(BlockTags.LOGS);
            }
            if (!connectedLog) continue;

            double score = blockedDirection == null
                    ? 0.0 : candidate.dot(blockedDirection);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private BlockPos findLeafDirectlyAbove(double x, double z) {
        // Só considera apoio quando a folha está praticamente sobre o centro
        // do macaco. A busca larga fazia folhas na lateral da copa ativarem
        // incorretamente a pose invertida.
        double headY = getY() + getBbHeight();
        int firstLeafY = (int) Math.floor(headY);
        double[][] offsets = {
            {0, 0},
            {0.10, 0}, {-0.10, 0},
            {0, 0.10}, {0, -0.10},
            {0.14, 0.14}, {0.14, -0.14},
            {-0.14, 0.14}, {-0.14, -0.14}
        };

        // A folha precisa estar imediatamente acima da cabeça, sem tolerar
        // folhas laterais ou muito afastadas verticalmente.
        for (int dy = 0; dy <= 1; dy++) {
            int leafY = firstLeafY + dy;
            double gap = leafY - headY;
            if (gap < -0.04 || gap > 0.35) continue;

            for (double[] offset : offsets) {
                BlockPos pos = BlockPos.containing(
                        x + offset[0], leafY, z + offset[1]);
                var state = level().getBlockState(pos);
                if (state.is(BlockTags.LEAVES) && isPartOfCanopy(pos)) {
                    return pos;
                }
                if (state.is(BlockTags.LOGS) && isWoodConnectedToCanopy(pos)) {
                    return pos;
                }
            }
        }
        return null;
    }

    // Impede que folhas quase no chão sejam tratadas como uma copa escalável.
    // Troncos e folhas não contam como chão durante esta verificação.
    private boolean isHighEnoughCanopyLeaf(BlockPos leaf) {
        for (int dy = 1; dy <= 8; dy++) {
            BlockPos below = leaf.below(dy);
            var state = level().getBlockState(below);
            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) continue;
            if (state.getCollisionShape(level(), below).isEmpty()) continue;

            // Uma folha com apenas um bloco de espaço até o solo não é escalada.
            return leaf.getY() - below.getY() > 2;
        }
        return true;
    }

    private BlockPos getLeafSupportAbove() {
        boolean attachedToTree = sleepPhase != 0
                || isWalkingUnderLeaves()
                || leafClimbPhase != 0
                || autoClimbingTree
                || (this.horizontalCollision && getAdjacentLogDirection() != null);
        if (this.onGround() && !attachedToTree) {
            return null;
        }

        BlockPos support = findLeafDirectlyAbove(getX(), getZ());
        return support != null && isHighEnoughCanopyLeaf(support) ? support : null;
    }

    private boolean hasSafeCanopySleepSpot() {
        BlockPos support = getLeafSupportAbove();
        return support != null
                && hasCanopySupportAt(getX(), getZ())
                && hasHeadClearance(0, 0, 0);
    }

    // Madeira dentro da copa é tratada como parte do caminho, desde que
    // esteja conectada às folhas ao redor; troncos isolados não viram apoio.
    private boolean isWoodConnectedToCanopy(BlockPos wood) {
        if (!level().getBlockState(wood).is(BlockTags.LOGS)) return false;
        int nearbyLeaves = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    if (level().getBlockState(wood.offset(dx, dy, dz)).is(BlockTags.LEAVES)) {
                        nearbyLeaves++;
                    }
                }
            }
        }
        return nearbyLeaves >= 2;
    }

    // Exige um tronco de verdade perto da folha. Um monte de folhas no chão
    // pode ser grande e contínuo, mas não vira copa sem estar junto de madeira
    // vertical de árvore.
    private boolean hasNearbyTreeTrunk(BlockPos leaf) {
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                if (dx * dx + dz * dz > 64) continue;

                for (int dy = 0; dy <= 12; dy++) {
                    BlockPos log = leaf.offset(dx, -dy, dz);
                    if (!level().getBlockState(log).is(BlockTags.LOGS)) continue;

                    int connectedLogs = 1;
                    for (int down = 1; down <= 3; down++) {
                        if (level().getBlockState(log.below(down))
                                .is(BlockTags.LOGS)) {
                            connectedLogs++;
                        } else {
                            break;
                        }
                    }
                    if (connectedLogs >= 2) return true;
                }
            }
        }
        return false;
    }

    // Uma folha só conta como copa se estiver agrupada, elevada e próxima
    // de um tronco vertical. Folhas soltas ou montinhos no chão são ignorados.
    private boolean isPartOfCanopy(BlockPos leaf) {
        if (!isHighEnoughCanopyLeaf(leaf)) return false;
        if (!hasNearbyTreeTrunk(leaf)) return false;

        int neighboringLeaves = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                boolean found = false;
                for (int dy = -1; dy <= 1 && !found; dy++) {
                    if (level().getBlockState(leaf.offset(dx, dy, dz))
                            .is(BlockTags.LEAVES)) {
                        found = true;
                    }
                }
                if (found) neighboringLeaves++;
            }
        }
        return neighboringLeaves >= 2;
    }

    // Passo calculado a partir do atributo de movimento do macaco.
    // O mesmo valor é usado na copa, no chão e nas aproximações.
    private double getMovementStep() {
        return Math.max(0.035, getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.20);
    }

    // Ao fugir carregando um item, acelera somente os movimentos de escalada.
    // A aproximação da árvore e a caminhada normal mantêm a velocidade original.
    private double getClimbStep() {
        // Acelera somente a subida pelo tronco e pela parede de folhas.
        // Ao entrar na copa (fase 2), volta ao ritmo normal, mesmo carregando item.
        if (!stolenItem.isEmpty() && leafClimbPhase == 2) {
            return getMovementStep() * 1.5;
        }
        return getMovementStep() * (stolenItem.isEmpty() ? 1.5 : 4.0);
    }

    // Verifica o corpo inteiro em vários pontos do trajeto, não só no destino.
    private boolean hasClearance(double dx, double dy, double dz) {
        return this.level().noCollision(
                this,
                this.getBoundingBox().move(dx, dy, dz)
        );
    }

    // Verifica também o espaço à frente da cabeça, não apenas os pés/corpo.
    // O pequeno avanço faz a IA detectar um bloco antes de tentar atravessá-lo.
    private boolean hasHeadClearance(double dx, double dy, double dz) {
        double forwardX = dx;
        double forwardZ = dz;
        double length = Math.sqrt(forwardX * forwardX + forwardZ * forwardZ);
        if (length > 0.001) {
            forwardX = forwardX / length * 0.22;
            forwardZ = forwardZ / length * 0.22;
        }
        net.minecraft.world.phys.AABB moved = getBoundingBox().move(
                dx + forwardX, dy, dz + forwardZ);
        net.minecraft.world.phys.AABB headArea = new net.minecraft.world.phys.AABB(
                moved.minX + 0.015,
                moved.minY + getBbHeight() * 0.58,
                moved.minZ + 0.015,
                moved.maxX - 0.015,
                moved.maxY + 0.04,
                moved.maxZ - 0.015
        );
        // Folhas são permitidas na área da cabeça: elas formam o teto da copa.
        // Qualquer outro bloco com colisão nessa área bloqueia a passagem.
        int minX = (int)Math.floor(headArea.minX);
        int minY = (int)Math.floor(headArea.minY);
        int minZ = (int)Math.floor(headArea.minZ);
        int maxX = (int)Math.floor(headArea.maxX);
        int maxY = (int)Math.floor(headArea.maxY);
        int maxZ = (int)Math.floor(headArea.maxZ);

        for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            var state = level().getBlockState(pos);
            if (state.is(BlockTags.LEAVES)) continue;

            var shape = state.getCollisionShape(level(), pos);
            if (shape.isEmpty()) continue;

            if (shape.bounds().move(pos.getX(), pos.getY(), pos.getZ())
                    .intersects(headArea)) {
                return false;
            }
        }
        return true;
    }

    private boolean hasClearHorizontalRoute(Vec3 direction, double distance) {
        if (direction.lengthSqr() < 0.001) return false;
        Vec3 dir = direction.normalize();
        int steps = Math.max(1, (int)Math.ceil(distance / 0.12));
        for (int i = 1; i <= steps; i++) {
            double progress = distance * i / steps;
            if (!hasClearance(dir.x * progress, 0, dir.z * progress)) {
                return false;
            }
        }
        return true;
    }

    private int countNearbyLeafSupports(BlockPos center) {
        int count = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                boolean nearby = false;
                for (int dy = -1; dy <= 1 && !nearby; dy++) {
                    if (level().getBlockState(center.offset(dx, dy, dz))
                            .is(BlockTags.LEAVES)) {
                        nearby = true;
                    }
                }
                if (nearby) count++;
            }
        }
        return count;
    }

    private Vec3 findAdjacentLeafDirection(BlockPos support) {
        int[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };

        Vec3 current = leafDirection.lengthSqr() > 0.001
                ? leafDirection.normalize() : new Vec3(0, 0, 1);
        Vec3 bestDirection = Vec3.ZERO;
        double bestScore = Double.MAX_VALUE;

        // Examina todas as oito direções, inclusive diagonais, para encontrar
        // uma passagem contínua por baixo da copa e conduzir o macaco à borda.
        for (int[] d : directions) {
            Vec3 candidate = new Vec3(d[0], 0, d[1]).normalize();
            BlockPos neighbor = null;
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos probe = support.offset(d[0], dy, d[1]);
                var neighborState = level().getBlockState(probe);
                if ((neighborState.is(BlockTags.LEAVES) && isPartOfCanopy(probe))
                        || (neighborState.is(BlockTags.LOGS)
                                && isWoodConnectedToCanopy(probe))) {
                    neighbor = probe;
                    break;
                }
            }
            if (neighbor == null) continue;

            // Verifica o corpo inteiro em vários pontos antes de escolher
            // o caminho. Madeira ou qualquer bloco sólido bloqueando a rota
            // faz a IA descartar essa direção antes de avançar.
            if (!hasClearHorizontalRoute(candidate, 0.45)) continue;

            double step = getMovementStep();
            boolean secondLeaf = hasCanopySupportAt(
                    getX() + candidate.x * step * 2.0,
                    getZ() + candidate.z * step * 2.0);
            boolean thirdLeaf = hasCanopySupportAt(
                    getX() + candidate.x * step * 4.0,
                    getZ() + candidate.z * step * 4.0);

            int surroundingLeaves = countNearbyLeafSupports(neighbor);
            double forwardAlignment = current.dot(candidate);
            double turnPenalty = 1.0 - forwardAlignment;

            // Prioriza rotas que continuam apoiadas, mas também favorece
            // corredores que se aproximam de uma borda real da copa.
            double continuityPenalty = secondLeaf ? 0.0 : 1.2;
            double edgePreference = 8 - surroundingLeaves;
            double edgeBonus = (!thirdLeaf && secondLeaf) ? 0.9 : 0.0;
            double score = turnPenalty * 1.8
                    - forwardAlignment * 1.4
                    - edgePreference * 0.22
                    + continuityPenalty
                    - edgeBonus;

            if (score < bestScore) {
                bestScore = score;
                bestDirection = candidate;
            }
        }

        if (bestDirection.lengthSqr() < 0.001) return Vec3.ZERO;

        // Curvas suaves evitam mudanças bruscas e mantêm o macaco grudado
        // nas folhas enquanto procura uma saída ao redor da copa.
        Vec3 smoothed = current.scale(0.62).add(bestDirection.scale(0.38));
        return smoothed.lengthSqr() < 0.001
                ? bestDirection : smoothed.normalize();
    }

    // Escolhe conscientemente a saída pela frente ou por trás.
    // Só usa diagonais/laterais se os dois caminhos principais estiverem bloqueados.
    private Vec3 findClearCanopyExit() {
        Vec3 forward = leafDirection.lengthSqr() > 0.001
                ? leafDirection.normalize()
                : new Vec3(-Math.sin(getYRot() * Math.PI / 180.0), 0,
                           Math.cos(getYRot() * Math.PI / 180.0));
        Vec3 backward = forward.scale(-1.0);
        Vec3[] candidates = {
            forward, backward,
            new Vec3(-forward.z, 0, forward.x).normalize(),
            new Vec3(forward.z, 0, -forward.x).normalize(),
            forward.add(new Vec3(-forward.z, 0, forward.x)).normalize(),
            forward.add(new Vec3(forward.z, 0, -forward.x)).normalize(),
            backward.add(new Vec3(-forward.z, 0, forward.x)).normalize(),
            backward.add(new Vec3(forward.z, 0, -forward.x)).normalize()
        };

        Vec3 best = Vec3.ZERO;
        double bestScore = Double.MAX_VALUE;

        for (int i = 0; i < candidates.length; i++) {
            Vec3 dir = candidates[i];
            boolean clearRoute = true;

            // Testa o corpo em vários pontos do deslocamento até sair da copa.
            for (double distance : new double[]{0.25, 0.50, 0.75, 1.0}) {
                double dx = dir.x * distance;
                double dz = dir.z * distance;
                if (!hasClearance(dx, 0, dz)) {
                    clearRoute = false;
                    break;
                }
            }
            if (!clearRoute) continue;

            // A saída precisa estar fora das folhas e ter espaço para subir.
            BlockPos exitHead = BlockPos.containing(
                    getX() + dir.x * 0.95,
                    getY() + getBbHeight() + 0.01,
                    getZ() + dir.z * 0.95
            );
            if (level().getBlockState(exitHead).is(BlockTags.LEAVES)) continue;

            boolean verticalSpace = true;
            for (double height : new double[]{0.20, 0.45, 0.70, 1.0, 1.30, 1.60}) {
                if (!hasClearance(dir.x * 0.95, height, dir.z * 0.95)) {
                    verticalSpace = false;
                    break;
                }
            }
            if (!verticalSpace) continue;

            // Frente ganha preferência; trás é escolhida quando oferece saída melhor.
            double score = 1.0 - forward.dot(dir);
            score += countNearbyLeafSupports(exitHead) * 0.08;
            if (i >= 2) score += 0.35; // laterais são último recurso

            if (score < bestScore) {
                bestScore = score;
                best = dir;
            }
        }

        return best;
    }

    // Procura uma folha da copa alcançável e calcula a posição EXATA
    // embaixo dela. A busca inclui folhas à frente/lado do tronco, não só
    // folhas diretamente sobre a cabeça do macaco.
    private BlockPos findCanopyEntrySupport() {
        if (activeTreeX == Integer.MIN_VALUE || activeTreeTopY == Integer.MIN_VALUE) {
            return null;
        }
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        // Só procura a copa da árvore cujo tronco foi alcançado; a busca
        // começa acima do último bloco de madeira, nunca em folhas de outra árvore.
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = 1; dy <= 7; dy++) {
                    BlockPos leaf = new BlockPos(activeTreeX + dx, activeTreeTopY + dy,
                            activeTreeZ + dz);
                    if (!level().getBlockState(leaf).is(BlockTags.LEAVES)
                            || !isPartOfCanopy(leaf)) continue;

                    double targetX = leaf.getX() + 0.5;
                    double targetY = leaf.getY() - getBbHeight() - 0.01;
                    double targetZ = leaf.getZ() + 0.5;
                    double mx = targetX - getX();
                    double my = targetY - getY();
                    double mz = targetZ - getZ();
                    if (Math.abs(mx) > 1.60 || Math.abs(mz) > 1.60
                            || Math.abs(my) > 1.60
                            || !hasClearance(mx, my, mz)) continue;

                    double score = mx * mx + mz * mz + my * my * 0.7;
                    if (score < bestScore) {
                        bestScore = score;
                        best = leaf;
                    }
                }
            }
        }
        return best;
    }

    // Aproxima-se da folha em passos pequenos; nunca teleporta para a copa.
    // Retorna true somente quando já está encostado no ponto de entrada.
    private boolean alignUnderCanopy(BlockPos support) {
        double targetX = support.getX() + 0.5;
        double targetY = support.getY() - getBbHeight() - 0.001;
        double targetZ = support.getZ() + 0.5;
        double dx = targetX - getX();
        double dy = targetY - getY();
        double dz = targetZ - getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        // Não considera a entrada concluída enquanto ainda existir uma
        // folga perceptível entre os pés e a face inferior da folha.
        if (distance <= 0.015) {
            if (!hasClearance(dx, dy, dz)) return false;
            setPos(targetX, targetY, targetZ);
            setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (Math.abs(dx) > 1.60 || Math.abs(dy) > 1.60
                || Math.abs(dz) > 1.60) {
            return false;
        }

        double step = Math.min(getMovementStep(), distance);
        double mx = dx / distance * step;
        double my = dy / distance * step;
        double mz = dz / distance * step;
        if (!hasClearance(mx, my, mz)) return false;

        setPos(getX() + mx, getY() + my, getZ() + mz);
        setDeltaMovement(Vec3.ZERO);
        return false;
    }

    // Abandona uma borda sem saída. A gravidade leva o macaco para baixo;
    // depois a IA pode procurar outra árvore ou outro lado da mesma copa.
    private void dropAndRetryTree() {
        if (isWalkingUnderLeaves() || leafClimbPhase != 0 || autoClimbingTree) {
            fallingFromCanopy = true;
        }
        leafClimbPhase = 0;
        leafClimbStuckTicks = 0;
        leafClimbLastX = Double.NaN;
        leafClimbLastY = Double.NaN;
        leafClimbLastZ = Double.NaN;
        edgeForwardRemaining = 0;
        hasLeafLandingTarget = false;
        autoClimbingTree = false;
            setClimbingLeafWall(false);
        leavingCanopyEdge = false;
        setWalkingUnderLeaves(false);
        setClimbingLeafWall(false);
        setLeafMoving(false);
        leafDirection = Vec3.ZERO;
        leafDirectionTimer = 0;
        if (activeTreeX != Integer.MIN_VALUE) {
            rejectedTreeX = activeTreeX;
            rejectedTreeZ = activeTreeZ;
            rejectedTreeTicks = 600; // 30 segundos para escolher outra árvore.
        }
        activeTreeX = Integer.MIN_VALUE;
        activeTreeZ = Integer.MIN_VALUE;
        activeTreeTopY = Integer.MIN_VALUE;
        preferredCanopyDirection = Vec3.ZERO;
        setNoGravity(false);
        setDeltaMovement(0.0, -0.35, 0.0);
    }

    private void turnSmoothly(float targetYaw, float maxStep) {
        float difference = (targetYaw - getYRot()) % 360.0F;
        if (difference >= 180.0F) difference -= 360.0F;
        if (difference < -180.0F) difference += 360.0F;
        float step = Math.max(-maxStep, Math.min(maxStep, difference));
        setYRot(getYRot() + step);
    }

    private boolean hasCanopySupportAt(double x, double z) {
        // Usa exatamente a mesma detecção da folha acima da cabeça,
        // inclusive o bloco imediatamente acima do nível da entidade.
        return findLeafDirectlyAbove(x, z) != null;
    }

    private boolean hasLeafAtNearbyHeight(BlockPos pos) {
        for (int dy = -1; dy <= 1; dy++) {
            if (level().getBlockState(pos.offset(0, dy, 0)).is(BlockTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    // Conta ate duas folhas empilhadas na borda superior da copa.
    private int countVerticalCanopyLeaves(BlockPos support) {
        int count = 0;
        for (int dy = 0; dy < 2; dy++) {
            if (level().getBlockState(support.offset(0, dy, 0)).is(BlockTags.LEAVES)) {
                count++;
            } else {
                break;
            }
        }
        return count;
    }

    private double getCanopyExitHeight(BlockPos support, Vec3 outward) {
        // Usa a mesma medição da parede real, sem limite artificial de 6 blocos.
        // Assim a subida considera a altura completa das folhas conectadas.
        return getCanopyWallTopY(outward);
    }

    // Procura a parede numa área maior ao redor do macaco.
    // A busca em profundidade, lateral e altura evita perder a borda em copas irregulares.
    // Encontra o topo real da parede de folhas na borda. A escalada
    // continua até ultrapassar a última folha, em vez de parar após um bloco.
    private double getCanopyWallTopY(Vec3 outward) {
        if (outward.lengthSqr() < 0.001) return getY() + 0.10;

        BlockPos anchor = findLeafWallAnchor(outward);
        if (anchor == null) return getY() + 0.10;

        // A parede pode ser irregular: as folhas conectadas nem sempre ficam
        // empilhadas no mesmo X/Z. Mede as colunas imediatamente ligadas à
        // âncora, sem saltar espaços vazios e sem contar galhos distantes.
        int highestConnectedY = anchor.getY();
        boolean found = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) > 1) continue;
                int x = anchor.getX() + dx;
                int z = anchor.getZ() + dz;

                for (int seedOffset = -1; seedOffset <= 1; seedOffset++) {
                    int seedY = anchor.getY() + seedOffset;
                    BlockPos seed = new BlockPos(x, seedY, z);
                    var seedState = level().getBlockState(seed);
                    if (!seedState.is(BlockTags.LEAVES)
                            && !seedState.is(BlockTags.LOGS)) continue;

                    int bottomY = seedY;
                    for (int i = 0; i < 32; i++) {
                        BlockPos below = new BlockPos(x, bottomY - 1, z);
                        var state = level().getBlockState(below);
                        if (!state.is(BlockTags.LEAVES)
                                && !state.is(BlockTags.LOGS)) break;
                        bottomY--;
                    }

                    int topY = bottomY - 1;
                    for (int i = 0; i < 32; i++) {
                        BlockPos check = new BlockPos(x, bottomY + i, z);
                        var state = level().getBlockState(check);
                        if (!state.is(BlockTags.LEAVES)
                                && !state.is(BlockTags.LOGS)) break;
                        topY = check.getY();
                    }
                    if (topY >= seedY) {
                        highestConnectedY = Math.max(highestConnectedY, topY);
                        found = true;
                    }
                }
            }
        }

        if (!found) return getY() + 0.10;
        return Math.max(getY() + 0.10, highestConnectedY + 1.02);
    }

    // A subida pela lateral da copa só começa quando há pelo menos
    // dois blocos de folhas empilhados. Uma folha isolada não é uma parede.
    private boolean hasTwoVerticalLeafBlocks(BlockPos candidate) {
        for (int baseOffset = -1; baseOffset <= 1; baseOffset++) {
            BlockPos base = candidate.offset(0, baseOffset, 0);
            if (level().getBlockState(base).is(BlockTags.LEAVES)
                    && level().getBlockState(base.above()).is(BlockTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    private BlockPos findLeafWallAnchor(Vec3 outward) {
        if (outward.lengthSqr() < 0.001) return null;
        Vec3 dir = outward.normalize();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        // A lateral da copa pode ficar quase encostada no corpo ou um
        // pouco deslocada para os lados. A amostragem antiga era estreita
        // demais e podia não encontrar a parede mesmo com folhas ao alcance.
        for (double depth : new double[]{0.20, 0.35, 0.50, 0.70, 0.90}) {
            for (double lateral : new double[]{-0.65, -0.35, 0.0, 0.35, 0.65}) {
                // Varre a altura inteira da lateral e aceita a última folha
                // da borda, sem exigir duas folhas empilhadas.
                for (int dy = -3; dy <= 32; dy++) {
                    BlockPos candidate = BlockPos.containing(
                            getX() - dir.x * depth + side.x * lateral,
                            getY() + dy,
                            getZ() - dir.z * depth + side.z * lateral
                    );
                    var state = level().getBlockState(candidate);
                    boolean leafWall = state.is(BlockTags.LEAVES);
                    boolean logWall = state.is(BlockTags.LOGS);
                    if ((!leafWall && !logWall)
                            || !isHighEnoughCanopyLeaf(candidate)) {
                        continue;
                    }
                    // Na borda, até uma única folha pode iniciar a subida.
                    // A continuidade é validada bloco a bloco durante a escalada;
                    // não é necessário que esse primeiro bloco tenha vizinhos.

                    double score = Math.abs(depth - 0.45)
                            + Math.abs(lateral) * 0.75 + Math.abs(dy) * 0.12;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    // Verifica a subida em vários pontos, não apenas no próximo movimento.
    // A checagem é refeita a cada tick, então mudanças de blocos são percebidas imediatamente.
    private boolean hasClearClimbPath(double correctionX, double correctionZ, double stepY) {
        double checkHeight = Math.max(0.08, stepY) + 0.16;
        for (int i = 1; i <= 5; i++) {
            double fraction = (double) i / 5.0;
            if (!hasClearance(correctionX * fraction,
                    checkHeight * fraction, correctionZ * fraction)) {
                return false;
            }
        }
        return true;
    }

    // Reavalia as oito direções ao redor do macaco durante a subida.
    // Só escolhe uma parede se houver folha de apoio e espaço para o próximo passo.
    private Vec3 findDynamicLeafWallDirection() {
        Vec3 current = leafDirection.lengthSqr() > 0.001
                ? leafDirection.normalize() : new Vec3(0, 0, 1);
        Vec3 best = Vec3.ZERO;
        double bestScore = Double.MAX_VALUE;
        int[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };

        for (int[] d : directions) {
            Vec3 candidate = new Vec3(d[0], 0, d[1]).normalize();
            BlockPos wall = findLeafWallAnchor(candidate);
            if (wall == null) continue;

            double sideOffset = 0.5 + getBbWidth() * 0.5 + 0.015;
            double targetX = wall.getX() + 0.5 + candidate.x * sideOffset;
            double targetZ = wall.getZ() + 0.5 + candidate.z * sideOffset;
            double correctionX = targetX - getX();
            double correctionZ = targetZ - getZ();
            double length = Math.sqrt(correctionX * correctionX + correctionZ * correctionZ);
            if (length > 0.035) {
                correctionX = correctionX / length * 0.035;
                correctionZ = correctionZ / length * 0.035;
            }

            if (!hasClearClimbPath(correctionX, correctionZ, 0.08)) continue;

            double score = (1.0 - current.dot(candidate)) * 2.0
                    + Math.sqrt((targetX - getX()) * (targetX - getX())
                    + (targetZ - getZ()) * (targetZ - getZ()));
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    // Confere o apoio sob os pés durante a entrada no topo.
    // A amostragem lateral evita que a transição pare por pequenas diferenças
    // entre o centro da entidade e o centro do bloco de folhas.
    private boolean hasLandingSupportAt(double x, double z, double landingY) {
        int supportY = BlockPos.containing(x, landingY - 0.06, z).getY();
        for (double ox : new double[]{0.0, -0.22, 0.22}) {
            for (double oz : new double[]{0.0, -0.22, 0.22}) {
                BlockPos support = new BlockPos(
                        BlockPos.containing(x + ox, landingY - 0.06, z + oz).getX(),
                        supportY,
                        BlockPos.containing(x + ox, landingY - 0.06, z + oz).getZ());
                var state = level().getBlockState(support);
                if (state.is(BlockTags.LEAVES) && isPartOfCanopy(support)) return true;
                if (state.is(BlockTags.LOGS)
                        && !state.getCollisionShape(level(), support).isEmpty()) return true;
            }
        }
        return false;
    }

    // Procura um bloco de folhas firme atrás da direção de subida.
    // Só aceita posições com espaço livre para o corpo inteiro.
    private boolean findTopLandingBehind() {
        // leafDirection aponta para fora da parede. O avanço pedido é reto
        // para a FRENTE, para dentro da copa (direção oposta à parede).
        Vec3 outward = leafDirection.lengthSqr() > 0.001
                ? leafDirection.normalize()
                : new Vec3(-Math.sin(getYRot() * Math.PI / 180.0), 0,
                           Math.cos(getYRot() * Math.PI / 180.0));
        Vec3 forward = outward.scale(-1.0);
        int feetY = BlockPos.containing(getX(), getY(), getZ()).getY();

        double bestScore = Double.MAX_VALUE;
        boolean found = false;
        double bestX = 0, bestY = 0, bestZ = 0;

        // Busca somente na linha da frente. Não escolhe um alvo lateral:
        // o deslocamento da transição deve ser para dentro da copa.
        for (double distance : new double[]{0.35, 0.55, 0.75, 0.95, 1.15, 1.35, 1.60, 1.85, 2.10}) {
            double x = getX() + forward.x * distance;
            double z = getZ() + forward.z * distance;
            int blockX = BlockPos.containing(x, getY(), z).getX();
            int blockZ = BlockPos.containing(x, getY(), z).getZ();

            for (int dy = -1; dy <= 3; dy++) {
                BlockPos support = new BlockPos(blockX, feetY + dy - 1, blockZ);
                var state = level().getBlockState(support);
                boolean leafSupport = state.is(BlockTags.LEAVES)
                        && isPartOfCanopy(support);
                boolean woodSupport = state.is(BlockTags.LOGS)
                        && !state.getCollisionShape(level(), support).isEmpty();
                if (!leafSupport && !woodSupport) continue;

                double targetY = support.getY() + 1.0;
                double moveY = targetY - getY();
                if (moveY < -0.05 || moveY > 2.2) continue;
                if (!hasClearance(0, Math.max(0, moveY), 0)
                        || !hasHeadClearance(0, Math.max(0, moveY), 0)) continue;

                double targetX = blockX + 0.5;
                double targetZ = blockZ + 0.5;
                double horizontal = Math.sqrt(
                        Math.pow(targetX - getX(), 2) + Math.pow(targetZ - getZ(), 2));
                double score = horizontal + Math.abs(moveY) * 0.7;
                if (score < bestScore) {
                    bestScore = score;
                    bestX = targetX;
                    bestY = targetY;
                    bestZ = targetZ;
                    found = true;
                }
            }
        }

        hasLeafLandingTarget = found;
        if (found) {
            leafLandingX = bestX;
            leafLandingY = bestY;
            leafLandingZ = bestZ;
        }
        return found;
    }

    // Ao chegar ao topo, o macaco está olhando para o tronco.
    // O primeiro deslocamento deve ser para trás, afastando-se dele,
    // antes de recalcular rotas para procurar a borda da copa.
    private Vec3 getBackwardFromFacing() {
        double yaw = getYRot() * Math.PI / 180.0;
        return new Vec3(Math.sin(yaw), 0, -Math.cos(yaw)).normalize();
    }

    // Escolhe qualquer direção realmente caminhável sobre a copa, sem obrigar
    // o macaco a seguir um corredor ou uma rota até a borda.
    private Vec3 findFreeCanopyDirection() {
        int[][] directions = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };
        Vec3 current = leafDirection.lengthSqr() > 0.001
                ? leafDirection.normalize() : new Vec3(0, 0, 1);
        Player nearbyPlayer = level().getNearestPlayer(this, 8.0);
        Vec3 awayFromPlayer = Vec3.ZERO;
        if (nearbyPlayer != null) {
            awayFromPlayer = new Vec3(
                    getX() - nearbyPlayer.getX(), 0,
                    getZ() - nearbyPlayer.getZ());
            if (awayFromPlayer.lengthSqr() > 0.001) {
                awayFromPlayer = awayFromPlayer.normalize();
            }
        }

        Vec3 best = Vec3.ZERO;
        double bestScore = -Double.MAX_VALUE;
        double step = getMovementStep();

        for (int[] d : directions) {
            Vec3 candidate = new Vec3(d[0], 0, d[1]).normalize();
            double firstX = candidate.x * step;
            double firstZ = candidate.z * step;

            // Só anda se houver apoio na próxima posição e espaço para o corpo.
            if (!hasCanopySupportAt(getX() + firstX, getZ() + firstZ)
                    || !hasClearance(firstX, 0, firstZ)
                    || !hasHeadClearance(firstX, 0, firstZ)) {
                continue;
            }

            int supportedSteps = 1;
            // Exige uma faixa longa de folhas à frente: a IA escolhe caminhos
            // pelo interior da copa, mantendo aproximadamente um bloco de margem.
            for (int sample = 2; sample <= 24; sample++) {
                double dx = candidate.x * step * sample;
                double dz = candidate.z * step * sample;
                if (!hasCanopySupportAt(getX() + dx, getZ() + dz)
                        || !hasClearance(dx, 0, dz)
                        || !hasHeadClearance(dx, 0, dz)) {
                    break;
                }
                supportedSteps++;
            }

            // Favorece caminhos longos e variados. Se houver jogador perto,
            // a direção que se afasta dele recebe prioridade.
            double score = supportedSteps * 2.0
                    + candidate.dot(current) * 0.25
                    + random.nextDouble() * 0.35;
            if (nearbyPlayer != null && awayFromPlayer.lengthSqr() > 0.001) {
                score += candidate.dot(awayFromPlayer) * 5.0;
            }
            // Só escolhe caminhos com apoio em todos os 24 passos verificados.
            // Mantém uma margem ampla no interior da copa, longe das bordas.
            if (supportedSteps < 24) continue;

            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private void updateLeafCrawling() {
        BlockPos support = getLeafSupportAbove();

        // A altura é ajustada somente ao entrar na copa. Durante a caminhada,
        // manter o Y fixo evita tremores quando a copa tem folhas em níveis diferentes.

        // O macaco não escala a lateral da copa: permanece pendurado
        // de cabeça para baixo e percorre somente folhas que tenham apoio.
        if (leafClimbPhase != 0) {
            leafClimbPhase = 0;
            leafClimbStuckTicks = 0;
            edgeForwardRemaining = 0;
            leavingCanopyEdge = false;
            leafWallPositionLocked = false;
            setClimbingLeafWall(false);
            setWalkingUnderLeaves(true);
            setNoGravity(true);
        }

        if (support == null) {
            // Sem folha ou madeira válida diretamente acima, não pode continuar
            // andando nem permanecer suspenso. Solta a copa imediatamente:
            // dropAndRetryTree desativa noGravity e aplica velocidade para baixo.
            dropAndRetryTree();
            return;
        }

        // Quando está parado, a IA reavalia de tempos em tempos se quer voltar
        // a andar. Se não escolher retomar, continua em IDLE e não se desloca.
        if (canopyPaused) {
            setLeafMoving(false);
            setDeltaMovement(Vec3.ZERO);
            if (canopyDecisionTicks > 0) {
                canopyDecisionTicks--;
                return;
            }

            Vec3 resumeDirection = findFreeCanopyDirection();
            canopyDecisionTicks = 40 + random.nextInt(61);
            if (resumeDirection.lengthSqr() > 0.001
                    && random.nextInt(4) == 0) {
                leafDirection = resumeDirection;
                leafDirectionTimer = 4;
                canopyPaused = false;
                canopyWalkTicks = 0;
                setLeafMoving(true);
            }
            return;
        }

        // A IA escolhe espontaneamente quando fazer uma pausa na copa.
        if (canopyWalkTicks >= canopyNextPauseAt) {
            canopyWalkTicks = 0;
            canopyNextPauseAt = 100 + random.nextInt(101);
            canopyPaused = true;
            canopyDecisionTicks = 40 + random.nextInt(61);
            setLeafMoving(false);
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        // Recalcula o rumo periodicamente para explorar a copa e procurar suas bordas.
        if (leafDirectionTimer > 0) leafDirectionTimer--;
        if (leafDirection.lengthSqr() < 0.001 || leafDirectionTimer <= 0) {
            Vec3 nextDirection = findFreeCanopyDirection();

            if (nextDirection.lengthSqr() > 0.001) {
                leafDirection = nextDirection;
                leafNoRouteTicks = 0;
            } else {
                // Não conserva uma direção antiga que possa levar à beirada.
                leafDirection = Vec3.ZERO;
            }
            // Reavalia frequentemente para nunca percorrer um trecho longo
            // sem confirmar que continua existindo uma faixa segura de folhas.
            leafDirectionTimer = 4;
        }

        if (leafDirection.lengthSqr() < 0.001) {
            // Nenhuma folha vizinha com espaço livre: aguarda sem animar.
            setLeafMoving(false);
            leafNoRouteTicks++;
            if (leafNoRouteTicks >= LEAF_ROUTE_TIMEOUT_TICKS) {
                dropAndRetryTree();
            }
            return;
        }

        // Detecta a borda pelo contato da frente da caixa de colisão
        // com a última folha. O centro ainda precisa estar apoiado na copa;
        // assim o macaco só inicia a subida quando chega fisicamente à borda.
        Vec3 forward = leafDirection.normalize();
        // Testa além da frente do corpo para reconhecer a última folha
        // antes de perder o apoio, sem exigir que o macaco avance no vazio.
        // Confirma a borda com amostras sucessivas à frente. Uma única
        // falha de detecção no bloco vizinho não basta: isso evita falsos
        // positivos em copas irregulares, mas reconhece o fim real das folhas.
        boolean supportAtCenter = support != null
                || hasCanopySupportAt(getX(), getZ());
        boolean supportAheadNear = hasCanopySupportAt(
                getX() + forward.x * 0.32,
                getZ() + forward.z * 0.32);
        boolean supportAheadMiddle = hasCanopySupportAt(
                getX() + forward.x * 0.58,
                getZ() + forward.z * 0.58);
        boolean supportAheadFar = hasCanopySupportAt(
                getX() + forward.x * 0.88,
                getZ() + forward.z * 0.88);
        boolean reachedEdge = supportAtCenter
                && (!supportAheadNear
                        || !supportAheadMiddle
                        || !supportAheadFar);

        if (reachedEdge) {
            // Na beirada, tenta primeiro uma rota segura pela copa.
            // Se não existir outra faixa de folhas, solta o apoio e cai.
            Vec3 alternate = findFreeCanopyDirection();
            if (alternate.lengthSqr() > 0.001
                    && alternate.normalize().dot(forward) < 0.95) {
                leafDirection = alternate.normalize();
                leafDirectionTimer = 1;
                setLeafMoving(false);
                setClimbingLeafWall(false);
                setWalkingUnderLeaves(true);
                setNoGravity(true);
            } else {
                dropAndRetryTree();
            }
            return;
        }

        float yaw = (float) (
                Math.atan2(-leafDirection.x, leafDirection.z) * 180.0 / Math.PI
        );
        turnSmoothly(yaw, 8.0F);
        canopyWalkTicks++;
        setLeafMoving(true);
    }

    // Procura jogadores próximos na jungle. Não espera um tempo fixo:
    // aproxima-se assim que detecta alguém e acelera se o jogador se mover.
    private class FollowMonkeyGroupGoal extends Goal {
        private MacacoEntity groupLeader;
        private int recalcDelay;

        FollowMonkeyGroupGoal() {
            setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (level().isClientSide() || sleepPhase != 0
                    || !stolenItem.isEmpty() || isWalkingUnderLeaves()
                    || autoClimbingTree || leafClimbPhase != 0) {
                return false;
            }

            if (recalcDelay > 0) {
                recalcDelay--;
                return false;
            }
            recalcDelay = 20 + random.nextInt(20);

            groupLeader = null;
            double nearestDistance = 12.0 * 12.0;
            for (MacacoEntity other : level().getEntitiesOfClass(
                    MacacoEntity.class, getBoundingBox().inflate(12.0))) {
                if (other == MacacoEntity.this || !other.isAlive()
                        || other.sleepPhase != 0
                        || other.isWalkingUnderLeaves()
                        || other.autoClimbingTree) {
                    continue;
                }

                double distance = distanceToSqr(other);
                if (distance > 4.0 * 4.0 && distance < nearestDistance) {
                    nearestDistance = distance;
                    groupLeader = other;
                }
            }
            return groupLeader != null;
        }

        @Override
        public boolean canContinueToUse() {
            return groupLeader != null && groupLeader.isAlive()
                    && sleepPhase == 0 && stolenItem.isEmpty()
                    && !isWalkingUnderLeaves() && !autoClimbingTree
                    && leafClimbPhase == 0
                    && distanceToSqr(groupLeader) > 3.5 * 3.5
                    && distanceToSqr(groupLeader) < 16.0 * 16.0;
        }

        @Override
        public void start() {
            if (groupLeader != null) {
                getNavigation().moveTo(groupLeader, 1.05);
            }
        }

        @Override
        public void tick() {
            if (groupLeader != null && groupLeader.isAlive()) {
                getLookControl().setLookAt(groupLeader, 20.0F, 20.0F);
                if (distanceToSqr(groupLeader) > 3.5 * 3.5) {
                    getNavigation().moveTo(groupLeader, 1.05);
                } else {
                    getNavigation().stop();
                }
            }
        }

        @Override
        public void stop() {
            groupLeader = null;
            getNavigation().stop();
        }
    }

    private class TheftGoal extends Goal {
        private Player target;
        private Player watchedPlayer;
        private double lastPlayerX;
        private double lastPlayerY;
        private double lastPlayerZ;
        private int stationaryTicks;
        private int repathTicks;
        private boolean completedTheft;
        private static final int STATIONARY_TIME_TICKS = 100;

        TheftGoal() {
            setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (level().isClientSide() || sleepPhase != 0 || !stolenItem.isEmpty()) {
                resetStationaryDetection();
                return false;
            }

            Player nearestPlayer = null;
            double nearest = 24.0 * 24.0;
            for (Player player : level().getEntitiesOfClass(
                    Player.class, getBoundingBox().inflate(24.0))) {
                if (!player.isAlive() || player.getAbilities().instabuild
                        || player.isSpectator()) {
                    continue;
                }

                double distance = distanceToSqr(player);
                if (distance < nearest) {
                    nearest = distance;
                    nearestPlayer = player;
                }
            }

            if (nearestPlayer == null || hasEmptyHotbar(nearestPlayer)) {
                resetStationaryDetection();
                completedTheft = false;
                return false;
            }

            if (watchedPlayer != nearestPlayer) {
                completedTheft = false;
                watchedPlayer = nearestPlayer;
                lastPlayerX = nearestPlayer.getX();
                lastPlayerY = nearestPlayer.getY();
                lastPlayerZ = nearestPlayer.getZ();
                stationaryTicks = 0;
                return false;
            }

            double dx = nearestPlayer.getX() - lastPlayerX;
            double dy = nearestPlayer.getY() - lastPlayerY;
            double dz = nearestPlayer.getZ() - lastPlayerZ;
            boolean stayedStill = dx * dx + dz * dz < 0.0225
                    && Math.abs(dy) < 0.15;

            if (stayedStill) {
                stationaryTicks++;
            } else {
                stationaryTicks = 0;
                completedTheft = false;
            }

            lastPlayerX = nearestPlayer.getX();
            lastPlayerY = nearestPlayer.getY();
            lastPlayerZ = nearestPlayer.getZ();

            if (completedTheft) return false;
            if (stationaryTicks < STATIONARY_TIME_TICKS) {
                return false;
            }

            target = nearestPlayer;
            resetStationaryDetection();
            return true;
        }

        private void resetStationaryDetection() {
            watchedPlayer = null;
            stationaryTicks = 0;
        }

        @Override
        public boolean canContinueToUse() {
            // Interrompe a perseguição imediatamente se a hotbar do jogador
            // ficar vazia enquanto o macaco já estiver indo até ele.
            return target != null && target.isAlive()
                    && !hasEmptyHotbar(target)
                    && stolenItem.isEmpty()
                    && !completedTheft && sleepPhase == 0
                    && distanceToSqr(target) < 32.0 * 32.0;
        }

        @Override
        public void start() {
            completedTheft = false;
            if (target == null) return;

            // Interrompe a atividade na árvore para priorizar a aproximação do jogador.
            autoClimbingTree = false;
            leafClimbPhase = 0;
            setClimbingLeafWall(false);
            setWalkingUnderLeaves(false);
            setLeafMoving(false);
            canopyPaused = false;
            canopyDecisionTicks = 0;
            leafDirection = Vec3.ZERO;
            leafDirectionTimer = 0;
            leafSupportGraceTicks = 0;
            setNoGravity(false);
            setDeltaMovement(0.0, -0.22, 0.0);

            getNavigation().moveTo(target, 1.8);
            repathTicks = 0;
        }

        @Override
        public void tick() {
            if (target == null || !target.isAlive()) return;

            getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (--repathTicks <= 0 || !getNavigation().isInProgress()) {
                getNavigation().moveTo(target, 1.8);
                repathTicks = 5;
            }

            if (distanceToSqr(target) <= 6.25) {
                // Se houver fruta na hotbar, prioriza a fruta para comer.
                // Caso contrário, rouba o primeiro item disponível normalmente.
                int selectedSlot = -1;
                for (int slot = 0; slot < 9; slot++) {
                    ItemStack candidate = target.getInventory().getItem(slot);
                    if (!candidate.isEmpty() && isFruit(candidate)) {
                        selectedSlot = slot;
                        break;
                    }
                }
                if (selectedSlot < 0) {
                    for (int slot = 0; slot < 9; slot++) {
                        if (!target.getInventory().getItem(slot).isEmpty()) {
                            selectedSlot = slot;
                            break;
                        }
                    }
                }

                if (selectedSlot >= 0) {
                    ItemStack candidate = target.getInventory().getItem(selectedSlot);
                    // Guarda o tipo do item antes de remover a unidade do inventário.
                    // Assim, a verificação não depende de uma pilha que acabou de zerar.
                    boolean fruit = isFruit(candidate);
                    ItemStack takenItem = candidate.copyWithCount(1);
                    candidate.shrink(1);
                    completedTheft = true;
                    getNavigation().stop();

                    if (fruit) {
                        // Somente os itens reconhecidos em isFruit() são comidos.
                        startEating(takenItem);
                    } else {
                        stolenItem = takenItem;
                        MacacoEntity.this.entityData.set(STOLEN_ITEM_SYNC, stolenItem.copy());
                        stolenAtTick = tickCount;
                    }
                }
            }
        }

        @Override
        public void stop() {
            target = null;
            getNavigation().stop();
        }
    }

    // O macaco foge de zumbis/esqueletos e de jogadores que avançam em sua direção.
    private class FleeFromThreatGoal extends Goal {
        private net.minecraft.world.entity.LivingEntity threat;
        private int repathTicks;

        FleeFromThreatGoal() {
            setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        private boolean isHostileThreat(net.minecraft.world.entity.LivingEntity entity) {
            String mobId = BuiltInRegistries.ENTITY_TYPE
                    .getKey(entity.getType()).getPath();
            return mobId.equals("zombie") || mobId.equals("skeleton");
        }

        private boolean isPlayerApproaching(net.minecraft.world.entity.LivingEntity entity) {
            if (!(entity instanceof Player)) return false;
            Vec3 towardMonkey = new Vec3(
                    getX() - entity.getX(), 0.0, getZ() - entity.getZ()
            );
            if (towardMonkey.lengthSqr() < 0.001) return true;
            Vec3 movement = entity.getDeltaMovement();
            Vec3 direction = towardMonkey.normalize();
            return movement.x * direction.x + movement.z * direction.z > 0.015;
        }

        private net.minecraft.world.entity.LivingEntity findThreat() {
            return level().getEntitiesOfClass(
                    net.minecraft.world.entity.LivingEntity.class,
                    getBoundingBox().inflate(10.0),
                    entity -> entity.isAlive()
                            && (isHostileThreat(entity)
                            || isPlayerApproaching(entity)
                            || (entity instanceof Player player
                                    && hasEmptyHotbar(player)
                                    && !player.getAbilities().instabuild
                                    && !player.isSpectator()))
            ).stream().min(java.util.Comparator.comparingDouble(
                    MacacoEntity.this::distanceToSqr
            )).orElse(null);
        }

        @Override
        public boolean canUse() {
            if (level().isClientSide() || sleepPhase != 0 || !stolenItem.isEmpty()) {
                return false;
            }
            threat = findThreat();
            return threat != null;
        }

        @Override
        public boolean canContinueToUse() {
            return threat != null && threat.isAlive() && sleepPhase == 0
                    && stolenItem.isEmpty()
                    && distanceToSqr(threat) < 18.0 * 18.0;
        }

        @Override
        public void start() {
            repathTicks = 0;
            fleeFromThreat();
        }

        private void fleeFromThreat() {
            if (threat == null) return;
            double dx = getX() - threat.getX();
            double dz = getZ() - threat.getZ();
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length < 0.001) {
                dx = random.nextBoolean() ? 1.0 : -1.0;
                dz = random.nextBoolean() ? 1.0 : -1.0;
                length = Math.sqrt(dx * dx + dz * dz);
            }
            double destinationX = getX() + dx / length * 9.0;
            double destinationZ = getZ() + dz / length * 9.0;
            getNavigation().moveTo(destinationX, getY(), destinationZ, 1.8);
        }

        @Override
        public void tick() {
            if (threat == null || !threat.isAlive()) return;
            getLookControl().setLookAt(threat, 30.0F, 30.0F);
            if (--repathTicks <= 0) {
                fleeFromThreat();
                repathTicks = 10;
            }
        }

        @Override
        public void stop() {
            threat = null;
            getNavigation().stop();
        }
    }

    // Depois do roubo, prioriza fugir até uma árvore alta.
    private class FleeToTreeGoal extends Goal {
        private BlockPos targetLog;
        private double targetX;
        private double targetZ;
        private int repathTicks;
        private int searchCooldown;
        private int stuckTicks;
        private double lastX;
        private double lastZ;
        private boolean failedToReachTree;

        FleeToTreeGoal() {
            setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (searchCooldown > 0) {
                searchCooldown--;
                return false;
            }
            if (level().isClientSide() || isNightTime() || stolenItem.isEmpty() || sleepPhase != 0
                    || autoClimbingTree || isWalkingUnderLeaves()
                    || leafClimbPhase != 0) return false;

            // Chegou ao tronco: libera a prioridade de movimento para que
            // TreeClimbGoal assuma. Sem esta trava, a fuga reiniciava
            // continuamente e impedia a IA de escalada de começar.
            if (getAdjacentLogDirection() != null) return false;

            BlockPos origin = blockPosition();
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;

            // Procura primeiro a árvore qualificada mais próxima, sem varrer
            // a altura inteira do mundo nem priorizar troncos muito distantes.
            for (int dx = -32; dx <= 32; dx++) {
                for (int dz = -32; dz <= 32; dz++) {
                    if (dx * dx + dz * dz > 32 * 32) continue;
                    int x = origin.getX() + dx;
                    int z = origin.getZ() + dz;
                    for (int y = Math.max(level().getMinY(), origin.getY() - 8);
                         y <= Math.min(level().getMaxY() - 4, origin.getY() + 24); y++) {
                        BlockPos base = new BlockPos(x, y, z);
                        if (!level().getBlockState(base).is(BlockTags.LOGS)) continue;
                        if (level().getBlockState(base.below()).is(BlockTags.LOGS)) continue;

                        if (rejectedTreeTicks > 0
                                && rejectedTreeX != Integer.MIN_VALUE
                                && Math.abs(base.getX() - rejectedTreeX) <= 4
                                && Math.abs(base.getZ() - rejectedTreeZ) <= 4) {
                            continue;
                        }

                        int height = 1;
                        while (y + height < level().getMaxY()
                                && level().getBlockState(base.above(height))
                                        .is(BlockTags.LOGS)) {
                            height++;
                        }
                        if (height < 4 || !isQualifiedTree(base)) continue;

                        double distance = dx * dx + dz * dz
                                + Math.pow(y - origin.getY(), 2) * 0.20;
                        if (distance < bestDistance) {
                            bestDistance = distance;
                            best = base.immutable();
                        }
                        break;
                    }
                }
            }

            if (best != null) {
                // Prioridade: fugir para uma árvore alta e tentar escalá-la.
                targetLog = best;
                double dx = getX() - (best.getX() + 0.5);
                double dz = getZ() - (best.getZ() + 0.5);
                if (Math.abs(dx) >= Math.abs(dz)) {
                    targetX = best.getX() + 0.5 + (dx >= 0 ? 0.90 : -0.90);
                    targetZ = best.getZ() + 0.5;
                } else {
                    targetX = best.getX() + 0.5;
                    targetZ = best.getZ() + 0.5 + (dz >= 0 ? 0.90 : -0.90);
                }
                return true;
            }

            // Sem árvore identificada, não foge em direção aleatória.
            // Aguarda brevemente e procura novamente uma árvore próxima.
            targetLog = null;
            searchCooldown = 20;
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            // Assim que alcança a lateral do tronco, encerra a fuga por navegação.
            // Isso libera a prioridade MOVE para TreeClimbGoal iniciar a subida.
            return targetLog != null && !isNightTime() && !stolenItem.isEmpty() && sleepPhase == 0
                    && !autoClimbingTree && getAdjacentLogDirection() == null
                    && stuckTicks < 40
                    && distanceToSqr(targetX, getY(), targetZ) > 0.25;
        }

        @Override
        public void start() {
            repathTicks = 0;
            stuckTicks = 0;
            failedToReachTree = false;
            lastX = getX();
            lastZ = getZ();
            getNavigation().moveTo(targetX, getY(), targetZ, 1.8);
        }

        @Override
        public void tick() {
            if (stolenItem.isEmpty() || targetLog == null) return;
            getLookControl().setLookAt(targetLog.getX() + 0.5,
                    targetLog.getY() + 1.0, targetLog.getZ() + 0.5,
                    30.0F, 30.0F);
            double moved = Math.sqrt(Math.pow(getX() - lastX, 2)
                    + Math.pow(getZ() - lastZ, 2));
            if (moved > 0.06) {
                stuckTicks = 0;
                lastX = getX();
                lastZ = getZ();
            } else {
                stuckTicks++;
            }
            if (stuckTicks >= 40) {
                failedToReachTree = true;
                getNavigation().stop();
                return;
            }
            if (--repathTicks <= 0 || !getNavigation().isInProgress()) {
                getNavigation().moveTo(targetX, getY(), targetZ, 1.8);
                repathTicks = 4;
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
            if (failedToReachTree && targetLog != null
                    && getAdjacentLogDirection() == null) {
                rejectedTreeX = targetLog.getX();
                rejectedTreeZ = targetLog.getZ();
                rejectedTreeTicks = 600;
                searchCooldown = 5;
            }
            targetLog = null;
            failedToReachTree = false;
        }
    }

    private boolean isEscapeTree(BlockPos base) {
        if (!level().getBlockState(base).is(BlockTags.LOGS)
                || level().getBlockState(base.below()).is(BlockTags.LOGS)) return false;
        int height = 1;
        while (height < 4 && level().getBlockState(base.above(height))
                .is(BlockTags.LOGS)) {
            height++;
        }
        return height >= 4 && isQualifiedTree(base);
    }

    private class TreeClimbGoal extends Goal {
        private BlockPos targetLog;
        private double targetX, targetZ;
        private int cooldown;

        TreeClimbGoal() {
            setFlags(java.util.EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (cooldown > 0) { cooldown--; return false; }
            // A decisão de subir é autônoma: a presença do jogador não é
            // necessária para iniciar a busca nem impede o macaco de escolher
            // uma árvore. Quando alcançar a copa, a IA de fuga volta a atuar.
            if (level().isClientSide() || isNightTime() || sleepPhase != 0
                    || isWalkingUnderLeaves() || leafClimbPhase != 0) return false;
            BlockPos origin = blockPosition();
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;

            // Busca troncos próximos em uma faixa vertical útil. Examina
            // somente a base de cada tronco, evitando centenas de milhares
            // de verificações repetidas em cada tentativa da IA.
            for (int dx = -32; dx <= 32; dx++) {
                for (int dz = -32; dz <= 32; dz++) {
                    if (dx * dx + dz * dz > 32 * 32) continue;
                    int x = origin.getX() + dx;
                    int z = origin.getZ() + dz;
                    for (int y = Math.max(level().getMinY(), origin.getY() - 8);
                         y <= Math.min(level().getMaxY() - 4, origin.getY() + 24); y++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (!level().getBlockState(pos).is(BlockTags.LOGS)
                                || level().getBlockState(pos.below()).is(BlockTags.LOGS)) continue;

                        // Após falhar numa copa estreita, procura outra árvore
                        // em vez de voltar imediatamente ao mesmo tronco.
                        if (rejectedTreeTicks > 0
                                && rejectedTreeX != Integer.MIN_VALUE
                                && Math.abs(pos.getX() - rejectedTreeX) <= 4
                                && Math.abs(pos.getZ() - rejectedTreeZ) <= 4) {
                            continue;
                        }
                        if (!(stolenItem.isEmpty() ? isQualifiedTree(pos) : isEscapeTree(pos))) continue;

                        // Escolhe a árvore mais próxima; a altura do tronco
                        // continua sendo validada, mas não supera a proximidade.
                        double horizontalDistance = dx * dx + dz * dz;
                        double verticalDistance = y - origin.getY();
                        double score = horizontalDistance
                                + verticalDistance * verticalDistance * 0.20;
                        if (score > 0.01 && score < bestDistance) {
                            bestDistance = score;
                            best = pos.immutable();
                        }
                        // Uma base por coluna basta para identificar a árvore.
                        break;
                    }
                }
            }
            if (best == null) { cooldown = 12 + random.nextInt(14); return false; }
            targetLog = best;
            double dx = getX() - (best.getX()+0.5);
            double dz = getZ() - (best.getZ()+0.5);
            if (Math.abs(dx) >= Math.abs(dz)) {
                targetX = best.getX()+0.5+(dx >= 0 ? 0.90 : -0.90);
                targetZ = best.getZ()+0.5;
            } else {
                targetX = best.getX()+0.5;
                targetZ = best.getZ()+0.5+(dz >= 0 ? 0.90 : -0.90);
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return targetLog != null && !isNightTime() && sleepPhase == 0 && !isWalkingUnderLeaves()
                    && leafClimbPhase == 0
                    && (autoClimbingTree || getNavigation().isInProgress())
                    && distanceToSqr(targetX, getY(), targetZ) < 196.0;
        }

        @Override
        public void start() {
            autoClimbingTree = false;
            setClimbingLeafWall(false);
            activeTreeX = targetLog.getX();
            activeTreeZ = targetLog.getZ();
            activeTreeTopY = targetLog.getY();
            while (activeTreeTopY < level().getMaxY()
                    && level().getBlockState(new BlockPos(activeTreeX,
                            activeTreeTopY + 1, activeTreeZ)).is(BlockTags.LOGS)) {
                activeTreeTopY++;
            }
            preferredCanopyDirection = new Vec3(
                    targetX - (activeTreeX + 0.5), 0,
                    targetZ - (activeTreeZ + 0.5)).normalize();
            getNavigation().moveTo(targetX, getY(), targetZ,
                    stolenItem.isEmpty() ? 1.25 : 1.8);
        }

        @Override
        public void tick() {
            if (targetLog == null || sleepPhase != 0 || isWalkingUnderLeaves()) return;

            // Ao chegar ao lado do tronco, assume a escalada sem depender
            // de uma colisão horizontal perfeita com o bloco.
            if (!autoClimbingTree && distanceToSqr(
                    targetLog.getX() + 0.5, getY() + 0.5, targetLog.getZ() + 0.5
            ) < 5.0 && getAdjacentLogDirection() != null) {
                autoClimbingTree = true;
                setClimbingLeafWall(true);
                Vec3 initialTrunkDirection = getAdjacentLogDirection();
                if (initialTrunkDirection != null) {
                    treeClimbYaw = (float)(Math.atan2(-initialTrunkDirection.x,
                            initialTrunkDirection.z) * 180.0 / Math.PI);
                    MacacoEntity.this.setYRot(treeClimbYaw);
                    MacacoEntity.this.setYHeadRot(treeClimbYaw);
                    MacacoEntity.this.setYBodyRot(treeClimbYaw);
                }
                getNavigation().stop();
                setNoGravity(true);
            }
        }

        @Override
        public void stop() {
            // Se a navegação falhou antes de alcançar o tronco, marca essa
            // árvore como temporariamente rejeitada para tentar outra próxima.
            if (targetLog != null && !autoClimbingTree && !isWalkingUnderLeaves()) {
                rejectedTreeX = targetLog.getX();
                rejectedTreeZ = targetLog.getZ();
                rejectedTreeTicks = 600;
            }
            if (!isWalkingUnderLeaves()) autoClimbingTree = false;
            setClimbingLeafWall(false);
            targetLog = null;
            cooldown = 8 + random.nextInt(9);
        }
    }

    @Override
    public boolean onClimbable() {
        // A pose invertida sob a copa não é escalada: run_pe só entra
        // quando o macaco está realmente subindo em madeira.
        return this.autoClimbingTree
                || (this.horizontalCollision && getAdjacentLogDirection() != null);
    }
    @Override
    public void travel(Vec3 travelVector) {
        if (sleepPhase != 0) {
            super.travel(travelVector);
            return;
        }

        // Ao perder contato com a madeira, encerra a pose de escalada do tronco.
        // A animação volta ao controlador normal (IDLE quando estiver parado).
        if (!autoClimbingTree && leafClimbPhase != 1
                && getAdjacentLogDirection() == null) {
            setClimbingLeafWall(false);
        }

        if (leafClimbPhase == 1) {
            // Só abandona a tentativa depois de ficar realmente sem avançar por até 10 segundos.
            if (Double.isNaN(leafClimbLastX)) {
                leafClimbLastX = getX();
                leafClimbLastY = getY();
                leafClimbLastZ = getZ();
            } else {
                double moved = Math.sqrt(Math.pow(getX() - leafClimbLastX, 2)
                        + Math.pow(getY() - leafClimbLastY, 2)
                        + Math.pow(getZ() - leafClimbLastZ, 2));
                if (moved > 0.012) leafClimbStuckTicks = 0;
                else leafClimbStuckTicks++;
                leafClimbLastX = getX();
                leafClimbLastY = getY();
                leafClimbLastZ = getZ();
                if (leafClimbStuckTicks >= 20) {
                    dropAndRetryTree();
                    return;
                }
            }
            // Primeiro avança um bloco inteiro para fora da borda. Só depois
            // procura a parede e calcula quantos blocos precisa subir.
            if (edgeForwardRemaining > 0.001) {
                Vec3 forward = leafDirection.lengthSqr() > 0.001
                        ? leafDirection.normalize() : Vec3.ZERO;
                if (forward.lengthSqr() < 0.001) {
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }
                double step = Math.min(getMovementStep(), edgeForwardRemaining);
                double dx = forward.x * step;
                double dz = forward.z * step;
                if (!hasClearance(dx, 0, dz) || !hasHeadClearance(dx, 0, dz)) {
                    // Sem espaço para sair da borda: devolve a gravidade imediatamente.
                    dropAndRetryTree();
                    return;
                }
                setPos(getX() + dx, getY(), getZ() + dz);
                edgeForwardRemaining -= step;
                setDeltaMovement(Vec3.ZERO);
                if (edgeForwardRemaining <= 0.001) {
                    edgeForwardRemaining = 0;
                    BlockPos frontColumn = BlockPos.containing(getX(), getY(), getZ());
                    leafClimbTargetY = getCanopyExitHeight(frontColumn, forward);
                }
                return;
            }

            // A subida lateral pode começar mesmo com uma folha ainda sobre o macaco.
            // O corpo já fica ereto e sobe encostado na lateral da copa.
            leavingCanopyEdge = false;
            // A escalada lateral é feita na vertical, com o corpo ereto e
            // encostado na parede de folhas. Nunca sobe diagonalmente no vazio.
            setWalkingUnderLeaves(false);
            setClimbingLeafWall(true);
            Vec3 outward = leafDirection.lengthSqr() > 0.001
                    ? leafDirection.normalize() : Vec3.ZERO;
            // Mantém o modelo perfeitamente ereto e voltado para a parede
            // durante toda a escalada lateral, sem a IA girar o corpo.
            if (outward.lengthSqr() > 0.001) {
                float climbYaw = (float)(Math.atan2(-outward.x, outward.z)
                        * 180.0 / Math.PI) + 205.0F;
                setYRot(climbYaw);
                setYHeadRot(climbYaw);
                setYBodyRot(climbYaw);
            }
            BlockPos wall = findLeafWallAnchor(outward);

            // A subida só termina quando alcança a altura calculada da parede.\n\n            // A cada tick confirma novamente a parede e o espaço acima.
            // Se alguém colocar/retirar um bloco, abandona a rota obstruída
            // e procura outra parede acessível em todas as direções.
            boolean currentRouteClear = false;
            if (wall != null) {
                double testOffset = 0.5 + getBbWidth() * 0.5 + 0.015;
                double testX = wall.getX() + 0.5 + outward.x * testOffset - getX();
                double testZ = wall.getZ() + 0.5 + outward.z * testOffset - getZ();
                double testLength = Math.sqrt(testX * testX + testZ * testZ);
                if (testLength > 0.035) {
                    testX = testX / testLength * 0.035;
                    testZ = testZ / testLength * 0.035;
                }
                currentRouteClear = hasClearClimbPath(testX, testZ, 0.08);
            }
            if (!currentRouteClear) {
                // Se esta lateral não permite subir, tenta outra face da copa.
                searchAlternateCanopyEdge = true;
                Vec3 alternateWallDirection = findDynamicLeafWallDirection();
                boolean genuinelyDifferentFace = alternateWallDirection.lengthSqr() > 0.001
                        && Math.abs(outward.dot(alternateWallDirection.normalize())) < 0.90;
                if (genuinelyDifferentFace) {
                    // Só troca de face quando encontrou uma direção realmente diferente.
                    // Isso impede o macaco de girar repetidamente tentando a mesma parede.
                    leafDirection = alternateWallDirection.normalize();
                    outward = leafDirection;
                    wall = findLeafWallAnchor(outward);
                    leafWallPositionLocked = false;
                    if (wall != null) {
                        float newYaw = (float)(Math.atan2(-outward.x, outward.z)
                                * 180.0 / Math.PI) + 205.0F;
                        turnSmoothly(newYaw, 8.0F);
                    }
                } else {
                    // Sem outra face válida, avança para o topo se houver apoio;
                    // caso contrário encerra a tentativa em vez de ficar girando.
                    setClimbingLeafWall(false);
                    if (findTopLandingBehind()) {
                        leafClimbPhase = 2;
                        setLeafMoving(true);
                        this.setDeltaMovement(Vec3.ZERO);
                    } else {
                        dropAndRetryTree();
                    }
                    return;
                }
            }

            if (wall != null) {
                setClimbingLeafWall(true);
                // Durante a subida lateral, somente a orientação visual fica invertida.
                float backToWallYaw = (float)(Math.atan2(-outward.x, outward.z)
                        * 180.0 / Math.PI) + 205.0F;
                setYRot(backToWallYaw);
                setYHeadRot(backToWallYaw);
                setYBodyRot(backToWallYaw);
                double sideOffset = 0.5 + getBbWidth() * 0.5 + 0.015;
                if (!leafWallPositionLocked) {
                    double wallX = wall.getX() + 0.5 + outward.x * sideOffset;
                    double wallZ = wall.getZ() + 0.5 + outward.z * sideOffset;
                    double correctionX = wallX - this.getX();
                    double correctionZ = wallZ - this.getZ();
                    double correctionLength = Math.sqrt(correctionX * correctionX + correctionZ * correctionZ);

                    // Ajusta a posição uma única vez. Depois trava X/Z para
                    // subir em linha reta, sem balançar o corpo para os lados.
                    if (correctionLength > 0.045) {
                        double alignStep = Math.min(getMovementStep(), correctionLength);
                        double alignX = correctionX / correctionLength * alignStep;
                        double alignZ = correctionZ / correctionLength * alignStep;
                        if (hasClearance(alignX, 0, alignZ)
                                && hasHeadClearance(alignX, 0, alignZ)) {
                            this.setPos(this.getX() + alignX, this.getY(), this.getZ() + alignZ);
                            this.setDeltaMovement(Vec3.ZERO);
                            return;
                        }

                        // Se não consegue alinhar com a parede, não repete a
                        // tentativa no mesmo ponto indefinidamente. Procura uma
                        // face diferente; se não houver, tenta entrar no topo.
                        Vec3 alternate = findDynamicLeafWallDirection();
                        if (alternate.lengthSqr() > 0.001
                                && Math.abs(outward.dot(alternate.normalize())) < 0.90) {
                            leafDirection = alternate.normalize();
                            leafWallPositionLocked = false;
                            leafClimbTargetY = getCanopyWallTopY(leafDirection);
                            this.setDeltaMovement(Vec3.ZERO);
                            return;
                        }
                        setClimbingLeafWall(false);
                        if (findTopLandingBehind()) {
                            leafClimbPhase = 2;
                            setLeafMoving(true);
                            this.setDeltaMovement(Vec3.ZERO);
                            return;
                        }
                        dropAndRetryTree();
                        return;
                    }
                    leafWallLockedX = this.getX();
                    leafWallLockedZ = this.getZ();
                    leafWallPositionLocked = true;
                }

                double nextY = Math.min(this.getY() + getClimbStep(), leafClimbTargetY);
                double stepY = nextY - this.getY();
                if (stepY > 0
                        && hasClearClimbPath(0, 0, stepY)
                        && hasHeadClearance(0, stepY, 0)) {
                    this.setPos(leafWallLockedX, nextY, leafWallLockedZ);
                } else {
                    // Chegou ao fim vertical da parede. Procura apoio no topo
                    // e avança para dentro da copa, sem continuar subindo no vazio.
                    setClimbingLeafWall(false);
                    if (findTopLandingBehind()) {
                        leafClimbPhase = 2;
                        setLeafMoving(true);
                        this.setDeltaMovement(Vec3.ZERO);
                        return;
                    }
                    dropAndRetryTree();
                    return;
                }
            } else {
                // A parede acabou: tenta imediatamente avançar para o topo da copa.
                // findTopLandingBehind procura a superfície do lado de dentro,
                // na direção oposta à parede que estava sendo escalada.
                setClimbingLeafWall(false);
                if (findTopLandingBehind()) {
                    leafClimbPhase = 2;
                    setLeafMoving(true);
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }
                dropAndRetryTree();
                return;
            }
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (leafClimbPhase == 2) {
            setClimbingLeafWall(false);
            // Ao alcançar a superfície superior, volta à orientação normal.
            float topYaw = (float)(Math.atan2(-leafDirection.x, leafDirection.z)
                    * 180.0 / Math.PI);
            turnSmoothly(topYaw, 12.0F);

            if (!hasLeafLandingTarget && !findTopLandingBehind()) {
                dropAndRetryTree();
                return;
            }

            double dx = leafLandingX - getX();
            double dz = leafLandingZ - getZ();
            double dy = leafLandingY - getY();

            // Primeiro sobe até a altura da superfície. Só depois avança
            // horizontalmente para dentro da copa, evitando cortar a parede.
            if (dy > 0.04) {
                double stepY = Math.min(getClimbStep(), dy);
                if (hasClearance(0, stepY, 0)
                        && hasHeadClearance(0, stepY, 0)) {
                    this.setPos(getX(), getY() + stepY, getZ());
                } else {
                    dropAndRetryTree();
                    return;
                }
            } else {
                double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
                if (horizontalDistance <= 0.10) {
                    // Pousou no topo: encerra a escalada e volta a andar normalmente.
                    leafClimbPhase = 0;
                    hasLeafLandingTarget = false;
                    leafWallPositionLocked = false;
                    leafDirectionTimer = 18;
                    setClimbingLeafWall(false);
                    this.setWalkingUnderLeaves(false);
                    this.setNoGravity(false);
                    setLeafMoving(false);
                    if (searchAlternateCanopyEdge) {
                        // Pousou no topo: escolhe uma nova borda perpendicular
                        // à lateral bloqueada, em vez de insistir no mesmo lado.
                        Vec3 oldOutward = leafDirection.lengthSqr() > 0.001
                                ? leafDirection.normalize() : new Vec3(0, 0, 1);
                        leafDirection = new Vec3(-oldOutward.z, 0, oldOutward.x).normalize();
                        searchAlternateCanopyEdge = false;
                    } else {
                        leafDirection = Vec3.ZERO;
                    }
                } else {
                    double step = Math.min(getClimbStep(), horizontalDistance);
                    double mx = dx / horizontalDistance * step;
                    double mz = dz / horizontalDistance * step;
                    double nextX = getX() + mx;
                    double nextZ = getZ() + mz;

                    // Confirma apoio real sob o próximo ponto antes de avançar.
                    if (hasLandingSupportAt(nextX, nextZ, leafLandingY)
                            && hasClearance(mx, 0, mz)
                            && hasHeadClearance(mx, 0, mz)) {
                        this.setPos(nextX, getY(), nextZ);
                        float yaw = (float)(Math.atan2(-dx, dz) * 180.0 / Math.PI);
                        turnSmoothly(yaw, 8.0F);
                    } else {
                        // Sem caminho ou apoio à frente, solta a copa e cai.
                        dropAndRetryTree();
                        return;
                    }
                }
            }

            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (autoClimbingTree) {
            // Mantém corpo, cabeça e modelo apontados para a mesma direção
            // durante todos os ticks da escalada: a IA não pode fazê-lo virar.
            setYRot(treeClimbYaw);
            setYHeadRot(treeClimbYaw);
            setYBodyRot(treeClimbYaw);

            // A copa tem prioridade sobre a detecção lateral do tronco.
            // Isso impede que o macaco abandone a escalada antes de alcançar as folhas.
            BlockPos canopySupport = getY() + getBbHeight() >= activeTreeTopY + 0.95
                    ? findCanopyEntrySupport() : null;
            if (canopySupport != null) {
                if (alignUnderCanopy(canopySupport)) {
                    autoClimbingTree = false;
            setClimbingLeafWall(false);
                    setWalkingUnderLeaves(true);
                    setNoGravity(true);
                    // Ao alcançar a folha no alto, começa recuando para longe
                    // do tronco, evitando avançar contra a madeira da copa.
                    // Ao chegar ao alto, inicia obrigatoriamente pelo lado de trás
                    // (afastando-se do tronco). Mantém essa direção antes de
                    // permitir que a busca dinâmica escolha outra rota.
                    leafDirection = getBackwardFromFacing();
                    setLeafMoving(leafDirection.lengthSqr() > 0.001);
                    leafDirectionTimer = 18;
                }
                this.setDeltaMovement(Vec3.ZERO);
                return;
            }

            // Troncos dentro da copa não são um novo alvo: a prioridade é
            // alcançar as folhas e continuar até encontrar a borda.
            Vec3 trunkDirection = getAdjacentLogDirection();
            if (trunkDirection == null) {
                // Sem contato com a madeira, só aceita a copa específica da árvore
                // tocada e apenas depois de alcançar a altura do topo do tronco.
                BlockPos ownCanopy = getY() + getBbHeight() >= activeTreeTopY + 0.95
                        ? findCanopyEntrySupport() : null;
                if (ownCanopy != null && alignUnderCanopy(ownCanopy)) {
                    autoClimbingTree = false;
            setClimbingLeafWall(false);
                    setWalkingUnderLeaves(true);
                    setNoGravity(true);
                    // Começa pelo lado de trás da árvore, afastando-se do tronco.
                    // Não recalcula a direção nos primeiros ticks para evitar
                    // que a IA escolha andar para a frente ao entrar na copa.
                    leafDirection = getBackwardFromFacing();
                    setLeafMoving(leafDirection.lengthSqr() > 0.001);
                    leafDirectionTimer = 18;
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }
                // Não usa folhas de árvores vizinhas como apoio. Sem o topo
                // da madeira e sem a copa desta árvore, solta e tenta outra.
                dropAndRetryTree();
                return;
            } else {
                // Mantém a direção definida ao iniciar a escalada: sobe reto,
                // sem girar para os lados procurando outra face do tronco.
                double climbStep = getClimbStep();
                if (hasClearance(0, climbStep, 0)) {
                    this.setPos(this.getX(), this.getY() + climbStep, this.getZ());
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }

                // Não contorna o tronco pelas laterais: se a subida reta
                // estiver bloqueada, não muda de face nem gira para o lado.
                // Só procura a copa desta árvore se já alcançou a altura final
                // do tronco; antes disso não salta para folhas laterais.
                canopySupport = getY() + getBbHeight() >= activeTreeTopY + 0.95
                        ? findCanopyEntrySupport() : null;
                if (canopySupport != null) {
                    if (alignUnderCanopy(canopySupport)) {
                        autoClimbingTree = false;
            setClimbingLeafWall(false);
                        setWalkingUnderLeaves(true);
                        setNoGravity(true);
                        leafDirection = getBackwardFromFacing();
                        setLeafMoving(leafDirection.lengthSqr() > 0.001);
                        leafDirectionTimer = 0;
                    }
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }

                dropAndRetryTree();
                return;
            }
        }

        if (this.isWalkingUnderLeaves()) {
            if (isLeafMoving() && leafDirection.lengthSqr() > 0.001) {
                Vec3 movement = leafDirection.normalize().scale(getMovementStep());
                double nextX = getX() + movement.x;
                double nextZ = getZ() + movement.z;

                // Não ultrapassa a última folha: só avança se a próxima posição
                // também estiver apoiada por uma copa contínua.
                // Se houver qualquer bloco que não seja folha na área da cabeça,
                // abandona imediatamente a copa: não tenta atravessar nem contornar por dentro.
                if (!hasHeadClearance(movement.x, 0, movement.z)) {
                    // Madeira na lateral da rota não encerra a caminhada:
                    // recalcula uma direção livre e contorna o tronco pela copa.
                    BlockPos currentSupport = getLeafSupportAbove();
                    Vec3 alternate = currentSupport == null
                            ? Vec3.ZERO : findAdjacentLeafDirection(currentSupport);
                    if (alternate.lengthSqr() > 0.001
                            && alternate.dot(leafDirection.normalize()) < 0.995) {
                        leafDirection = alternate;
                        leafDirectionTimer = 12;
                        // Ainda não se moveu: mantém IDLE até o próximo passo real.
                        setLeafMoving(false);
                        this.setDeltaMovement(Vec3.ZERO);
                        return;
                    }
                    setLeafMoving(false);
                    leafDirectionTimer = 0;
                    this.setDeltaMovement(Vec3.ZERO);
                    return;
                }

                if (hasClearance(movement.x, 0, movement.z)
                        && hasCanopySupportAt(nextX, nextZ)) {
                    double beforeX = getX();
                    double beforeZ = getZ();
                    this.move(MoverType.SELF, movement);
                    double movedX = getX() - beforeX;
                    double movedZ = getZ() - beforeZ;

                    // Só mantém RUN quando houve deslocamento horizontal real.
                    // Se a colisão bloquear o passo, troca para IDLE e procura
                    // outra direção em vez de animar a corrida no mesmo lugar.
                    if (movedX * movedX + movedZ * movedZ > 0.000001) {
                        leafNoRouteTicks = 0;
                        setLeafMoving(true);
                    } else {
                        setLeafMoving(false);
                        leafDirectionTimer = 0;
                        leafNoRouteTicks++;
                    }
                } else {
                    // Sem apoio à frente, para e reavalia a rota antes de avançar.
                    setLeafMoving(false);
                    leafDirectionTimer = 0;
                    leafNoRouteTicks++;
                    this.setDeltaMovement(Vec3.ZERO);
                }
            }
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (this.horizontalCollision && getAdjacentLogDirection() != null) {
            setClimbingLeafWall(true);
            Vec3 movement = this.getDeltaMovement();
            double climbStep = getClimbStep();
            double climbSpeed = hasClearance(0, climbStep, 0)
                    ? climbStep : 0.0;
            this.setDeltaMovement(movement.x, climbSpeed, movement.z);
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

        if (isFruit(stack) && eatingParticleTicks <= 0) {
            if (!this.level().isClientSide()) {
                ItemStack eatenFruit = stack.copyWithCount(1);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                startEating(eatenFruit);
            } else {
                eatingParticleTicks = 40;
                crumbTimer = 0;
            }
            return InteractionResult.SUCCESS;
        }

        return super.mobInteract(player, hand);
    }

    @Override
    public void tick() {
        super.tick();

        updateSleep();

        // O servidor sincroniza o tempo da mastigação; assim, todos os clientes
        // veem a animação e as migalhas também quando o macaco rouba uma fruta.
        if (this.level().isClientSide()) {
            eatingParticleTicks = this.entityData.get(EATING_TICKS_SYNC);
        }

        if (!this.level().isClientSide()) {
            // O primeiro golpe depois do roubo faz o macaco soltar o item.
            if (!stolenItem.isEmpty() && stolenAtTick >= 0
                    && tickCount > stolenAtTick && hurtTime > 0) {
                if (this.level() instanceof ServerLevel serverLevel) {
                    spawnAtLocation(serverLevel, stolenItem.copy());
                }
                stolenItem = ItemStack.EMPTY;
                this.entityData.set(STOLEN_ITEM_SYNC, ItemStack.EMPTY);
                stolenAtTick = -1;
            }
            if (rejectedTreeTicks > 0) {
                rejectedTreeTicks--;
                if (rejectedTreeTicks == 0) {
                    rejectedTreeX = Integer.MIN_VALUE;
                    rejectedTreeZ = Integer.MIN_VALUE;
                }
            }
            if (leafClimbPhase == 0) {
                // Durante a descida para dormir, ignora folhas acima da cabeça.
                // Isso impede que o detector religue a pose invertida e a gravidade zero.
                if (fallingFromCanopy && onGround()) {
                    fallingFromCanopy = false;
                    leafSupportGraceTicks = 0;
                }

                boolean hasLeafSupport = !sleepAfterFalling && !fallingFromCanopy
                        && getLeafSupportAbove() != null;
                if (hasLeafSupport) {
                    leafSupportGraceTicks = 6;
                } else if (leafSupportGraceTicks > 0) {
                    leafSupportGraceTicks--;
                }

                // Mantém a pose invertida por alguns ticks durante pequenas falhas
                // de detecção, evitando tremedeira ao passar entre folhas.
                boolean underLeaves = !sleepAfterFalling && !fallingFromCanopy && (hasLeafSupport
                        || (isWalkingUnderLeaves()
                                && (sleepPhase != 0
                                        || leafSupportGraceTicks > 0
                                        || leafNoRouteTicks > 0)));

                if (underLeaves) {
                    autoClimbingTree = false;
            setClimbingLeafWall(false);
                }
                this.setWalkingUnderLeaves(underLeaves);

                if (underLeaves && sleepPhase == 0) {
                    updateLeafCrawling();
                } else if (!underLeaves) {
                    leafDirection = Vec3.ZERO;
                    leafDirectionTimer = 0;
                }
            } else {
                updateLeafCrawling();
            }
        }

        this.setNoGravity(
                (this.isWalkingUnderLeaves()
                        && (sleepPhase != 0 || leafClimbPhase == 0))
                || (sleepPhase == 0 && (leafClimbPhase == 1
                        || leafClimbPhase == 2 || autoClimbingTree))
        );

        // Atualiza a hitbox apenas quando muda entre pose normal e deitada.
        int hitboxMode = getHitboxMode();
        if (hitboxMode != lastHitboxMode) {
            refreshDimensions();
            lastHitboxMode = hitboxMode;
        }

        updateCollisionPose();
        updateMonkeySound();

        if (eatingParticleTicks <= 0) {
            return;
        }

        eatingParticleTicks--;

        if (!this.level().isClientSide()) {
            this.entityData.set(EATING_TICKS_SYNC, eatingParticleTicks);
            return;
        }

        crumbTimer++;

        // Solta partículas frequentes com a textura exata do alimento,
        // posicionadas na frente do focinho e com pequenos espalhamentos.
        if (crumbTimer % 2 == 0) {
            ItemStack food = this.entityData.get(EATING_ITEM_SYNC);
            if (food.isEmpty()) return;

            ItemParticleOption particle =
                    new ItemParticleOption(ParticleTypes.ITEM, food.getItem());

            double yaw = this.getYRot() * Math.PI / 180.0;
            double forwardX = -Math.sin(yaw);
            double forwardZ = Math.cos(yaw);
            double rightX = Math.cos(yaw);
            double rightZ = Math.sin(yaw);

            double mouthX = this.getX() + forwardX * 0.30;
            double mouthZ = this.getZ() + forwardZ * 0.30;
            double mouthY = this.getY() + this.getBbHeight() * 0.78;

            for (int n = 0; n < 2; n++) {
                double side = (this.random.nextDouble() - 0.5) * 0.10;
                this.level().addParticle(
                        particle,
                        mouthX + rightX * side,
                        mouthY + this.random.nextDouble() * 0.045,
                        mouthZ + rightZ * side,
                        forwardX * (0.035 + this.random.nextDouble() * 0.045)
                                + rightX * side * 0.25,
                        0.025 + this.random.nextDouble() * 0.045,
                        forwardZ * (0.035 + this.random.nextDouble() * 0.045)
                                + rightZ * side * 0.25
                );
            }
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
                new AnimationController<>("macaco_controller", 0, state -> {

                    int currentSleepPhase = this.entityData.get(SLEEP_PHASE_SYNC);
                    if (currentSleepPhase == 1) {
                        return state.setAndContinue(SLEEP_START);
                    }
                    if (currentSleepPhase == 2) {
                        return state.setAndContinue(SLEEP);
                    }
                    if (currentSleepPhase == 3) {
                        return state.setAndContinue(SLEEP_END);
                    }

                    // run_pe é exclusivo da subida lateral pela parede de folhas.
                    // No tronco, onClimbable() mantém o macaco ereto e usa a animação RUN.
                    if (leafClimbPhase == 1
                            || (isClimbingLeafWall() && !this.onClimbable())) {
                        return state.setAndContinue(RUN_PE);
                    }

                    // No tronco e na parte superior da copa, mantém a animação normal.
                    if (leafClimbPhase == 2) {
                        return state.setAndContinue(RUN);
                    }

                    if (this.isWalkingUnderLeaves()) {
                        // Sem rota detectada, fica parado em IDLE enquanto procura novamente.
                        return state.setAndContinue(isLeafMoving() ? RUN : IDLE);
                    }
                    if (this.onClimbable()) {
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

    public boolean isClimbingLeafWall() {
        return this.entityData.get(ESCALANDO_LATERAL);
    }

    public boolean isClimbingCanopyWall() {
        return leafClimbPhase == 1 && isClimbingLeafWall();
    }

    private void setClimbingLeafWall(boolean value) {
        this.entityData.set(ESCALANDO_LATERAL, value);
    }

    public void setWalkingUnderLeaves(boolean value) {
        this.entityData.set(ANDANDO_INVERTIDO, value);
    }

    public boolean isLeafMoving() {
        return this.entityData.get(MOVENDO_NAS_FOLHAS);
    }

    private void setLeafMoving(boolean value) {
        this.entityData.set(MOVENDO_NAS_FOLHAS, value);
    }
    public boolean isSleepingForTexture() {
        return sleepPhase != 0;
    }
}

