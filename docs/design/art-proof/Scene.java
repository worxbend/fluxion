import java.util.*;
public class Scene {
  static final int W=480,H=270,N=W*H;
  static final byte AIR=0,STONE=1,LAVA=2,WATERM=3,SAND=4,GOLD=5,BAS=6,MOSS=7;
  static byte[] m=new byte[N]; static Px p=new Px(W,H); static float[] op=new float[N]; static float[] halo=new float[N*3];
  static byte at(int x,int y){x=Math.max(0,Math.min(W-1,x));y=Math.max(0,Math.min(H-1,y));return m[y*W+x];}
  static boolean solid(int x,int y){byte b=at(x,y);return b!=AIR&&b!=LAVA&&b!=WATERM;}
  static float el(float x,float y,float cx,float cy,float rx,float ry){float a=(x-cx)/rx,b=(y-cy)/ry;return 1-(float)Math.sqrt(a*a+b*b);}
  static float ss(float a,float b,float x){x=Math.max(0,Math.min(1,(x-a)/(b-a)));return x*x*(3-2*x);}
  static void add(int x,int y,int c,float s){if(x<0||y<0||x>=W||y>=H)return;int i=(y*W+x)*3;for(int k=0;k<3;k++)p.e[i+k]+=Px.ch(c,k)*s;}
  static void glow(float cx,float cy,float R,int c,float s){for(int y=(int)(cy-R);y<=cy+R;y++)for(int x=(int)(cx-R);x<=cx+R;x++){if(x<0||y<0||x>=W||y>=H)continue;float d=(float)Math.hypot(x-cx,y-cy)/R;if(d<1){float f=(1-d)*(1-d)*s;for(int k=0;k<3;k++)halo[(y*W+x)*3+k]+=Px.ch(c,k)*f;}}}
  static void shard(int bx,int by,double ang,int len,int wd,int[] R,float em){double c=Math.cos(ang),s=Math.sin(ang);
    for(int y=by-len-4;y<=by+len+4;y++)for(int x=bx-len-4;x<=bx+len+4;x++){double u=(x-bx)*c+(y-by)*s,v=-(x-bx)*s+(y-by)*c;if(u<-2||u>len)continue;double hw=u>len-wd*1.4?(len-u)/1.4:wd*(.72+.28*u/len);if(Math.abs(v)>hw)continue;
      int lv=v<-hw*.25?R.length-2:v<hw*.35?R.length-3:R.length-5;if(Math.abs(v+hw*.25)<.5)lv=R.length-1;if(u<3)lv-=1;p.emit(x,y,R[Math.max(1,lv)],em*(.45f+.55f*(float)(u/len)));}}
  static void rect(int x,int y,int w,int h,int[] R,float base,boolean grain){for(int j=0;j<h;j++)for(int i=0;i<w;i++){float v=base+(j==0?1.4f:j==h-1?-1.3f:0)+(i==0?.5f:i==w-1?-.8f:0);if(grain)v+=(Px.vn((x+i)/7f,(y+j)*1.3f,77)-.5f)*2.2f;p.set(x+i,y+j,Px.ramp(R,v));}}
  static void line(double x0,double y0,double x1,double y1,int c,float e){int n=(int)Math.ceil(Math.hypot(x1-x0,y1-y0));for(int i=0;i<=n;i++){int x=(int)Math.round(x0+(x1-x0)*i/n),y=(int)Math.round(y0+(y1-y0)*i/n);if(e>0)p.emit(x,y,c,e);else p.set(x,y,c);}}

