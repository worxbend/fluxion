public class Sheet {
  static Px p;static final int W=360,H=214;
  static void rect(int x,int y,int w,int h,int[] R,float b,boolean g){for(int j=0;j<h;j++)for(int i=0;i<w;i++){float v=b+(j==0?1.4f:j==h-1?-1.3f:0)+(i==0?.6f:i==w-1?-.9f:0)+(.5f-(float)j/h)*.8f;if(g)v+=(Px.vn((x+i)/6f,(y+j)*1.3f,7)-.5f)*2;p.set(x+i,y+j,Px.ramp(R,v));}}
  static void brick(int x,int y,int w,int h,int[] R){for(int j=0;j<h;j++)for(int i=0;i<w;i++){int row=j/5,o=(row&1)*4,bx=(i+o)/8;boolean m=j%5==4||(i+o)%8==7;float v=m?.8f:3+(Px.r(bx,row,3)-.5f)*1.4f+(j%5==0?.9f:0)+(i<1?.6f:i>w-3?-1:0)+(Px.r(x+i,y+j,2)-.5f)*.6f;p.set(x+i,y+j,Px.ramp(R,v));}}
  static void roof(int cx,int y,int hw,int h,int[] R){for(int j=0;j<h;j++){int k=hw*(j+2)/(h+1);for(int i=-k;i<=k;i++){float v=3.4f-(i/(float)hw)*1.2f+((j%4==0)?1:(j%4==3)?-1.3f:0)+(Px.r(i/3,j/4,5)-.5f)*1.2f;if(Math.abs(i)==k)v=5;p.set(cx+i,y+j,Px.ramp(R,v));}}for(int i=-hw-1;i<=hw+1;i++)p.set(cx+i,y+h,Pal.INK[0]);}
  static void window(int x,int y,int w,int h){for(int j=-1;j<=h;j++)for(int i=-1;i<=w;i++)p.set(x+i,y+j,Pal.INK[0]);for(int j=0;j<h;j++)for(int i=0;i<w;i++)if(i!=w/2)p.emit(x+i,y+j,Pal.EMBER[j<h/3?6:j<h*2/3?5:4],1);}
  static void hearth(int x,int g){ // central furnace hall
    brick(x+38,g-62,12,40,Pal.SLATE);rect(x+36,g-64,16,4,Pal.BRASS,3,false);
    for(int k=0;k<26;k++){double a=k*.3;int r=2+k/7;for(int j=-r;j<=r;j++)for(int i=-r;i<=r;i++)if(i*i+j*j<=r*r&&Px.r(i+k,j,4)>.35f)p.set(x+44+(int)(k*.55+Math.sin(a)*2)+i,g-68-k+j,Px.ramp(Pal.STEEL,2.4f-j*.4f-k*.03f));}
    brick(x,g-30,60,30,Pal.SLATE);roof(x+30,g-46,34,16,Pal.EMBER.clone());
    for(int j=-14;j<=0;j++)for(int i=-11;i<=11;i++){double d=Math.hypot(i,Math.min(0,j+4)*1.1);if(d<9){float v=6.6f-(float)d*.25f+j*.22f+(Px.fbm((x+i)/4f,(g+j)/5f,3)-.5f)*4;p.emit(x+30+i,g+j,Px.ramp(Pal.EMBER,Math.max(2,v)),1);}else if(d<11.5)p.set(x+30+i,g+j,Px.ramp(Pal.BRASS,3.4f-(i+j)*.09f));}
    window(x+6,g-20,7,8);window(x+47,g-20,7,8);rect(x-3,g-2,66,3,Pal.STEEL,3,false);}
  static void forge(int x,int g){for(int k=0;k<2;k++)rect(x+2+k*36,g-26,4,26,Pal.TIMBER,3,true);rect(x-2,g-31,48,5,Pal.TIMBER,3.4f,true);for(int j=0;j<7;j++)for(int i=-j;i<46+j-3;i++)p.set(x+i,g-38+j,Px.ramp(Pal.STEEL,3+(j%3==0?1:0)-(i&3)*.35f));
    rect(x+17,g-9,14,3,Pal.STEEL,4,false);rect(x+20,g-6,8,3,Pal.STEEL,2.4f,false);rect(x+18,g-3,12,3,Pal.STEEL,3,false);for(int i=0;i<10;i++)p.emit(x+19+i,g-10,Pal.EMBER[i<5?6:4],1);p.spr(Art.LANTERN,x+31,g-26);rect(x+7,g-8,7,8,Pal.LEATHER,3,true);}
  static void board(int x,int g){rect(x+2,g-26,3,26,Pal.TIMBER,3,true);rect(x+29,g-26,3,26,Pal.TIMBER,3,true);rect(x,g-25,34,18,Pal.TIMBER,2.6f,true);rect(x+3,g-22,8,10,Pal.BONE,3.4f,false);rect(x+13,g-21,8,11,Pal.BONE,3,false);rect(x+23,g-22,7,9,Pal.BONE,3.6f,false);for(int k=0;k<3;k++)for(int i=0;i<4;i++){p.set(x+5+i+k*10,g-18+k%2,Pal.LEATHER[2]);p.set(x+5+i+k*10,g-16+k%2,Pal.LEATHER[2]);}p.set(x+7,g-22,Pal.EMBER[4]);p.set(x+17,g-21,Pal.EMBER[4]);p.set(x+26,g-22,Pal.EMBER[4]);}
  static void boss(int X,int Y){ // Kiln Mother, 86x60
    int cx=X+42,cy=Y+27;
    for(int l=0;l<4;l++){int lx=cx-20+l*13;for(int k=0;k<17;k++){int x=lx+(k<7?-k/2:-3+(k-7)/3),y=cy+8+k;int t=k<7?4:3;for(int i=-t;i<=t;i++)p.set(x+i,y,Math.abs(i)==t?Pal.INK[0]:Px.ramp(Pal.CHITIN,3.2f-i*.4f-(k==9?2:0)));}for(int i=-3;i<4;i+=2)for(int j=0;j<3;j++)p.set(lx+i,cy+24+j,Pal.BONE[4-j]);}
    for(int y=-25;y<=16;y++)for(int x=-31;x<=31;x++){double d=Math.hypot(x/30.5,y>0?y/14.0:y/24.0);if(d>1)continue;int px=cx+x,py=cy+y;if(d>.958){p.set(px,py,Pal.INK[0]);continue;}
      double band=((x+y*y*.012+44)/12.0)%1;float v=(float)(4.3-(x*.018+y*.07)+(band<.1?-3:band<.2?1.2:0))+(Px.fbm(px/5f,py/5f,8)-.5f)*1.8f;if(y>7)p.set(px,py,Px.ramp(Pal.CHITIN,v+.6f));else p.set(px,py,Px.ramp(Pal.BASALT,v));
      float cr=Math.abs(Px.fbm(px/10f,py/10f,14)-.5f);if(y<7&&(band<.055||cr<.013f))p.emit(px,py,Pal.EMBER[cr<.006f||band<.03?5:4],1);}
    for(int k=0;k<5;k++){int vx=cx-16+k*9,vy=cy-(int)(22*Math.sqrt(1-Math.pow((vx-cx)/31.0,2)))-6;for(int j=0;j<9;j++)for(int i=-3;i<=3;i++){int w=2+j/5;if(Math.abs(i)<=w)p.set(vx+i,vy+j,Math.abs(i)==w?Pal.INK[0]:Px.ramp(Pal.BASALT,3.6f-i*.7f));}p.emit(vx-1,vy,Pal.EMBER[5],1);p.emit(vx,vy,Pal.EMBER[6],1);p.emit(vx+1,vy,Pal.EMBER[4],1);}
    for(int y=-13;y<=15;y++)for(int x=-17;x<=13;x++){double d=Math.hypot(x/16.0,y/14.0);if(d>1)continue;int px=cx-27+x,py=cy+5+y;double mo=Math.hypot((x+4)/9.0,(y-4)/6.5);if(mo<1){boolean tooth=(y<1&&((x+40)%4)<2&&mo>.62)||(y>7&&((x+41)%4)<2&&mo>.6);if(tooth)p.set(px,py,Pal.BONE[4]);else p.emit(px,py,Px.ramp(Pal.EMBER,(float)(6.8-mo*3.6)),1);}else p.set(px,py,d>.93?Pal.INK[0]:Px.ramp(Pal.CHITIN,(float)(4-(x+y*1.6)*.09+(Px.r(px,py,3)-.5)*.8)-(mo<1.2?1.8f:0)));}
    for(int[] e:new int[][]{{-35,-3},{-28,-6},{-21,-4}})for(int j=0;j<3;j++)for(int i=0;i<3;i++)p.emit(cx+e[0]+i,cy+e[1]+j,i==1&&j==1?0xffd0e4:0xff5fa8,1);
    for(int k=0;k<12;k++)for(int i=0;i<3;i++)p.set(cx-37-k/2+i+(k>6?(k-6):0),cy+17+k,Px.ramp(Pal.BONE,4-i-k*.12f));}
  static Spr legs(String l){return Spr.of("""
    .....bbbb..... ...bbbbbbbb... ..bbbbbbbbbb.. ..bbbbbbbbbbb. ..bbbKKKKKKKb. ..bbbKYWYEEKb. ..bbbKKKKKKKb. ...bbbbbbbbb.. ..ooooooooo... ss.oooooooo... sssccccccccc.. sEsccccccccc.. sEsccccccccc.. ssslllbBllll.. """+" "+l);}
  static void lab(String s,int x,int y){Font.draw(s,x,y,(a,b)->p.set(a,b,Pal.STEEL[4]));}
  public static void main(String[] z)throws Exception{
    p=new Px(W,H);for(int y=0;y<H;y++)for(int x=0;x<W;x++)p.set(x,y,Spr.mix(0x1c2432,0x141a26,(float)y/H));
    String[] L={".s.ccccccccc.. ...cccc.cccc.. ...lll...lll.. ...llll..llll.",".s.ccccccccc.. ..cccc...ccc.. .lll.....llll. .lll......lll.",".s.ccccccccc.. ...ccccccc.... ....llllll.... ....lll.llll..",".s.ccccccccc.. ....cccccc.... ...lll.lll.... ...llll.llll.."};
    lab("Prospector",5,3);for(int i=0;i<4;i++)p.spr(legs(L[i]),5+i*20,14);
    Object[][] e={{Art.SKITTER,90},{Art.TICK,107},{Art.GASBAG,123},{Art.BORER,144},{Art.SPITTER,166},{Art.RIMEBACK,190},{Art.MAGMAW,218},{Art.LODEBACK,252}};lab("Enemies",90,3);for(Object[] q:e){Spr x=(Spr)q[0];p.spr(x,(Integer)q[1],38-x.h);}
    lab("Weapons",292,3);Spr[] w={Art.GUN,Art.SCATTER,Art.MORTAR,Art.FLAMER,Art.CRYO,Art.ARC,Art.DRILL,Scene.BOMB};for(int i=0;i<8;i++)p.spr(w[i],292+(i%3)*23,14+(i/3)*11);
    p.spr(Scene.NUG,292,50);p.spr(Scene.EMB,304,49);p.spr(Scene.COB,316,50);p.spr(Scene.HEART,328,50);p.spr(Art.LANTERN,340,48);p.spr(Art.MUSH,292,64);p.spr(Art.MUSH2,310,69);
    lab("Mother Furnace",5,46);boss(5,64);
    lab("Hearth",128,46);hearth(124,142);lab("Forge",208,92);forge(206,142);lab("Contracts",275,92);board(276,142);
    for(int x=108;x<W-8;x++)for(int j=0;j<5;j++)p.set(x,143+j,Px.ramp(Pal.SLATE,j==0?5:Px.boulder(x,143+j,3,9,6)));
    int[][] R={Pal.INK,Pal.SLATE,Pal.BASALT,Pal.EMBER,Pal.BRASS,Pal.STEEL,Pal.LEATHER,Pal.CLOTH,Pal.CHITIN,Pal.FLESH,Pal.FUNGUS,Pal.WATER,Pal.BONE,Pal.TIMBER,Pal.SAND,Pal.MOSS};String[] n="Ink Slate Basalt Ember Brass Steel Leather Cloth Chitin Flesh Fungus Water Bone Timber Sand Moss".split(" ");
    for(int i=0;i<16;i++){int x=5+(i%4)*89,y=153+(i/4)*15;lab(n[i],x,y);for(int k=0;k<R[i].length;k++)for(int b=0;b<8;b++)for(int a=0;a<6;a++)p.set(x+37+k*6+a,y+b,R[i][k]);}
    int[] c=new int[W*H];for(int i=0;i<W*H;i++)for(int k=0;k<3;k++)c[i]=c[i]<<8|Math.round(Math.min(1,p.a[i*3+k])*255);Px.save(c,W,H,4,"sheet.png");}}
