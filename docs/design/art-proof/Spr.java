import java.util.*;
/** Character-grid sprite with ramp letters, auto-shade, selective outline. */
final class Spr {
  int w,h; int[] rgb; boolean[] on,em;
  Spr(int w,int h){this.w=w;this.h=h;rgb=new int[w*h];on=new boolean[w*h];em=new boolean[w*h];}
  static final Map<Character,int[]> RAMP=new HashMap<>();
  static final Map<Character,Integer> FIX=new HashMap<>();
  static final String EMIT="EFGVWYC";
  static{
    RAMP.put('o',Pal.EMBER);RAMP.put('b',Pal.BRASS);RAMP.put('s',Pal.STEEL);RAMP.put('l',Pal.LEATHER);RAMP.put('c',Pal.CLOTH);
    RAMP.put('h',Pal.CHITIN);RAMP.put('r',Pal.FLESH);RAMP.put('g',Pal.FUNGUS);RAMP.put('n',Pal.BONE);RAMP.put('t',Pal.TIMBER);
    RAMP.put('q',Pal.SLATE);RAMP.put('a',Pal.BASALT);RAMP.put('w',Pal.WATER);RAMP.put('m',Pal.MOSS);RAMP.put('i',Pal.ICE);
    FIX.put('K',Pal.INK[0]);FIX.put('D',Pal.INK[2]);FIX.put('E',Pal.EMBER[4]);FIX.put('F',Pal.EMBER[6]);FIX.put('W',Pal.EMBER[7]);FIX.put('Y',Pal.EMBER[5]);
    FIX.put('G',Pal.FUNGUS[5]);FIX.put('V',0xff5fa8);FIX.put('C',Pal.WATER[5]);FIX.put('S',Pal.STEEL[5]);FIX.put('B',Pal.BRASS[5]);FIX.put('N',Pal.BONE[5]);FIX.put('R',Pal.FLESH[3]);
  }
  static Spr of(String g){ return of(g,true); }
  static Spr of(String g,boolean outline){
    String[] L=g.strip().split("\\s+"); int H=L.length,W=0; for(String s:L)W=Math.max(W,s.length());
    Spr p=new Spr(W+2,H+2);
    for(int y=0;y<H;y++)for(int x=0;x<L[y].length();x++){
      char c=L[y].charAt(x); if(c=='.')continue; int i=(y+1)*p.w+x+1; p.on[i]=true;
      if(FIX.containsKey(c)){p.rgb[i]=FIX.get(c);p.em[i]=EMIT.indexOf(c)>=0;continue;}
      int[] R=RAMP.get(c); if(R==null)throw new RuntimeException("char "+c);
      // light comes from upper left
      float v=3; char up=at(L,x,y-1),dn=at(L,x,y+1),lf=at(L,x-1,y),rt=at(L,x+1,y);
      if(up=='.')v+=1.3f; else if(up!=c&&up!='K')v-=1f;       // rim, or contact shadow under another part
      if(dn=='.')v-=1.2f; if(lf=='.')v+=.5f; if(rt=='.')v-=.8f;
      if(up==c&&at(L,x,y-2)=='.'&&lf==c)v+=.4f;
      // body gradient: lower third falls off
      int run=0; while(at(L,x,y-1-run)==c)run++; int below=0; while(at(L,x,y+1+below)==c)below++;
      int len=run+below+1; if(len>4)v+=(0.5f-(run+.5f)/len)*1.8f;
      if(((x*7+y*13)%11)==0)v-=.35f;
      p.rgb[i]=R[Math.max(1,Math.min(R.length-1,Math.round(v)))];
    }
    if(outline)p.outline(); return p;
  }
  static char at(String[] L,int x,int y){return y<0||y>=L.length||x<0||x>=L[y].length()?'.':L[y].charAt(x);}
  void outline(){
    boolean[] o=on.clone();
    for(int y=0;y<h;y++)for(int x=0;x<w;x++){int i=y*w+x; if(o[i])continue; int n=-1;
      if(x>0&&o[i-1])n=i-1; if(x<w-1&&o[i+1])n=i+1; if(y>0&&o[i-w])n=i-w; if(y<h-1&&o[i+w])n=i+w;
      if(n>=0&&!em[n]){on[i]=true; rgb[i]=mix(rgb[n],Pal.INK[0],.82f);} }
  }
  static int mix(int a,int b,float t){int r=0;for(int s=0;s<24;s+=8){int x=a>>s&255,y=b>>s&255;r|=Math.round(x+(y-x)*t)<<s;}return r;}
  Spr flip(){Spr q=new Spr(w,h);for(int y=0;y<h;y++)for(int x=0;x<w;x++){int a=y*w+x,b=y*w+w-1-x;q.rgb[b]=rgb[a];q.on[b]=on[a];q.em[b]=em[a];}return q;}
  void px(int x,int y,int c,boolean e){if(x<0||y<0||x>=w||y>=h)return;int i=y*w+x;rgb[i]=c;on[i]=true;em[i]=e;}
}
