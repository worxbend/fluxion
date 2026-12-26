package io.worxbend.lodeember.client.sprite;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Sprites drawn as letters, art-audio.md 5.1. {@link SpriteBook} makes the frames of animations out of them; things too
 * large for a grid are drawn by code in {@link BaseArt}, {@link MachineArt} and {@link BossArt}.
 */
final class SpriteTables {
    static final Map<String, String> GRIDS = new LinkedHashMap<>();

    /** Drawn facing left; everything else faces right. */
    static final Set<String> FACING_LEFT = Set.of("enm.skitterling", "enm.cindertick", "enm.borer", "enm.spitter",
            "enm.rimeback", "enm.magmaw", "enm.lodeback", "enm.glutton");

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
        GRIDS.put("wpn.scattergun", """
            .......ssssssssss.
            ..ssssssKKKKKKKKS.
            lllsssbbssssssssss
            lll.ll.ttttt......
            ll...l............
            """);
        GRIDS.put("wpn.mortar", """
            ......sssssssssss
            ..bbbssssssssssKS
            .bbYbbssssssssKKS
            lllbbbssssssssssS
            ll.ll..tt........
            l...l............
            """);
        GRIDS.put("wpn.flamer", """
            ....bbbbbbsss.....
            .sssbbbbbbsssssss.
            lsssKEKEKssssssssE
            ll.oooooooo....sY.
            l..oooooooo.......
            ....llll..........
            """);
        GRIDS.put("wpn.cryo_lance", """
            ...ssss...........
            .ssCCCCssssss.....
            lssCiiCsswwwwwwCCC
            ll.CCCC..ssss.....
            l...ll............
            """);
        GRIDS.put("wpn.arc_coil", """
            ....ss.C.C.C......
            ..sssssbCbCbCbss..
            llssGGssssssssssCC
            ll.sss.bbbbbb.ss..
            l..ll.............
            """);
        GRIDS.put("tool.drill", """
            ...ssss.......
            .bbssssbSs....
            lbbsKEsbsSss..
            lbbssssbSsSsss
            .bbssssbsSss..
            ..l.ll.bSs....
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
        GRIDS.put("enm.cindertick", """
            ....aaaa..
            ..aaEYaaa.
            .aaEYWYEaa
            .aaEYYYEaa
            VhhaEYEaaa
            hhhhaaaah.
            n.h.h.h.h.
            ..h.h..h.h
            """);
        GRIDS.put("enm.gasbag", """
            .....mmmmm.....
            ...mmmmmmmmm...
            ..mmmmGmmmmmm..
            .mmmGGmmmmmmmm.
            .mmGGmmmmmGmmm.
            .mmmGmmmmmmmmm.
            .mmmmmmmGmmmmm.
            ..mmmmmmmmmmm..
            ..hhmmmmmmmhh..
            ...hVVhhhVVh...
            ....hhhKhhh....
            .....h.h.h.....
            ....h..h..h....
            ....h.h...h....
            ......h........
            """);
        GRIDS.put("enm.borer", """
            .....qqqqqq....
            ...qqKqqKqqqq..
            ..hhqKqqKqqKqq.
            sshhhKqqKqqKqqq
            SsshVVhKqqKqqqq
            .SsssVVhhKqqKqq
            SsssshhhhhhKqqq
            sshhhhhhhhhhhh.
            ..nhhnhhnhhnh..
            ..n..n..n..n...
            """);
        GRIDS.put("enm.spitter", """
            ......rrrrr.....
            ....rrrrrrrrr...
            ...rrGGrrrrrrr..
            ...rGGGGrrGGrr..
            ...rrGGrrrGGrrr.
            ..hhrrrrrrrrrrr.
            .hhhhrrrrGrrrr..
            hVhhhhhhhhhhhhh.
            hhhhhhhhhhhhhhh.
            nGhhhhhhhhhhhh..
            G.nhhhhhhhhhh...
            G..h.hh..hh.h...
            ...h..h..h..hh..
            ..hh..hh.hh..h..
            """);
        GRIDS.put("enm.rimeback", """
            ......C...C...........
            .....CiC.CiC...C......
            ....iiiiiiiiiiCiC.....
            ...iiiiiiiiiiiiiii....
            ..iiiiKiiiiiKiiiiii...
            .iiiiiKiiiiiiKiiiiii..
            CiiiiiKiiiiiiKiiiiiii.
            iihhhhhKiiiiiKiiiiiii.
            hhVVhhhhKKKKKKiiiihhh.
            hhVVhhhhhhhhhhhhhhhhh.
            hhhhhhhhhhhhhhhhhhhhh.
            .nhnhhhhhhhhhhhhhhhh..
            ...hhhhh.hhh..hhhhh...
            ...hhhh...hh...hhhh...
            ...hhhh...hh...hhhh...
            ..nnhnh..nhn..nhnnh...
            """);
        GRIDS.put("enm.magmaw", """
            ...aaaaa....................
            .aaaaaaaaa......aaaa........
            aaEVaaaaaaaaaaaaaaaaaa......
            aaaaaaaEYaaaEYaaaEYaaaaa....
            nYnYnaaEYEaaEYEaaEYEaaaaaa..
            YWYWYEaaYaaaaYaaaaYaaaEaaaaa
            nYnYnaaaaaaaaaaaaaaaaaaEaaaE
            aaaaaaaaaaaaaaaaaaaaaaaa.EE.
            .aaaaaaa..aaaaaa..aaaaa.....
            ....aa......aa......a.......
            """);
        GRIDS.put("enm.lodeback", """
            ...........BB.....bbb.........
            .........bBbbqq..bBbbb.EE.....
            ......qqqbbbbqqqqbbbbbEYYE....
            ....qqqqqqbbqqqqqqbbbqEYFYE...
            ...qqqqqqqqKqqqqqqqqKqEYFYEq..
            ..qqqBbqqqqKqqqqbbqqKqqEYEqqq.
            ..qqbbbbqqKqqqqBbbbqqKqqqqqqq.
            .qqqqbbqqqKqqqqqbbqqqKqqbBqqqq
            hhqqqqqqqqKqqqqqqqqqqKqbbbbqqq
            hhhhqqqqqKqqqqqqqqqqqKqqbbqqqq
            hhhhhqqqqKqqqqqqqqqqqqKqqqqqqq
            hVVhhhqqqKqqqBbqqqqqqqKqqqqqqq
            hVVhhhhqqKqqqbbqqqqqqqKqqqqqq.
            hhhhhhhhhKKKKKKKKKKKKKKKKqqqh.
            hhhhhhhhhhhhhhhhhhhhhhhhhhhhh.
            nhnhnhhhhrrrrrrrrrrrrrhhhhhhh.
            n.n.nhhhhhrrrrrrrrrrrhhhhhhh..
            ....hhhhhh..hhhh..hhhh.hhhhh..
            ....hhhhh...hhh....hhh.hhhhh..
            ....hhhhh...hhh....hhh..hhhh..
            ....hhhhh...hhh....hhh..hhhh..
            ...nhnhnh..nhnhn..nhnhnnhnhn..
            """);
        GRIDS.put("enm.glutton", """
            .......bbbbbb.....
            .....bbBbbbBbbb...
            ....bbbbbKbbbbbb..
            ...bbBbbbKbbbBbbb.
            ..bbbbbbbKbbbbbbb.
            .nnbbbbbbKbbbbbbbb
            nGGnbEEEEEEEEEbbbb
            nGGnEYYYYYYYYYEbbb
            nnnnEYFWFYFWFYEbbb
            KnKnEYYFYYYFYYEbb.
            .nn.lEEEEEEEEEll..
            ..ll..ll...ll..ll.
            ..ll..ll...ll..ll.
            """);
        GRIDS.put("item.lantern", """
            ..ss..
            .s..s.
            bbbbbb
            sYWWYs
            sYWWYs
            sEYYEs
            bbbbbb
            """);
        GRIDS.put("prop.glowcap", """
            ...ggggg....
            .ggGggggGg..
            ggggggGggggg
            gGgggggggggg
            ..nGnGnGn...
            ....nnn.....
            ....nn......
            ....nn......
            ...nnn......
            ...nnnn.....
            """);
        GRIDS.put("prop.glowcap.small", """
            ..ggg..
            gGgggGg
            ggggggg
            .nGnGn.
            ...n...
            ..nn...
            """);
        GRIDS.put("tool.satchel", """
            ..Y...
            .llll.
            lbllbl
            lllKll
            lbllbl
            .llll.
            """);
        GRIDS.put("tool.siphon", """
            ..ssss........
            .sCwwwss......
            lsCwwwssssssss
            lswwwwsss....S
            .sssssbb......
            ..l.ll........
            """);
        GRIDS.put("tool.fabricator", """
            ..ssssss....
            .sYYYYYYss..
            lsYYYYYYsssS
            l.ssssssss..
            ..l.ll......
            """);
        GRIDS.put("shot.rivet", """
            YYWW
            """);
        GRIDS.put("shot.pellet", """
            YW
            """);
        GRIDS.put("shot.turret", """
            EYW
            """);
        GRIDS.put("shot.mortar", """
            .sss.
            ssssS
            sKEKs
            sssss
            .sss.
            """);
        GRIDS.put("shot.satchel", """
            ..Y...
            .llll.
            lbllbl
            lllKll
            lbllbl
            .llll.
            """);
        GRIDS.put("shot.acid", """
            .AAA.
            AAAAA
            AANAA
            AAAAA
            .AAA.
            """);
        GRIDS.put("shot.slag", """
            ..aEa..
            .aEYEa.
            aEYWYEa
            EYWWYEa
            aEYYEaa
            .aEEaa.
            ..aaa..
            """);
        GRIDS.put("shot.icicle", """
            iiiiCCC..
            iiiiiCCCC
            iiiiCCC..
            """);
        GRIDS.put("shot.ice", """
            .CiC.
            CiiiC
            .CiC.
            """);
        GRIDS.put("shot.flame", """
            .EY.
            EYWY
            .EY.
            """);
        GRIDS.put("pick.iron", """
            ..sssS.
            .sssssS
            sssssss
            .ssssl.
            """);
        GRIDS.put("pick.coal", """
            .KqqK..
            KKKKqK.
            KKqKKKK
            .KKKKK.
            """);
        GRIDS.put("pick.gold", """
            ..bbB..
            .bbbbB.
            bbbbbbb
            bbbbbbb
            .bbbbb.
            """);
        GRIDS.put("pick.blastspar", """
            ...P...
            .P.p.P.
            ..ppp..
            pppPppp
            ..ppp..
            .p.p.p.
            """);
        GRIDS.put("pick.rimeglass", """
            ...C...
            ..CCi..
            .CCiii.
            .CiCii.
            ..iii..
            """);
        GRIDS.put("pick.ember", """
            ...E...
            ..EYE..
            .EYFYE.
            .EYFEE.
            .EYEEE.
            ..EEE..
            """);
        GRIDS.put("pick.heartstone", """
            .EE.EE.
            EYYEYYE
            EYFFFYE
            EYFWFYE
            .EYFYE.
            ..EYE..
            ...E...
            """);
        GRIDS.put("pick.glimmer", """
            .Y
            YW
            """);
        GRIDS.put("prop.mission_crate", """
            bttttttttttb
            tttttttttttt
            tKtttttttKtt
            ssssssYsssss
            tttttEYEtttt
            tttttttttttt
            tKtttttttKtt
            bttttttttttb
            """);
        GRIDS.put("poi.cache", """
            ..tttttttttt..
            .tttttttttttt.
            tttttttttttttt
            bbbbbbbbbbbbbb
            tttttsBBsttttt
            tttttsKKsttttt
            tttttttttttttt
            bttttttttttttb
            tttttttttttttt
            """);
        GRIDS.put("poi.cache/open", """
            ..tttttttttt..
            .ttttttttttttt
            tKKKKKKKKKKKKt
            bKKKKKKKKKKKKb
            tKBbKKYKKbBKKt
            bbbbbbbbbbbbbb
            tttttsKKsttttt
            tttttttttttttt
            bttttttttttttb
            tttttttttttttt
            """);
        GRIDS.put("item.helmet", """
            ...bbbb...
            .bbbbbbbb.
            bbbbbbbbbb
            bbbbbbbbbb
            bbKKKKKKKb
            bbKYWYEEKb
            bbKKKKKKKb
            .bbbbbbbb.
            """);
        GRIDS.put("str.turret", """
            ....ss....
            ...ssss...
            ..ssbbss..
            .sssKKsss.
            ss.s..s.ss
            s..s..s..s
            """);
        GRIDS.put("str.turret.head", """
            .sssss........
            ssssssssssssss
            sYEsssssssssSS
            ssssssssss....
            .bbbbb........
            """);
    }

    private SpriteTables() {}
}
