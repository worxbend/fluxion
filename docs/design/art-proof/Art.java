final class Art {
  static final Spr PLAYER=Spr.of("""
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
    ...llll..llll.""");
  static final Spr GUN=Spr.of("""
    ....bbbb..........
    .ssssssssssssss...
    sssKEKEKsssssssssS
    .lllssssssbbb.....
    .ll..ll...........
    .l................""");
  static final Spr SKITTER=Spr.of("""
    ...hhhhh...
    .hhhhhhhhh.
    hhhKhhKhhhh
    VVhhhhhhhhh
    hrrrrrrrrh.
    n.h.h..h.h.
    .h..h..h..h""");
  static final Spr SPITTER=Spr.of("""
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
    ..hh..hh.hh..h..""");
  static final Spr TICK=Spr.of("""
    ....aaaa..
    ..aaEYaaa.
    .aaEYWYEaa
    .aaEYYYEaa
    VhhaEYEaaa
    hhhhaaaah.
    n.h.h.h.h.
    ..h.h..h.h""");
  static final Spr GASBAG=Spr.of("""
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
    ......h........""");
  static final Spr BORER=Spr.of("""
    .....qqqqqq....
    ...qqKqqKqqqq..
    ..hhqKqqKqqKqq.
    sshhhKqqKqqKqqq
    SsshVVhKqqKqqqq
    .SsssVVhhKqqKqq
    SsssshhhhhhKqqq
    sshhhhhhhhhhhh.
    ..nhhnhhnhhnh..
    ..n..n..n..n...""");
  static final Spr RIMEBACK=Spr.of("""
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
    ..nnhnh..nhn..nhnnh...""");
  static final Spr MAGMAW=Spr.of("""
    ...aaaaa....................
    .aaaaaaaaa......aaaa........
    aaEVaaaaaaaaaaaaaaaaaa......
    aaaaaaaEYaaaEYaaaEYaaaaa....
    nYnYnaaEYEaaEYEaaEYEaaaaaa..
    YWYWYEaaYaaaaYaaaaYaaaEaaaaa
    nYnYnaaaaaaaaaaaaaaaaaaEaaaE
    aaaaaaaaaaaaaaaaaaaaaaaa.EE.
    .aaaaaaa..aaaaaa..aaaaa.....
    ....aa......aa......a.......""");
  static final Spr LODEBACK=Spr.of("""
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
    ...nhnhnh..nhnhn..nhnhnnhnhn..""");
  static final Spr SCATTER=Spr.of("""
    .......ssssssssss.
    ..ssssssKKKKKKKKS.
    lllsssbbssssssssss
    lll.ll.ttttt......
    ll...l............""");
  static final Spr MORTAR=Spr.of("""
    ......sssssssssss
    ..bbbssssssssssKS
    .bbYbbssssssssKKS
    lllbbbssssssssssS
    ll.ll..tt........
    l...l.............""");
  static final Spr FLAMER=Spr.of("""
    ....bbbbbbsss.....
    .sssbbbbbbsssssss.
    lsssKEKEKssssssssE
    ll.oooooooo....sY.
    l..oooooooo.......
    ....llll..........""");
  static final Spr CRYO=Spr.of("""
    ...ssss...........
    .ssCCCCssssss.....
    lssCiiCsswwwwwwCCC
    ll.CCCC..ssss.....
    l...ll............""");
  static final Spr ARC=Spr.of("""
    ....ss.C.C.C......
    ..sssssbCbCbCbss..
    llssGGssssssssssCC
    ll.sss.bbbbbb.ss..
    l..ll.............""");
  static final Spr DRILL=Spr.of("""
    ...ssss.......
    .bbssssbSs....
    lbbsKEsbsSss..
    lbbssssbSsSsss
    .bbssssbsSss..
    ..l.ll.bSs....""");
  static final Spr LANTERN=Spr.of("""
    ..ss..
    .s..s.
    bbbbbb
    sYWWYs
    sYWWYs
    sEYYEs
    bbbbbb""");
  static final Spr MUSH=Spr.of("""
    ...ggggg....
    .ggGggggGg..
    ggggggGggggg
    gGgggggggggg
    ..nGnGnGn...
    ....nnn.....
    ....nn......
    ....nn......
    ...nnn......
    ...nnnn.....""");
  static final Spr MUSH2=Spr.of("""
    ..ggg..
    gGgggGg
    ggggggg
    .nGnGn.
    ...n...
    ..nn...""");
}
