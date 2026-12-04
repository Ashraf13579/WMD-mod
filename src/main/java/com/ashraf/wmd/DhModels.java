package com.ashraf.wmd;

import java.util.List;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockModelOverrideEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockStateWrapperCreatedEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.objects.render.DhApiModelQuad;
import com.seibel.distanthorizons.coreapi.util.TextureUtil;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

final class DhModels {

    private DhModels() {}

    private static final float[] U = { 0.0F, 0.0F, 1.0F, 1.0F };
    private static final float[] V = { 0.0F, 1.0F, 1.0F, 0.0F };

    private static final int[] TEX_TOP = makeTile(0xFF7B8592, 0xFF66707D, 0);
    private static final int[] TEX_SIDE = makeTile(0xFF5D6774, 0xFF4B535F, 0xFF4AA3FF);
    private static final int[] TEX_BOTTOM = makeTile(0xFF3E454F, 0xFF353B44, 0);

    private static boolean bound;

    static void init() {
        if (bound) return;
        bound = true;
        DhApi.events.bind(DhApiBlockStateWrapperCreatedEvent.class, new DhApiBlockStateWrapperCreatedEvent() {
            @Override
            public void blockStateWrapperCreated(DhApiEventParam<EventParam> e) {
                if (!(e.value.getBlockStateWrapper().getWrappedMcObject() instanceof BlockState st)) return;
                if (MachineSilhouettes.isFiller(st)) {
                    e.value.setAllowApiModelOverride(true);
                    e.value.setBlockMaterial(EDhApiBlockMaterial.AIR);
                    e.value.setOpacity(0);
                    return;
                }
                if (!MachineSilhouettes.handles(st)) return;
                e.value.setAllowApiModelOverride(true);
                e.value.setBlockMaterial(EDhApiBlockMaterial.METAL);
                e.value.setOpacity(15);
            }
        });
        DhApi.events.bind(DhApiBlockModelOverrideEvent.class, new DhApiBlockModelOverrideEvent() {
            @Override
            public void onBlockModelOverridden(DhApiEventParam<EventParam> e) {
                if (!(e.value.getBlockStateWrapper().getWrappedMcObject() instanceof BlockState st)) return;
                if (MachineSilhouettes.isFiller(st)) { e.value.clearQuads(); return; }
                if (!MachineSilhouettes.handles(st)) return;
                List<AABB> boxes = MachineSilhouettes.boxesFor(st);
                if (boxes.isEmpty()) return;
                e.value.clearQuads();
                for (AABB b : boxes) addBox(e.value, b);
            }
        });
        Wmd.LOGGER.info("Distant Horizons 3.4 block-model silhouettes registered");
    }

    private static void addBox(DhApiBlockModelOverrideEvent.EventParam out, AABB b) {
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        if (x1 - x0 < 1.0E-4F || y1 - y0 < 1.0E-4F || z1 - z0 < 1.0E-4F) return;
        out.addQuad(new DhApiModelQuad(new float[] { x0, x0, x1, x1 }, new float[] { y1, y1, y1, y1 }, new float[] { z0, z1, z1, z0 }, U, V, TEX_TOP, null));
        out.addQuad(new DhApiModelQuad(new float[] { x0, x0, x1, x1 }, new float[] { y0, y0, y0, y0 }, new float[] { z1, z0, z0, z1 }, U, V, TEX_BOTTOM, null));
        out.addQuad(new DhApiModelQuad(new float[] { x1, x1, x0, x0 }, new float[] { y1, y0, y0, y1 }, new float[] { z0, z0, z0, z0 }, U, V, TEX_SIDE, null));
        out.addQuad(new DhApiModelQuad(new float[] { x0, x0, x1, x1 }, new float[] { y1, y0, y0, y1 }, new float[] { z1, z1, z1, z1 }, U, V, TEX_SIDE, null));
        out.addQuad(new DhApiModelQuad(new float[] { x0, x0, x0, x0 }, new float[] { y1, y0, y0, y1 }, new float[] { z0, z0, z1, z1 }, U, V, TEX_SIDE, null));
        out.addQuad(new DhApiModelQuad(new float[] { x1, x1, x1, x1 }, new float[] { y1, y0, y0, y1 }, new float[] { z1, z1, z0, z0 }, U, V, TEX_SIDE, null));
    }

    private static int[] makeTile(int fill, int border, int accent) {
        int s = TextureUtil.TEXTURE_WIDTH_AND_HEIGHT;
        int[] px = new int[s * s];
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                boolean edge = x == 0 || y == 0 || x == s - 1 || y == s - 1;
                boolean strip = accent != 0 && y == 2 && x >= 2 && x < s - 2;
                px[y * s + x] = strip ? accent : edge ? border : fill;
            }
        }
        return px;
    }
}
