package io.worxbend.lodeember.client.sprite;

import java.util.LinkedHashMap;
import java.util.Map;

/** Every sprite grid, by id. A frame of an animation is {@code id/anim/frame}. */
final class SpriteTables {
    static final Map<String, String> GRIDS = new LinkedHashMap<>();

    static {
        GRIDS.put("prospector", """
            .....bbbb.....
            ...bbbbbbbb...
            ..bbbbbbbbbb..
            ..bbbbbbbbbbb.
            ..bbbKKKKKKKb.
            ..bbbKYWYEEKb.
            ..bbbKKKKKKKb.
            ...bbbbbbbbb..
            ..ooooooooo...
            ss.oooooooo...
            sssccccccccc..
            sEsccccccccc..
            sEsccccccccc..
            ssslllbBllll..
            .s.ccccccccc..
            ...cccc.cccc..
            ...lll...lll..
            ...llll..llll.
            """);
        GRIDS.put("wpn.rivet_gun", """
            ....bbbb..........
            .ssssssssssssss...
            sssKEKEKsssssssssS
            .lllssssssbbb.....
            .ll..ll...........
            .l................
            """);
        GRIDS.put("enm.skitterling", """
            ...hhhhh...
            .hhhhhhhhh.
            hhhKhhKhhhh
            VVhhhhhhhhh
            hrrrrrrrrh.
            n.h.h..h.h.
            .h..h..h..h
            """);
        GRIDS.put("shot.rivet", """
            YYWW
            """);
    }

    private SpriteTables() {}
}
