package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.WorldGen;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;

/** @param saves written on every banking, purchase and run end */
public record RunSetup(RunSpec spec, Profile profile, SaveStore saves, WorldGen gen) {}
