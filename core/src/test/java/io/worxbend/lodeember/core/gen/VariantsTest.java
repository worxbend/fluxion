package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Layers that are not their usual selves. {@link VariantSweep} tries many more seeds. */
@ResourceLock("big-world")
class VariantsTest {
    @Test
    void theFirstExpeditionIsAlwaysPlain() {
        for (long seed = 0; seed < 200; seed++) {
            for (int tier = 0; tier <= 4; tier++) {
                assertEquals(Variant.PLAIN, Variants.of(RunSpec.first(seed), tier));
            }
        }
    }

    @Test
    void theLayerOfTheContractChangesMoreOften() {
        int own = 0;
        int other = 0;
        for (long seed = 0; seed < 1000; seed++) {
            for (int tier = 1; tier <= 4; tier++) {
                Variant v = Variants.of(WorldPicture.spec(seed, "msn.haul", 2), tier);
                assertTrue(v == Variant.PLAIN || v.tier == tier);
                own += tier == 2 && v != Variant.PLAIN ? 1 : 0;
                other += tier != 2 && v != Variant.PLAIN ? 1 : 0;
            }
        }
        assertEquals(0.7f, own / 1000f, 0.05f);
        assertEquals(0.5f, other / 3000f, 0.05f);
    }

    /** The card of a contract asks {@link Variants#of}; the world and its layout have to agree. */
    @ParameterizedTest
    @EnumSource(names = "PLAIN", mode = EnumSource.Mode.EXCLUDE)
    void theWorldIsWhatTheCardSays(Variant v) {
        RunSpec spec = VariantSweep.specs(v.tier, true, 70, 1).getFirst();
        WorldGen.Result made = new LayeredWorldGen().generate(spec, _ -> {});
        assertEquals(v, made.layout().variant(v.tier));
        CellWorld w = made.world();
        WorldChecks.all(spec, w, made.layout().places());
        switch (v) {
            case DUST -> {
                int loose = count(w, v, Mat.SAND, Mat.GRAVEL);
                float share = loose / (float) (loose + count(w, v, Mat.SANDSTONE, Mat.STONE));
                assertTrue(share > 0.12f && share < 0.22f, "loose rock " + share);
                // The ground right below the surface stays loam.
                assertTrue(count(w, v, Mat.SANDSTONE) > 8 * count(w, v, Mat.LOAM, Mat.CLAY, Mat.ROOT));
            }
            case BLACKDAMP -> assertTrue(count(w, v, Mat.COAL) > 10 * 520 && count(w, v, Mat.ACID) == 0);
            case DROWNED -> {
                assertEquals(0, count(w, v, Mat.ICE, Mat.SNOW));
                assertTrue(count(w, v, Mat.WATER) > 50_000);
            }
            default -> assertTrue(count(w, v, Mat.OBSIDIAN) > 300_000 && count(w, v, Mat.WATER) > 7000);
        }
    }

    private static int count(CellWorld w, Variant v, int... mats) {
        int n = 0;
        for (int mat : mats) {
            n += Inspector.count(w, mat, v.tier);
        }
        return n;
    }
}
