package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import java.util.List;
import java.util.function.DoubleConsumer;

/** Makes the world of one expedition. A pure function of the spec: same spec, same cells. */
public interface WorldGen {
    /** @param progress told 0 to 1 now and then, on the calling thread */
    Result generate(RunSpec spec, DoubleConsumer progress);

    record Result(CellWorld world, Layout layout, Report report) {}

    /** @param attempts 1 unless validation forced a new start @param repairs what validation had to fix */
    record Report(int attempts, List<String> repairs, long nanos) {}
}
