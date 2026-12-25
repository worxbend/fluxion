public class Bench {
  static double lum(int c){double[] v=new double[3];for(int k=0;k<3;k++){double s=Px.ch(c,k);v[k]=s<=.03928?s/12.92:Math.pow((s+.055)/1.055,2.4);}return .2126*v[0]+.7152*v[1]+.0722*v[2];}
  static double cr(int a,int b){double x=lum(a),y=lum(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
  // flat-array version of the light sweep, as the game would run it: 136x84 cells (screen + margin)
  static void sweep(float[] L,float[] T,float[] D,int w,int h){
    for(int dir=0;dir<2;dir++){int st=dir==0?1:-1;for(int yy=1;yy<h-1;yy++){int y=dir==0?yy:h-1-yy;for(int xx=1;xx<w-1;xx++){int x=dir==0?xx:w-1-xx;int i=y*w+x;float t=T[i],d=D[i];int a=(i-st)*3,b=(i-st*w)*3,c=(i-st*w-st)*3,e=(i-st*w+st)*3,o=i*3;
      for(int k=0;k<3;k++){float v=L[o+k];v=Math.max(v,L[a+k]*t);v=Math.max(v,L[b+k]*t);v=Math.max(v,L[c+k]*d);v=Math.max(v,L[e+k]*d);L[o+k]=v;}}}}}
  public static void main(String[] z){
    int bg=Spr.mix(0x808080,Pal.INK[1],.84f),dk=Pal.INK[1];Object[][] t={{"bone5 body",Pal.BONE[5]},{"bone4",Pal.BONE[4]},{"bone3 secondary",Pal.BONE[3]},{"bone2 disabled",Pal.BONE[2]},{"ember5 value",Pal.EMBER[5]},{"ember4",Pal.EMBER[4]},{"flesh5 warning",Pal.FLESH[5]},{"water5 depth",Pal.WATER[5]},{"brass4",Pal.BRASS[4]},{"steel4",Pal.STEEL[4]},{"fungus5",Pal.FUNGUS[5]}};
    for(Object[] o:t)System.out.printf("%-16s on ink %.1f  on panel over mid-grey %.1f%n",o[0],cr((int)o[1],dk),cr((int)o[1],bg));
    int w=136,h=84;float[] S=new float[w*h*3],L=new float[w*h*3],T=new float[w*h],D=new float[w*h];for(int i=0;i<w*h;i++){T[i]=Px.r(i%w/6,i/w/6,1)>.5f?.945f:.7f;D[i]=(float)Math.pow(T[i],1.414);if(Px.r(i,3,2)>.99f)S[i*3]=1;}
    for(int k=0;k<2000;k++){System.arraycopy(S,0,L,0,S.length);for(int q=0;q<4;q++)sweep(L,T,D,w,h);}
    long n=System.nanoTime();for(int k=0;k<1000;k++){System.arraycopy(S,0,L,0,S.length);for(int q=0;q<4;q++)sweep(L,T,D,w,h);}System.out.printf("light 4 double sweeps %dx%d: %.3f ms%n",w,h,(System.nanoTime()-n)/1e9);
  }}