  static void terrain(){
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){
      float n=(Px.fbm(x/26f,y/22f,3)-.5f)*.75f+(Px.fbm(x/8f,y/8f,8)-.5f)*.2f;
      float d=-1;
      d=Math.max(d,el(x,y,240,116,165,66)); d=Math.max(d,el(x,y,95,128,72,46)); d=Math.max(d,el(x,y,390,150,88,80));
      d=Math.max(d,el(x,y,258,30,34,70)*.9f); d=Math.max(d,el(x,y,180,196,62,42)); d=Math.max(d,el(x,y,20,90,60,26)*.8f); d=Math.max(d,el(x,y,470,96,50,28));
      boolean a=d+n>.06f;
      // authored ledges
      if(y>168+(Px.vn(x/9f,0,4)-.5f)*7&&x<136+(Px.vn(y/6f,2,4))*9)a=false;
      if(y>172+(Px.vn(x/11f,0,5)-.5f)*9&&x>236&&x<322+(y-172)*.35f)a=false;
      float bn=(Px.fbm(x/18f,y/14f,23)-.5f)*26; if(y>205&&x>330+bn+(y-205)*.35f&&y<250+(Px.vn(x/15f,1,5)-.5f)*16)a=true; if(y>252+(Px.vn(x/14f,1,5))*7||(y>205&&x>250&&x<=330+bn+(y-205)*.35f))a=false;
      if(x>404&&y>150+(Px.vn(x/10f,3,5)-.5f)*8&&y<176+(x-404)*.25f)a=false;
      if(!a)m[y*W+x]=(x+(Px.fbm(x/20f,y/20f,31)-.5f)*130+y*.45f>405)?BAS:STONE;
      if(!a){float g=Px.fbm(x/9f,y/7f,55)*.55f-.1f+Math.max(Math.max(el(x,y,352,72,34,20),el(x,y,84,206,40,17)),Math.max(el(x,y,268,208,24,16),el(x,y,22,58,24,14)));if(g>.42f)m[y*W+x]=GOLD;}
      if(a&&x>300&&y>222)m[y*W+x]=LAVA;
      if(a&&x>120&&x<250&&y>205)m[y*W+x]=WATERM;
    }
    // sand pile falling from a ceiling pocket
    for(int x=268;x<322;x++){int f=0;for(int y=130;y<H;y++)if(solid(x,y)){f=y;break;}int ht=(int)(15-Math.abs(x-296)*.62f+Px.r(x,0,2)*1.4f);for(int k=1;k<=ht;k++)if(at(x,f-k)==AIR)m[(f-k)*W+x]=SAND;}
    // moss film on cold ledges
    byte[] c=m.clone();for(int y=1;y<H;y++)for(int x=0;x<W;x++){if(c[y*W+x]!=STONE)continue;for(int k=1;k<=4;k++)if(y-k>=0&&c[(y-k)*W+x]==AIR&&Px.vn(x/11f,y/20f,61)>.42f+k*.07f){m[y*W+x]=MOSS;break;}}
  }
  static void paintBack(){
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){
      float warm=ss(270,470,x+y*.35f-20);
      // far mist gradient + two silhouette layers seen through holes in the back wall
      int fog=Spr.mix(Spr.mix(0x25465c,0x0e1c2c,ss(20,200,y)),0x5a1c1c,warm);
      float l1=Px.fbm(x/20f+4,y/90f,91),l2=Px.fbm(x/13f+40,y/70f,95);
      int col=fog; if(l1>.52f)col=Spr.mix(fog,0x0b111c,.5f); if(l2>.56f)col=Spr.mix(fog,0x090c15,.78f);
      float hole=el(x,y,250,104,150,62)+(Px.fbm(x/17f,y/15f,71)-.5f)*1.0f;
      if(hole>.14f){p.set(x,y,col);int i=(y*W+x)*3;for(int k=0;k<3;k++)p.e[i+k]=Px.ch(col,k)*.62f;}
      else{float v=Px.boulder(x+300,y+90,17,17,12)*.5f; if(hole>.09f)v+=.9f;
        int c=Spr.mix(Px.ramp(Pal.SLATE,v),Px.ramp(Pal.BASALT,v),warm);p.set(x,y,Spr.mix(c,Spr.mix(0x080b16,0x120810,warm),.56f));}
    }
  }
  static void paintTerrain(){
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){byte b=m[y*W+x];if(b==AIR)continue;
      int up=0;while(up<14&&at(x,y-up-1)==b)up++; boolean airUp=!solid(x,y-1)&&at(x,y-1)!=b,airDn=!solid(x,y+1),airL=!solid(x-1,y),airR=!solid(x+1,y);
      int dp=9;for(int q=1;q<9;q++)if(at(x,y-q)==AIR||at(x,y+q)==AIR||at(x-q,y)==AIR||at(x+q,y)==AIR){dp=q;break;} float rim=1.25f-dp*.22f;
      float edge=rim+(airUp?1.9f:0)+(airL?.7f:0)-(airDn?.9f:0)-(airR?.5f:0);
      switch(b){
        case STONE->{float v=Px.boulder(x,y,1,15,10)+edge*(Px.r(x/3,y,3)>.2f?1:.3f);p.set(x,y,Px.ramp(Pal.SLATE,v));}
        case BAS->{float v=Px.boulder(x,y,5,9,17)+edge;p.set(x,y,Px.ramp(Pal.BASALT,v));
          float cr=Math.abs(Px.fbm(x/15f,y/15f,44)-.5f);if(cr<.011f&&y>150&&Px.vn(x/20f,y/20f,46)>.45f)p.emit(x,y,Pal.EMBER[cr<.005f?5:3],.8f);}
        case GOLD->{float v=Px.boulder(x,y,1,15,10)+edge;int gx=Math.floorDiv(x,6),gy=Math.floorDiv(y,5);float best=9,bx=0,by=0,id=0;
          for(int a=-1;a<=1;a++)for(int c=-1;c<=1;c++){int X=gx+a,Y=gy+c;float cx=X*6+1.5f+Px.r(X,Y,21)*3,cy=Y*5+1.2f+Px.r(X,Y,22)*2.6f,rad=1.2f+Px.r(X,Y,23)*2.3f;if(Px.r(X,Y,24)<.25f)continue;float d=(float)Math.hypot((x-cx)/1.25f,y-cy)-rad;if(d<best){best=d;bx=(x-cx)/rad;by=(y-cy)/rad;id=Px.r(X,Y,25);}}
          if(best<0){float g=3.1f-(bx*.7f+by*1.5f)+(id-.5f)*.8f;p.set(x,y,Px.ramp(Pal.BRASS,Math.max(1,g)));if(id>.72f&&bx<-.1f&&by<-.3f&&best<-.8f&&Px.r(x,y,14)>.5f)p.emit(x,y,Pal.BRASS[6],.9f);}
          else p.set(x,y,Px.ramp(Pal.SLATE,best<1?.6f:v-.6f));}
        case SAND->p.set(x,y,Px.ramp(Pal.SAND,2.3f+Px.r(x,y,6)*1.7f+(airUp?1:0)-up*.06f));
        case MOSS->p.set(x,y,Px.ramp(Pal.MOSS,2f+Px.r(x,y,7)*1.8f+(airUp?1.4f:0)));
        case LAVA->{int d=0;while(d<40&&at(x,y-d-1)==LAVA)d++;float v=4.7f-d*.075f+(Px.fbm(x/11f,y/3.2f,66)-.5f)*5.5f;if(d==0)v=6;else if(d<3)v=Math.max(v,5f);p.emit(x,y,Px.ramp(Pal.EMBER,Math.max(2,v)),d==0?1.2f:.95f);}
        case WATERM->{int d=0;while(d<40&&at(x,y-d-1)==WATERM)d++;float v=3.6f-d*.10f+(Px.fbm(x/12f,y/2.2f,67)-.5f)*2.4f;if(d==0)v=5.5f;else if(d==1)v=4.4f;int c=Px.ramp(Pal.WATER,v);p.set(x,y,c);int i=(y*W+x)*3;for(int k=0;k<3;k++)p.e[i+k]=Px.ch(c,k)*.10f;}
      }}
  }
  static int floor(int x,int y){while(y<H&&!solid(x,y))y++;return y;}
  static void props(){
    // timber gallery: posts, beam, planks, chain lantern
    int gy=floor(270,140);
    // hanging vines
    for(int[] v:new int[][]{{52,30},{60,18},{118,26},{126,14},{170,34},{176,20},{205,16}}){int y=60;while(y<150&&solid(v[0],y))y++;while(y>1&&!solid(v[0],y-1))y--;for(int k=0;k<v[1];k++){int x=v[0]+(int)Math.round(Math.sin(k*.22+v[0])*1.4);p.set(x,y+k,Px.ramp(Pal.MOSS,3.4f-k*.04f));if(k%4==1)p.set(x+(k%8==1?1:-1),y+k,Pal.MOSS[4]);}p.emit(v[0]+(int)Math.round(Math.sin(v[1]*.22+v[0])*1.4),y+v[1],Pal.FUNGUS[5],.9f);}
    // waygate
    int cx=66,cy=139;for(int y=-34;y<=34;y++)for(int x=-34;x<=34;x++){double d=Math.hypot(x,y),a=Math.atan2(y,x);int X=cx+x,Y=cy+y;if(d<19.5){double sw=Math.sin(a*3+d*.55)+Math.sin(a*2+d*.31)*.4+(Px.r(X,Y,4)-.5)*.5;float v=(float)(3.3+sw*1.5-Math.pow(1-d/19.5,1.3)*3.4+(d>17?1.2:0));p.emit(X,Y,Px.ramp(Pal.FUNGUS,Math.max(1.2f,v)),.6f+.35f*(float)(d/19.5));}
      else if(d<28.5){double seg=((a/Math.PI*6)%1+1)%1;float v=(float)(3.2-(x+y)/26.0*1.5+(d>27?1:0)-(d<21?1.2:0)+(Px.r(X,Y,9)-.5)*.9);boolean joint=seg<.06||seg>.94;if(joint)v=.6f;p.set(X,Y,Px.ramp(Pal.SLATE,v+.4f));if(d>=20&&d<21)p.emit(X,Y,Pal.FUNGUS[5],.8f);
        if(!joint&&Math.abs(d-24.7)<2.4&&Math.abs(seg-.5)<.13){boolean g=Math.abs(d-24.7)<.9||Math.abs(seg-.5)<.04;if(g)p.emit(X,Y,Pal.EMBER[5],.9f);}}
      else if(d<29.6)p.set(X,Y,Pal.INK[0]);}
    for(int k=0;k<4;k++){double a=Math.PI/2*k+Math.PI/4;int X=cx+(int)Math.round(Math.cos(a)*27),Y=cy+(int)Math.round(Math.sin(a)*27);for(int y=-4;y<=4;y++)for(int x=-4;x<=4;x++)if(Math.abs(x)+Math.abs(y)<=5)p.set(X+x,Y+y,Math.abs(x)+Math.abs(y)==5?Pal.INK[0]:Px.ramp(Pal.BRASS,3.4f-(x+y)*.4f));}
    rect(cx-32,163,64,4,Pal.BRASS,2.6f,false);rect(cx-36,167,72,6,Pal.SLATE,3.2f,true);for(int i=0;i<8;i++)p.set(cx-30+i*8,165,Pal.BRASS[1]);
    // timber posts and beam right of gate
    for(int[] b:new int[][]{{112,96,5},{250,0,0}}){if(b[2]==0)continue;int f=floor(b[0],120);int t=f;while(t>2&&!solid(b[0],t-1))t--;rect(b[0],t,b[2],f-t,Pal.TIMBER,2.8f,true);rect(b[0]-14,t+3,34,5,Pal.TIMBER,3.1f,true);for(int k=0;k<11;k++)for(int q=0;q<3;q++){p.set(b[0]-1-k+q,t+19-k,Px.ramp(Pal.TIMBER,3.4f-q));p.set(b[0]+5+k-q,t+19-k,Px.ramp(Pal.TIMBER,2.2f+q*.5f));}rect(b[0]-1,f-3,7,3,Pal.STEEL,2.4f,false);
      for(int k=0;k<9;k++)if(k%3!=2)p.set(b[0]+17,t+8+k,Pal.STEEL[3]);p.spr(Art.LANTERN,b[0]+13,t+16);LX=b[0]+17;LY=t+21;}
    // rope bridge across the pool
    for(int x=128;x<=246;x++){double t=(x-128)/118.0;int y=(int)Math.round(169+Math.sin(t*Math.PI)*10+t*3);boolean gap=x>196&&x<206;if(!gap){if(x%6<5){p.set(x,y,Px.ramp(Pal.TIMBER,3.8f+Px.r(x/6,1,2)));p.set(x,y+1,Px.ramp(Pal.TIMBER,2.4f+Px.r(x/6,1,2)));p.set(x,y+2,Pal.TIMBER[1]);}else p.set(x,y+1,Pal.TIMBER[1]);}
      int ry=y-11+(int)Math.round(Math.sin(t*Math.PI)*3);if(!(x>199&&x<203))p.set(x,ry,Pal.TIMBER[4]);if(x%18==2&&!gap)for(int k=ry+1;k<y;k++)p.set(x,k,Pal.TIMBER[3]);}
    // waterfall from the left shelf
    for(int k=0;k<9;k++){int x0=146+k;int y=70;while(y>2&&!solid(x0,y-1))y--;for(;y<206;y++){int x=x0+(int)Math.round((Px.fbm(y/14f,k,33)-.5f)*3);float v=3+Px.vn(k*.8f,y/16f,34)*2.6f-(k==0||k==8?1.2f:0);if((k==0||k==8)&&Px.r(k,y/5,3)>.5f)continue;p.set(x,y,Px.ramp(Pal.WATER,v));int i=(y*W+x)*3;for(int q=0;q<3;q++)p.e[i+q]=p.a[i+q]*.12f;}}
    for(int k=0;k<70;k++){int x=150+(int)((Px.r(k,1,81)-.5f)*34),y=205-(int)(Px.r(k,2,81)*Px.r(k,3,81)*13);p.set(x,y,Pal.WATER[Px.r(k,4,8)>.5f?6:5]);add(x,y,Pal.WATER[4],.15f);}
    // crystals
    for(double[] s:new double[][]{{352,217,-1.9,22,4},{346,220,-2.35,14,3},{358,219,-1.45,17,3},{363,221,-1.0,11,2.4},{341,222,-2.7,9,2}}){}
    int cxs=446,cys=floor(446,120)+2;double[][] q={{-6,0,-2.25,17,3},{8,0,-.9,15,3},{0,0,-1.65,29,5},{-10,1,-2.7,10,2.3},{13,1,-.5,9,2}};for(double[] s:q)shard((int)(cxs+s[0]),(int)(cys+s[1]),s[2],(int)s[3],(int)s[4],Pal.EMBER,.85f);
    int tx=196,ty=40;ty=70;while(ty>2&&!solid(tx,ty-1))ty--;for(double[] s:new double[][]{{-5,-1,2.0,13,3},{6,-1,1.1,12,2},{0,-1,1.65,20,4}})shard((int)(tx+s[0]),(int)(ty+s[1]),s[2],(int)s[3],(int)s[4],Pal.WATER,.8f);CX=tx;CY=ty+8;
    for(int[] a:new int[][]{{14,1},{30,0},{100,0},{128,1},{330,1}}){int f=floor(a[0]+3,100);Spr s=a[1]==1?Art.MUSH2:Art.MUSH;p.spr(s,a[0]-s.w/2+3,f-s.h+2);glow(a[0]+3,f-s.h+3,20,Pal.FUNGUS[4],.28f);}
  }
  static int LX,LY,CX,CY;
  static final int PX=214,PY=116; static final double AIM=.17;
  static void actors(){
    // jet
    Random R=new Random(4);for(int j=0;j<2;j++)for(int k=0;k<17;k++){int hw=k<4?1:k<10?2-(k&1):1;for(int x=-hw;x<=hw;x++){if(k>9&&R.nextFloat()<(k-9)/8f)continue;p.emit(PX-8+j*3+x-(k/4),PY+11+k,Pal.EMBER[Math.max(3,7-(k+2)/4-Math.abs(x))],1f);}}
    for(int k=0;k<46;k++){double a=1.75+(R.nextDouble()-.5)*.9,d=12+R.nextDouble()*42;int x=(int)(PX-8+Math.cos(a)*d),y=(int)(PY+12+Math.sin(a)*d);if(solid(x,y))continue;p.emit(x,y,Pal.EMBER[5-(int)(d/19)],1.0f-(float)d/90);}
    // scarf tail
    double sx=PX-4,sy=PY-1;for(int k=0;k<17;k++){sx-=1;sy+=Math.sin(k*.55)*.75+.12;for(int t=0;t<3-(k/8);t++)p.set((int)sx,(int)sy+t,Pal.EMBER[t==0?4:t==1?3:2]);}
    p.spr(Art.PLAYER,PX-8,PY-10);p.rot(Art.GUN,5,3,PX+2,PY+3,AIM);
    p.set(PX+1,PY+4,Pal.LEATHER[4]);p.set(PX+2,PY+4,Pal.LEATHER[5]);p.set(PX+6,PY+4,Pal.LEATHER[5]);
    // muzzle and tracers
    double mx=PX+2+Math.cos(AIM)*16,my=PY+2+Math.sin(AIM)*16;
    for(int k=0;k<9;k++){double a=AIM+(k-4)*.33;int L=k==4?13:5+(k*5%4);line(mx,my,mx+Math.cos(a)*L,my+Math.sin(a)*L,Pal.EMBER[k==4?7:5],1.2f);}
    for(int y=-3;y<=3;y++)for(int x=-3;x<=3;x++)if(x*x+y*y<=8)p.emit((int)mx+x,(int)my+y,Pal.EMBER[7],1.3f);
    for(int d:new int[]{30,58,83}){double x=mx+Math.cos(AIM)*d,y=my+Math.sin(AIM)*d;line(x-9*Math.cos(AIM),y-9*Math.sin(AIM),x,y,Pal.EMBER[4],1.1f);line(x,y,x+7*Math.cos(AIM),y+7*Math.sin(AIM),Pal.EMBER[7],1.3f);glow((float)x,(float)y,15,Pal.EMBER[4],.35f);}
    // enemies
    int hx=(int)(mx+Math.cos(AIM)*104),hy=(int)(my+Math.sin(AIM)*104);
    p.spr(Art.SPITTER,hx-1,hy-8);
    for(int k=0;k<26;k++){double a=Math.PI+(R.nextDouble()-.5)*2.6,d=2+R.nextDouble()*15;line(hx+Math.cos(a)*d*.7,hy+Math.sin(a)*d*.7,hx+Math.cos(a)*d,hy+Math.sin(a)*d,Pal.EMBER[4+R.nextInt(4)],1.1f);}
    for(int k=0;k<14;k++){int x=hx+4+R.nextInt(18),y=hy+R.nextInt(22);p.set(x,y,Pal.FLESH[2+R.nextInt(3)]);}
    glow(hx,hy,30,Pal.EMBER[5],.55f);
    p.spr(Art.GASBAG,302,84);p.spr(Art.GASBAG,352,96);
    for(int x:new int[]{318,304,287,268,254}){int f=floor(x+6,120);Spr e=x==287?Art.TICK:Art.SKITTER;p.spr(e,x,f-e.h+2);if(e==Art.TICK)glow(x+6,f-6,22,Pal.EMBER[4],.5f);}
    int f=floor(418,120);p.spr(Art.LODEBACK,401,floor(410,120)-Art.LODEBACK.h+2);
    // loot nuggets magnetised to the player
    for(int k=0;k<11;k++){double t=k/11.0;int x=(int)(PX+6+t*58+R.nextInt(5)),y=(int)(PY+10+t*t*46+R.nextInt(6));p.set(x,y,Pal.BRASS[5]);p.set(x+1,y,Pal.BRASS[4]);p.set(x,y+1,Pal.BRASS[3]);p.set(x+1,y+1,Pal.BRASS[2]);if(k%3==0)p.emit(x,y,Pal.BRASS[6],1);}
    // sand trickle
    for(int k=0;k<120;k++){int x=294+(int)(R.nextGaussian()*1.3),y=60+R.nextInt(110);if(!solid(x,y)&&y>62)p.set(x,y,Pal.SAND[3+R.nextInt(3)]);}
    // lava embers rising, bubbles
    for(int k=0;k<120;k++){double h=R.nextDouble()*R.nextDouble()*130;int x=(int)(312+R.nextInt(156)+Math.sin(h*.08+k)*7),y=(int)(220-h);if(solid(x,y)||y<20)continue;p.emit(x,y,Pal.EMBER[h<18?5:h<60?4:3],1.0f-(float)h/170);}
  }
  static float[] light(){
    int q=4,w=W/q,h=H/q+1;float[] L=new float[w*h*3],T=new float[w*h];
    for(int y=0;y<h;y++)for(int x=0;x<w;x++){int s=0;for(int j=0;j<q;j++)for(int i=0;i<q;i++){int X=x*q+i,Y=Math.min(H-1,y*q+j);if(solid(X,Y))s++;byte b=at(X,Y);int o=(Y*W+X)*3;boolean bg=b==AIR&&p.e[o]<.45f;if(!bg)for(int k=0;k<3;k++)L[(y*w+x)*3+k]=Math.max(L[(y*w+x)*3+k],p.e[o+k]*.95f);}T[y*w+x]=.945f+(.70f-.945f)*s/16f;}
    src(L,w,LX,LY,Pal.EMBER[5],1.25f);src(L,w,CX,CY,Pal.WATER[5],.8f);
    for(int it=0;it<5;it++)for(int dir=0;dir<2;dir++)for(int a=0;a<w*h;a++){int i=dir==0?a:w*h-1-a,x=i%w,y=i/w;float t=T[i],td=(float)Math.pow(t,1.414);
      for(int j=-1;j<=1;j++)for(int u=-1;u<=1;u++){int X=x+u,Y=y+j;if((u|j)==0||X<0||Y<0||X>=w||Y>=h)continue;float f=(u==0||j==0)?t:td;for(int k=0;k<3;k++){float v=L[(Y*w+X)*3+k]*f;if(v>L[i*3+k])L[i*3+k]=v;}}}
    float[] o=new float[N*3];for(int y=0;y<H;y++)for(int x=0;x<W;x++){float fx=(x+.5f)/q-.5f,fy=(y+.5f)/q-.5f;int X=(int)Math.floor(fx),Y=(int)Math.floor(fy);float u=fx-X,v=fy-Y;for(int k=0;k<3;k++)o[(y*W+x)*3+k]=(g(L,w,h,X,Y,k)*(1-u)+g(L,w,h,X+1,Y,k)*u)*(1-v)+(g(L,w,h,X,Y+1,k)*(1-u)+g(L,w,h,X+1,Y+1,k)*u)*v;}
    return blur(o,3);
  }
  static void src(float[] L,int w,int x,int y,int c,float s){for(int k=0;k<3;k++)L[(y/4*w+x/4)*3+k]=Px.ch(c,k)*s;}
  static float g(float[] L,int w,int h,int x,int y,int k){x=Math.max(0,Math.min(w-1,x));y=Math.max(0,Math.min(h-1,y));return L[(y*w+x)*3+k];}
  static float[] blur(float[] s,int r){float[] a=s;for(int pass=0;pass<2;pass++){int dx=pass==0?1:0,dy=1-dx;float[] o=new float[N*3];for(int y=0;y<H;y++)for(int x=0;x<W;x++){float t=0;for(int k=-r;k<=r;k++){float g=(float)Math.exp(-k*k*2.2/(r*r));t+=g;int X=Math.max(0,Math.min(W-1,x+k*dx)),Y=Math.max(0,Math.min(H-1,y+k*dy));for(int c=0;c<3;c++)o[(y*W+x)*3+c]+=a[(Y*W+X)*3+c]*g;}for(int c=0;c<3;c++)o[(y*W+x)*3+c]/=t;}a=o;}return a;}
  static float[] lamp(){ // head lamp: soft-edged, ray-marched against solids
    float[] o=new float[N];int sx=PX+6,sy=PY-5;for(int y=0;y<H;y++)for(int x=0;x<W;x++){double dx=x-sx,dy=y-sy,d=Math.hypot(dx,dy);double da=Math.abs(Math.atan2(dy,dx)-AIM);float cone=1-ss(.30f,.62f,(float)da);float near=(float)Math.exp(-d/38)*.42f;float I=near+cone*(float)Math.exp(-d/170)*1.15f;if(I<.02f)continue;float t=1;int n=(int)(d/1.5);for(int k=1;k<n&&t>.03f;k++){int X=(int)(sx+dx*k/n),Y=(int)(sy+dy*k/n);if(solid(X,Y))t*=.80f;}o[y*W+x]=I*t;}return o;}
  static final int[][] BAYER={{0,8,2,10},{12,4,14,6},{3,11,1,9},{15,7,13,5}};
  static int[] compose(){
    float[] L=light(),lm=lamp();float[] amb={.16f,.20f,.29f},lc={1.0f,.90f,.70f};float[] c=new float[N*3],hot=new float[N*3];
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=(y*W+x)*3;
      float skyl=0; if(x>200&&x<330){float cx=262+(y)*-.16f;skyl=Math.max(0,1-Math.abs(x-cx)/(20+y*.13f))*(1-ss(30,185,y))*.55f;}
      float dith=(BAYER[y&3][x&3]/16f-.47f)*.035f;
      for(int k=0;k<3;k++){float cold=new float[]{.55f,.8f,1f}[k];float l=amb[k]+Math.min(1.2f,L[i+k]*1.8f)+lm[y*W+x]*lc[k]+halo[i+k]*1.1f+skyl*cold+dith; if(l>.95f)l=.95f+(l-.95f)*.22f;
        float un=1-Math.min(1,Math.max(p.e[i],Math.max(p.e[i+1],p.e[i+2]))*1.1f); c[i+k]=p.a[i+k]*l*un+p.e[i+k]*.92f+skyl*cold*.10f+halo[i+k]*.07f*un; hot[i+k]=Math.max(0,p.e[i+k]-.35f)*1.1f;}}
    float[] b1=blur(hot,5),b2=blur(hot,18);int[] o=new int[N];
    for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=(y*W+x)*3;float vx=(x-240)/240f,vy=(y-135)/135f,vg=1-.42f*(float)Math.pow(vx*vx*.6+vy*vy*.5,1.3);int r=0;float grain=(Px.r(x,y,99)-.5f)*.022f;
      for(int k=0;k<3;k++){float v=(c[i+k]+b1[i+k]*.22f+b2[i+k]*.50f)*vg;v=v<.75f?v:.75f+.25f*(1-(float)Math.exp(-(v-.75f)/.25f));v+=grain*(1-v)+(k==2?.012f:k==0?.004f:.003f);r=r<<8|Math.max(0,Math.min(255,Math.round(v*255)));}o[y*W+x]=r;}
    return o;
  }
  // ---- UI, drawn after post at full brightness
  static int[] O;
  static void u(int x,int y,int c){if(x>=0&&y>=0&&x<W&&y<H)O[y*W+x]=c;}
  static void text(String s,int x,int y,int c){Font.draw(s,x+1,y+1,(a,b)->u(a,b,Pal.INK[0]));Font.draw(s,x,y,(a,b)->u(a,b,c));}
  static void panel(int x,int y,int w,int h){for(int j=0;j<h;j++)for(int i=0;i<w;i++){boolean cr=(i==0||i==w-1)&&(j==0||j==h-1);if(cr)continue;boolean e=i==0||j==0||i==w-1||j==h-1;int k=(y+j)*W+x+i;if(e)O[k]=Pal.INK[0];else if(j==1)O[k]=Pal.BRASS[3];else if(i==1||i==w-2||j==h-2)O[k]=Pal.BRASS[1];else O[k]=Spr.mix(O[k],Pal.INK[1],.84f);}
    for(int[] q:new int[][]{{1,1},{w-2,1},{1,h-2},{w-2,h-2}})u(x+q[0],y+q[1],Pal.BRASS[5]);}
  static void bar(int x,int y,int w,int h,float f,int[] R,int hi){for(int j=-1;j<=h;j++)for(int i=-1;i<=w;i++)u(x+i,y+j,Pal.INK[0]);for(int j=0;j<h;j++)for(int i=0;i<w;i++)u(x+i,y+j,i<f*w?R[Math.max(0,j==0?hi:j==h-1?hi-2:hi-1)]:Pal.INK[2]);u(x+(int)(f*w)-1,y,0xffffff);}
  static void uspr(Spr s,int x,int y){for(int j=0;j<s.h;j++)for(int i=0;i<s.w;i++)if(s.on[j*s.w+i])u(x+i,y+j,s.rgb[j*s.w+i]);}
  static final Spr HEART=Spr.of(".RR.RR. RNRRRRR RRRRRRR .RRRRR. ..RRR.. ...R..."),FLAME=Spr.of("...Y... ..EY... ..EYE.. .EYYE.. .EYWYE. .EYWYE. ..EYE.."),NUG=Spr.of("..bbb.. .bbbbb. bbbbbbb bbbbbbb .bbbbb."),EMB=Spr.of("...E... ..EYE.. .EYFYE. .EYFEE. .EYEEE. ..EEE.."),COB=Spr.of("...C... ..CCw.. .CCwww. .CwCww. ..www.."),
    PICK=Spr.of("..ssssss.... .ss..lss.... .....l.ss... ....ll..ss.. ...ll....s.. ..ll........ .ll......... ll.........."),BOMB=Spr.of(".....Y.. ....l... ..ssss.. .ssssss. .sSssss. .ssssss. ..ssss..");
  static final int[] HP=Pal.r("2a0a12 5a1220 7a1626 a8202c d63a36 ff7a5c");
  static void hud(){
    // xp sliver
    for(int x=0;x<W;x++){u(x,0,x<W*.63f?Pal.EMBER[5]:Pal.INK[2]);u(x,1,x<W*.63f?Pal.EMBER[3]:Pal.INK[1]);u(x,2,Pal.INK[0]);}
    uspr(HEART,5,7);bar(17,9,74,5,.72f,HP,5);text("72",95,8,Pal.BONE[5]);
    uspr(FLAME,5,17);bar(17,20,58,4,.55f,Pal.EMBER,5);
    text("Lv 7",5,29,Pal.EMBER[5]);
    // objective
    int w=146,x=W-w-5;panel(x,6,w,33);text("Ore Quota: Ember",x+7,11,Pal.BONE[5]);String s="34/50";text(s,x+w-7-Font.width(s),11,Pal.EMBER[5]);bar(x+8,22,w-16,3,34/50f,Pal.EMBER,5);text("Surge in 0:42",x+7,28,Pal.FLESH[5]);String dd="4412 m";text(dd,x+w-7-Font.width(dd),28,Pal.WATER[5]);
    // tool slots
    for(int i=0;i<4;i++){int X=5+i*27,Y=H-29;panel(X,Y,25,24);if(i==0)for(int j=0;j<24;j++)for(int k=0;k<25;k++)if(((k==0||k==24)&&j>0&&j<23)||((j==0||j==23)&&k>0&&k<24))u(X+k,Y+j,Pal.EMBER[5]);
      if(i==0)uspr(Art.GUN,X+3,Y+9);if(i==1)uspr(Art.MORTAR,X+3,Y+9);if(i==2)uspr(Art.DRILL,X+5,Y+9);if(i==3)uspr(BOMB,X+7,Y+8);text(new String[]{"1","2","RMB","F"}[i],X+3,Y+3,i==0?Pal.EMBER[6]:Pal.BONE[3]);if(i==3)text("3",X+18,Y+14,Pal.BONE[5]);}
    // carried loot
    int X=W-141,Y=H-20;panel(X,Y,136,15);Spr[] ic={NUG,EMB,COB};String[] v={"58","34","9"};int xx=X+5;for(int i=0;i<3;i++){uspr(ic[i],xx,Y+4);text(v[i],xx+11,Y+4,Pal.BONE[5]);xx+=11+Font.width(v[i])+6;}String cap="135/180";text(cap,X+130-Font.width(cap),Y+4,Pal.BRASS[4]);
    // reticle
    int rx=PX+134,ry=PY+22-20;rx=332;ry=133;for(int k=4;k<8;k++){u(rx+k,ry,Pal.EMBER[7]);u(rx-k,ry,Pal.EMBER[7]);u(rx,ry+k,Pal.EMBER[7]);u(rx,ry-k,Pal.EMBER[7]);}u(rx,ry,Pal.EMBER[7]);
    text("18",322,104,Pal.EMBER[6]);
  }
  public static void main(String[] z)throws Exception{
    terrain();paintBack();paintTerrain();props();actors();
    glow(66,139,66,Pal.FUNGUS[4],.45f);glow(LX,LY,58,Pal.EMBER[5],.55f);glow(PX+22,PY+5,55,Pal.EMBER[5],.5f);glow(PX-8,PY+18,34,Pal.EMBER[4],.5f);glow(CX,CY,46,Pal.WATER[4],.5f);glow(446,130,50,Pal.EMBER[4],.4f);
    O=compose();if(z.length==0||!z[0].equals("nohud"))hud();Px.save(O,W,H,1,"scene1.png");Px.save(O,W,H,3,"scene3.png");
  }
}
