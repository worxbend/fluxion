import java.awt.image.BufferedImage;import java.io.File;import javax.imageio.ImageIO;
final class Px {
  final int w,h;final float[] a,e; // albedo, emissive
  Px(int w,int h){this.w=w;this.h=h;a=new float[w*h*3];e=new float[w*h*3];}
  static float ch(int c,int k){return (c>>(16-8*k)&255)/255f;}
  void set(int x,int y,int c){if(x<0||y<0||x>=w||y>=h)return;int i=(y*w+x)*3;for(int k=0;k<3;k++){a[i+k]=ch(c,k);e[i+k]=0;}}
  void emit(int x,int y,int c,float s){if(x<0||y<0||x>=w||y>=h)return;int i=(y*w+x)*3;for(int k=0;k<3;k++){a[i+k]=ch(c,k);e[i+k]=ch(c,k)*s;}}
  void spr(Spr s,int X,int Y){for(int y=0;y<s.h;y++)for(int x=0;x<s.w;x++){int i=y*s.w+x;if(s.on[i]){if(s.em[i])emit(X+x,Y+y,s.rgb[i],1);else set(X+x,Y+y,s.rgb[i]);}}}
  void rot(Spr s,double px,double py,int X,int Y,double ang){double c=Math.cos(ang),n=Math.sin(ang);int R=s.w+4;
    for(int y=-R;y<=R;y++)for(int x=-R;x<=R;x++){int u=(int)Math.floor(x*c+y*n+px+.5),v=(int)Math.floor(-x*n+y*c+py+.5);if(u<0||v<0||u>=s.w||v>=s.h)continue;int i=v*s.w+u;if(!s.on[i])continue;if(s.em[i])emit(X+x,Y+y,s.rgb[i],1);else set(X+x,Y+y,s.rgb[i]);}}
  static int h(int x,int y,int s){int n=x*374761393+y*668265263+s*1274126177;n=(n^(n>>>13))*1274126177;return (n^(n>>>16))&0x7fffffff;}
  static float r(int x,int y,int s){return (h(x,y,s)%10007)/10007f;}
  static float vn(float x,float y,int s){int X=(int)Math.floor(x),Y=(int)Math.floor(y);float u=x-X,v=y-Y;u=u*u*(3-2*u);v=v*v*(3-2*v);
    float a=r(X,Y,s),b=r(X+1,Y,s),c=r(X,Y+1,s),d=r(X+1,Y+1,s);return a+(b-a)*u+(c-a)*v+(a-b-c+d)*u*v;}
  static float fbm(float x,float y,int s){return (vn(x,y,s)*4+vn(x*2,y*2,s+1)*2+vn(x*4,y*4,s+2))/7f;}
  /** boulder texture: returns ramp level 0..6 (float). Jittered cells, bevel lit from upper left. */
  static float boulder(int x,int y,int s,float cw,float chh){
    float fx=x+(fbm(x/7f,y/7f,s+9)-.5f)*7,fy=y+(fbm(x/7f,y/7f,s+19)-.5f)*7;
    int cx=(int)Math.floor(fx/cw),cy=(int)Math.floor(fy/chh);float d1=9e9f,d2=9e9f,bx=0,by=0;int id=0;
    for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){int X=cx+i,Y=cy+j;float px=(X+.15f+.7f*r(X,Y,s))*cw+((Y&1)*cw/2),py=(Y+.15f+.7f*r(X,Y,s+5))*chh;
      float dx=(fx-px)/cw,dy=(fy-py)/chh,d=dx*dx+dy*dy;if(d<d1){d2=d1;d1=d;bx=dx;by=dy;id=h(X,Y,s+7);}else if(d<d2)d2=d;}
    float edge=(float)(Math.sqrt(d2)-Math.sqrt(d1));
    float v=2.6f+(id%100/100f-.5f)*1.1f-(bx*.9f+by*1.7f);
    if(edge<.09f)v=.6f;else if(edge<.18f)v-=.7f;
    v+=(fbm(x/3f,y/2f,s+30)-.5f)*1.6f+(r(x,y,s+40)-.5f)*.8f; return v;
  }
  static int ramp(int[] R,float v){return R[Math.max(0,Math.min(R.length-1,Math.round(v)))];}
  static void save(int[] c,int w,int h,int z,String f)throws Exception{var im=new BufferedImage(w*z,h*z,BufferedImage.TYPE_INT_RGB);for(int y=0;y<h*z;y++)for(int x=0;x<w*z;x++)im.setRGB(x,y,c[(y/z)*w+x/z]);ImageIO.write(im,"png",new File(f));}
}
