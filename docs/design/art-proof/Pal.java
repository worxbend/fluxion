import java.util.*;
final class Pal {
  static int[] r(String s){return Arrays.stream(s.split(" ")).mapToInt(h->Integer.parseInt(h,16)).toArray();}
  static final int[] INK=r("07070c 0d0e16 151824 20243a");
  static final int[] SLATE=r("10141f 1a2230 273345 3a4a5e 566a7c 7f94a0 b4c4c6");
  static final int[] BASALT=r("0f0b10 1b1319 2b1d24 402b30 5d3f3f 846055 b08d78");
  static final int[] EMBER=r("2a0a12 5a1414 9c2a14 d9480f f97a1c ffb340 ffe28a fff8dc");
  static final int[] BRASS=r("24140f 4a2a16 7a4a1e b0762a dba545 f6d57c fff3c0");
  static final int[] STEEL=r("12151d 232a36 3b4654 5b6a78 8798a2 b9c8cc e8f0ee");
  static final int[] LEATHER=r("160d0e 2c1a18 4a2c22 6e4530 966647 bf9168");
  static final int[] CLOTH=r("0e1220 1a2338 2a3a56 3f5678 5f7e9c 8fb0c0");
  static final int[] CHITIN=r("0d0a14 1c1428 31203f 4c3158 6f4a74 9d7396 cfa9bd");
  static final int[] FLESH=r("1d0a18 40122a 701f3a a83a4a d8675c f5a583");
  static final int[] FUNGUS=r("06161c 0b2d33 11504f 1c7f70 3dba92 8df0b4 e2ffd8");
  static final int[] WATER=r("081426 0e2744 164468 23698c 3f97ae 86cfd0 d8f6ec");
  static final int[] BONE=r("2a2430 544a52 877a78 b8aa9a ded4bc fbf6e2");
  static final int[] TIMBER=r("120c0e 25181a 402a22 61412c 87603c b08a58");
  static final int[] SAND=r("2b1d1c 4d3427 79543a a87c50 cfa56c eccf98");
  static final int[] ICE=r("131a33 23345c 3d5c8c 6690b8 98c4d8 cfeaf0 f7ffff");
  static final int[] LOAM=r("120b0d 24151a 3c2422 57362a 775036 9c7048");
  static final int[] OCHRE=r("1a1110 33201a 573722 80552e ac7c42 d6ab66");
  static final int[] BLAST=r("22081c 4a0f36 86195a c93480 ff6aa0 ffc0d0");
  static final int[] ACID=r("10200c 24440f 4a7a12 86b81a c8ea3c f4ffa0");
  static final int[] MOSS=r("0d1613 182b20 2a482c 47703a 75a04c b4cf74");
}
