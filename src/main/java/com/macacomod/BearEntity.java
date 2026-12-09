package com.macacomod;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class BearEntity extends Animal implements GeoEntity {

    // 0 = acordado; 1 = deitando; 2 = dormindo; 3 = levantando.
    private static final EntityDataAccessor<Integer> SLEEP_PHASE =
            SynchedEntityData.defineId(BearEntity.class, EntityDataSerializers.INT);

    private static final RawAnimation IDLE =
            RawAnimation.begin().thenLoop("animation.bear.idle");
    private static final RawAnimation RUN =
            RawAnimation.begin().thenLoop("animation.bear.run");
    private static final RawAnimation SLEEP_START =
            RawAnimation.begin().thenPlay("animation.bear.sleep_start");
    private static final RawAnimation SLEEP_HOLD =
            RawAnimation.begin().thenLoop("animation.bear.sleep_hold");
    private static final RawAnimation SLEEP_END =
            RawAnimation.begin().thenPlay("animation.bear.sleep_end");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private int angerTicks;
    private int sleepPhase;
    private int sleepAnimationTicks;
    private int sleepStartDelay = -1;
    private boolean sleptThisNight;

    // 24 ticks = 1,2 s para deitar; 12 ticks = 0,6 s para levantar.
    private static final int SLEEP_START_TICKS = 24;
    private static final int SLEEP_END_TICKS = 12;

    public BearEntity(EntityType<? extends Animal> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 6.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SLEEP_PHASE, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    private boolean isNightTime() {
        return level().isDarkOutside();
    }

    private void setSleepPhase(int phase) {
        sleepPhase = phase;
        entityData.set(SLEEP_PHASE, phase);
    }

    private void updateSleep() {
        if (level().isClientSide()) {
            sleepPhase = entityData.get(SLEEP_PHASE);
        } else {
            boolean night = isNightTime();

            if (!night) {
                sleptThisNight = false;
                sleepStartDelay = -1;
            }

            // Só começa a dormir à noite, quando não está perseguindo um alvo.
            if (sleepPhase == 0 && night && onGround() && !isInWater()
                    && getTarget() == null && !sleptThisNight) {
                if (sleepStartDelay < 0) {
                    sleepStartDelay = random.nextInt(101);
                }

                if (sleepStartDelay > 0) {
                    sleepStartDelay--;
                } else {
                    setSleepPhase(1);
                    sleepAnimationTicks = 0;
                    sleepStartDelay = -1;
                }
            } else if (sleepPhase == 0 && (!night || getTarget() != null)) {
                sleepStartDelay = -1;
            }

            // Deita até o fim da primeira parte da animação.
            if (sleepPhase == 1) {
                sleepAnimationTicks++;
                if (sleepAnimationTicks >= SLEEP_START_TICKS) {
                    sleepAnimationTicks = 0;
                    if (night) {
                        setSleepPhase(2);
                    } else {
                        setSleepPhase(3);
                    }
                }
            }

            // Continua deitado durante a noite. Só começa a levantar de dia.
            if (sleepPhase == 2 && !night) {
                setSleepPhase(3);
                sleepAnimationTicks = 0;
            }

            // Executa a segunda parte uma única vez e volta ao comportamento normal.
            if (sleepPhase == 3) {
                sleepAnimationTicks++;
                if (sleepAnimationTicks >= SLEEP_END_TICKS) {
                    sleepAnimationTicks = 0;
                    setSleepPhase(0);
                    sleptThisNight = true;
                }
            }
        }

        // Pausa a IA inteira, não apenas a navegação: não anda, não ataca e não olha ao redor.
        boolean sleepingOrTransitioning = sleepPhase != 0;
        setNoAi(sleepingOrTransitioning);

        if (sleepingOrTransitioning) {
            getNavigation().stop();
            setDeltaMovement(0.0, 0.0, 0.0);
        }
    }

    @Override
    public void tick() {
        super.tick();
        updateSleep();

        if (level().isClientSide() || sleepPhase != 0) {
            return;
        }

        if (angerTicks > 0) {
            angerTicks--;
            if (angerTicks == 0 && getTarget() instanceof Player
                    && getTarget() != getLastHurtByMob()) {
                setTarget(null);
                getNavigation().stop();
            }
        }

        if (angerTicks == 0 && getTarget() == null && random.nextInt(3600) == 0) {
            Player player = level().getEntitiesOfClass(
                    Player.class,
                    getBoundingBox().inflate(10),
                    p -> p.isAlive() && !p.isCreative() && !p.isSpectator()
            ).stream()
                    .min((a, b) -> Double.compare(distanceToSqr(a), distanceToSqr(b)))
                    .orElse(null);

            if (player != null) {
                angerTicks = 240;
                setTarget(player);
            }
        }
    }

    public boolean isSleepingForModel() {
        return entityData.get(SLEEP_PHASE) != 0;
    }

    public boolean isMovingForModel() {
        return sleepPhase == 0 && (
                getNavigation().isInProgress()
                || getDeltaMovement().horizontalDistanceSqr() > 0.0001
        );
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>("bear_controller", 0, state -> {
            int phase = entityData.get(SLEEP_PHASE);

            if (phase == 1) return state.setAndContinue(SLEEP_START);
            if (phase == 2) return state.setAndContinue(SLEEP_HOLD);
            if (phase == 3) return state.setAndContinue(SLEEP_END);

            if (isMovingForModel()) return state.setAndContinue(RUN);
            return state.setAndContinue(IDLE);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
