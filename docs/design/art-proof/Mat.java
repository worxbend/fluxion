/** Reference material painter: colour depends only on material, world x,y and neighbours' edge value. */
final class Mat {
  static float n(int x,int y,float a,float b,int s){return Px.fbm(x/a,y/b,s)-.5f;} static float g(int x,int y,int s){return Px.r(x,y,s)-.5f;}
  static final int[] RIME=Pal.r("0a1430 14305c 1f6f9c 48c4e0 a8f4f4 ffffff ffffff"),QUENCH=Pal.r("1a0c10 3a1418 5a1f1c 7c2f24 6e5a58 9a8480");
  static int em; // 0..100 emissive after a call
  static int col(String m,int x,int y,float e,int depth){em=0;switch(m){
    case "loam":{float v=2.6f+n(x,y,6,4,1)*3+g(x,y,2)*1.1f+e;if(Px.r(x/2,y/2,3)>.965f)return Px.ramp(Pal.SLATE,3+e);if(Math.abs(n(x,y,11,5,4))<.012f)v=1;return Px.ramp(Pal.LOAM,v);}
    case "clay":{float v=2.7f+(float)Math.sin(y*.9+n(x,y,14,9,5)*11)*.8f+g(x,y,2)*.4f+e;return Spr.mix(Px.ramp(Pal.LOAM,v),0xa85a44,.38f);}
    case "sand":return Px.ramp(Pal.SAND,2.6f+g(x,y,6)*1.7f+e);
    case "gravel":return Px.ramp(Pal.SLATE,2.6f+(Px.r(x/2,(y+x/2%2)/2,6)-.5f)*2.6f+g(x,y,3)+e);
    case "stone":return Px.ramp(Pal.SLATE,Px.boulder(x,y,1,15,10)+e);
    case "sandstone":{float v=2.7f+(float)Math.sin(y*.62+n(x,y,22,12,7)*9)*.9f+g(x,y,8)*.9f+e;if(y%11==0&&Px.r(x/9,y,3)>.3f)v-=1.4f;return Px.ramp(Pal.OCHRE,v);}
    case "basalt":{int c=Math.floorDiv(x+Math.round(n(x,y,9,40,3)*4),8);float v=2.5f+(Px.r(c,(y+c*7)/19,4)-.5f)*1.3f;int k=Math.floorMod(x+Math.round(n(x,y,9,40,3)*4),8);v+=k==0?-1.8f:k==1?1.1f:0;if(Math.floorMod(y+c*7,19)==0)v-=1.6f;return Px.ramp(Pal.BASALT,v+g(x,y,5)*.7f+e);}
    case "quartz":{int d=Math.floorMod(x+y,13),q=Math.floorMod(x*2-y,17);float v=3.7f+(Px.r(Math.floorDiv(x+y,13),Math.floorDiv(x*2-y,17),2)-.5f)*2.2f+(d==0||q==0?1.6f:0)+(d==1?-1:0)+e;return Spr.mix(Px.ramp(Pal.STEEL,v-.9f),0x8a6a90,.26f);}
    case "obsidian":{float a=n(x,y,9,9,3);float v=1+(Math.abs(a)<.018f?4:Math.abs(a-.05f)<.012f?2:0)+e;return Px.ramp(Pal.CHITIN,v);}
    case "root":{float v=2.9f+(float)Math.sin(x*.9+Math.sin(y*.21)*3)*1.1f+g(x,y/3,4)*1f+e;return Px.ramp(Pal.TIMBER,v);}
    case "moss":return Px.ramp(Pal.MOSS,2.4f+g(x,y,7)*2+n(x,y,4,4,3)*1.5f+e);
    case "snow":return Px.ramp(Pal.ICE,5.2f+g(x,y,4)*1.1f+n(x,y,8,5,3)*2+e);
    case "ice":{e-=.4f;float a=Math.floorMod(x*2+y,23);float v=3.4f-depth*.03f+(a<2?1.6f:a<3?.8f:0)+n(x,y,10,10,4)*1.8f+e;return Px.ramp(Pal.ICE,v);}
    case "ash":return Spr.mix(Px.ramp(Pal.STEEL,2.6f+g(x,y,4)*1.6f+e),0x5a4a4a,.4f);
    case "water":return Px.ramp(Pal.WATER,depth==0?5.5f:3.6f-depth*.1f+n(x,y,12,2.2f,67)*2.4f);
    case "oil":{float v=depth==0?3:1.1f+n(x,y,14,2.5f,5)*2;int c=Px.ramp(Pal.CHITIN,v);return depth==1&&Px.r(x/4,0,3)>.4f?0x8a6a3a:Spr.mix(c,0x1a120c,.55f);}
    case "acid":em=55;return Px.ramp(Pal.ACID,depth==0?5:3.3f-depth*.08f+n(x,y,7,3,6)*2.6f+(Px.r(x,y,9)>.975f?1.6f:0));
    case "lava":em=100;return Px.ramp(Pal.EMBER,depth==0?6:Math.max(2,4.7f-depth*.075f+n(x,y,11,3.2f,66)*5.5f));
    case "cryo":em=45;return Px.ramp(Pal.ICE,depth==0?6:4.2f-depth*.08f+n(x,y,8,3,6)*3);
    case "molten_gold":em=90;return Px.ramp(Pal.BRASS,depth==0?6:Math.max(3,4.7f+n(x,y,9,3,6)*4-depth*.04f));
    case "ichor":return Px.ramp(Pal.FLESH,depth==0?4:2.2f+n(x,y,8,3,6)*2);
    case "steam":return Spr.mix(0x141a26,0xb9c8cc,clump(x,y,3,.55f));
    case "smoke":return Spr.mix(0x141a26,0x3b3a44,clump(x,y,5,.9f));
    case "methane":return Spr.mix(0x141a26,0x75a04c,clump(x,y,7,.45f));
    case "fire":{float v=6.4f-(16-depth)*.05f-Math.max(0,8-depth)*.62f+n(x,y,3,6,9)*6;if(v<2.2f)return 0x141a26;em=100;return Px.ramp(Pal.EMBER,v);}
    case "iron":return ore("stone",x,y,e,7,5,.22f,3.2f,Pal.STEEL,1,0xb0522c);
    case "coal":{int c=ore("stone",x,y,e,8,6,.12f,4.4f,Pal.INK,2,-1);return c;}
    case "gold":return ore("quartz",x,y,e,7,5,.3f,3f,Pal.BRASS,3,-1);
    case "blastspar":return ore("sandstone",x,y,e,7,7,.25f,3.2f,Pal.BLAST,4,-1);
    case "rimeglass":return ore("ice",x,y,e,8,8,.22f,4.4f,RIME,5,-1);
    case "ember":return ore("basalt",x,y,e,8,7,.2f,3.7f,Pal.EMBER,6,-1);
    case "ember_quenched":return ore("basalt",x,y,e,8,7,.2f,3.7f,QUENCH,7,-1);
    case "built_metal":{float v=3.3f+(y%8==0?1.4f:y%8==7?-1.6f:0)+(x%16==0?-1.5f:0)+g(x,y,3)*.4f+e;if(x%16==3&&y%8==3)v=5.4f;return Px.ramp(Pal.STEEL,v);}
    case "bedrock":{float v=1.1f+(Px.boulder(x,y,21,22,16)-2.6f)*.7f+e*.5f;return Px.ramp(Pal.INK,v);}
  }throw new Error(m);}
  static float clump(int x,int y,int s,float a){float v=Px.fbm(x/7f,y/6f,s);v=(v-.36f)*3f+(Scene.BAYER[y&3][x&3]/16f-.5f)*.6f;return Math.max(0,Math.min(1,Math.round(v*3)/3f))*a;}
  /** ore = host rock + jittered shapes; kind picks the silhouette so ores differ by shape, not only hue */
  static int ore(String host,int x,int y,float e,int cw,int ch,float skip,float rad,int[] R,int kind,int rust){int gx=Math.floorDiv(x,cw),gy=Math.floorDiv(y,ch);float best=9,bx=0,by=0,id=0;
    for(int a=-1;a<=1;a++)for(int c=-1;c<=1;c++){int X=gx+a,Y=gy+c;if(Px.r(X,Y,24+kind)<skip)continue;float px=(X+.25f+.5f*Px.r(X,Y,21))*cw,py=(Y+.25f+.5f*Px.r(X,Y,22))*ch,q=rad*(.65f+.5f*Px.r(X,Y,23)),dx=x+.5f-px,dy=y+.5f-py,d;
      switch(kind){case 1:d=Math.max(Math.abs(dx+dy*.3f)*.62f,Math.abs(dy)*1.15f)-q*.62f;break;      // iron: flat slabs
        case 2:d=Math.max(Math.abs(dx),Math.abs(dy))-q*.72f;break;                                  // coal: blocks
        case 3:d=(float)Math.hypot(dx/1.2f,dy)-q*.8f;break;                                          // gold: round nuggets
        case 4:d=Math.min(Math.abs(dx)+Math.abs(dy)*2.6f,Math.min(Math.abs(dy)+Math.abs(dx)*2.6f,(Math.abs(dx-dy)*1.9f+Math.abs(dx+dy)*.75f)))-q*1.25f;break; // blastspar: stars
        case 5:d=Math.abs(dx+dy*.45f)*2.3f+Math.abs(dy)*.62f-q;break;                                 // rimeglass: tall shards
        default:d=Math.abs(dx)*1.25f+Math.abs(dy)*.8f-q*1.05f;}                                        // ember: diamonds
      if(d<best){best=d;bx=dx/q;by=dy/q;id=Px.r(X,Y,25);}}
    if(best<0){float v=(R.length-1)*.62f-(bx*.9f+by*1.4f)+(id-.5f);if(kind==2){v=bx+by<-.9f?6:1.1f-(bx+by)*.6f;return v>5?0x4a5470:Px.ramp(Pal.INK,v);}
      if(kind==1&&rust>=0&&Px.r(x,y,31)>.80f)return rust; if(kind>=5&&kind<7)em=kind==6?85:35;if(kind==4)em=25;if(kind==6)v=5.6f-(Math.abs(bx)+Math.abs(by))*2.6f;if(kind==7)v=Math.abs(bx)+Math.abs(by)<.42f?3:bx+by<-.5f?5:2;return R[Math.max(1,Math.min(R.length-1,Math.round(v)))];}
    int h=col(host,x,y,e-.25f,9);em=0;return best<.9f?Spr.mix(h,Pal.INK[0],.55f):h;}
}
