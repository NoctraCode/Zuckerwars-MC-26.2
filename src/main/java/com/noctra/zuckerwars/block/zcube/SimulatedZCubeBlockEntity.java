package com.noctra.zuckerwars.block.zcube;

import com.geckolib.animatable.GeoBlockEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.util.GeckoLibUtil;
import com.noctra.zuckerwars.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * update9 (Step 7): Block entity for the placeable 3x3 animated rotating "Simulated Z Cube".
 * Plays a continuous Rubik's-cube-style slice rotation animation via GeckoLib 5.
 */
public class SimulatedZCubeBlockEntity extends BlockEntity implements GeoBlockEntity {
    private static final RawAnimation RUBIKS_ROTATE = RawAnimation.begin().thenLoop("animation.simulated_z_cube.rubiks_rotate");
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public SimulatedZCubeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SIMULATED_Z_CUBE_BE.get(), pos, state);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<SimulatedZCubeBlockEntity> ctrl = new AnimationController<>("spin", 0, test -> test.setAndContinue(RUBIKS_ROTATE));
        ctrl.setSoundKeyframeHandler(e -> {});
        ctrl.setParticleKeyframeHandler(e -> {});
        ctrl.setCustomInstructionKeyframeHandler(e -> {});
        controllers.add(ctrl);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }
}
