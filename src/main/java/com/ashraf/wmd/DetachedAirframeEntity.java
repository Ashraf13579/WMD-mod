package com.ashraf.wmd;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class DetachedAirframeEntity extends Entity {

    private static final EntityDataAccessor<String> D_MODEL = SynchedEntityData.defineId(DetachedAirframeEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> D_MIRROR = SynchedEntityData.defineId(DetachedAirframeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> D_PRI = SynchedEntityData.defineId(DetachedAirframeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> D_ACC = SynchedEntityData.defineId(DetachedAirframeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> D_TRM = SynchedEntityData.defineId(DetachedAirframeEntity.class, EntityDataSerializers.INT);

    private static final int MAX_AGE = 120;
    public float spinX, spinY, spinZ;
    private final float rateX, rateY, rateZ;

    public DetachedAirframeEntity(EntityType<? extends DetachedAirframeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
        this.rateX = (level.random.nextFloat() - 0.5F) * 16.0F;
        this.rateY = (level.random.nextFloat() - 0.5F) * 12.0F;
        this.rateZ = (level.random.nextFloat() - 0.5F) * 18.0F;
    }

    public void configure(String model, boolean mirror, int pri, int acc, int trm) {
        entityData.set(D_MODEL, model == null ? "mod_wing_swept" : model);
        entityData.set(D_MIRROR, mirror);
        entityData.set(D_PRI, pri & 0xFFFFFF);
        entityData.set(D_ACC, acc & 0xFFFFFF);
        entityData.set(D_TRM, trm & 0xFFFFFF);
    }

    public String modelName() { return entityData.get(D_MODEL); }
    public boolean mirror() { return entityData.get(D_MIRROR); }
    public int primaryRgb() { return entityData.get(D_PRI); }
    public int accentRgb() { return entityData.get(D_ACC); }
    public int trimRgb() { return entityData.get(D_TRM); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(D_MODEL, "mod_wing_swept");
        b.define(D_MIRROR, false);
        b.define(D_PRI, 0);
        b.define(D_ACC, 0);
        b.define(D_TRM, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > MAX_AGE) {
            if (!level().isClientSide) discard();
            return;
        }
        Vec3 v = getDeltaMovement().scale(0.985).add(0.0, -0.045, 0.0);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        spinX += rateX;
        spinY += rateY;
        spinZ += rateZ;

        if (level().isClientSide) {
            level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY(), getZ(), 0.0, 0.04, 0.0);
            level().addParticle(ParticleTypes.FLAME, getX(), getY(), getZ(), (random.nextDouble() - 0.5) * 0.08, 0.02, (random.nextDouble() - 0.5) * 0.08);
            if (tickCount % 3 == 0) level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), (random.nextDouble() - 0.5) * 0.25, 0.05, (random.nextDouble() - 0.5) * 0.25);
            VeilBridge.glow(0x5E00_0000_0000_0000L ^ getId(), getX(), getY(), getZ(), 1.0F, 0.45F, 0.12F, 12.0F, 1.4F, 4L);
        } else if (level() instanceof net.minecraft.server.level.ServerLevel sl) {
            if (isInWater()) {
                ModWingBlockEntity.waterGeyser(sl, position());
                discard();
            } else if (onGround() || horizontalCollision) {
                ModWingBlockEntity.groundFireball(sl, position(), getDeltaMovement());
                discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        configure(tag.getString("m"), tag.getBoolean("mir"), tag.getInt("p"), tag.getInt("a"), tag.getInt("t"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("m", modelName());
        tag.putBoolean("mir", mirror());
        tag.putInt("p", primaryRgb());
        tag.putInt("a", accentRgb());
        tag.putInt("t", trimRgb());
    }
}
