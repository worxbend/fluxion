import java.util.*;import java.util.function.*;import java.io.*;import javax.sound.sampled.*;
public class Synth {
  static final int SR=44100; static Random R=new Random(1);
  static double sq(double p,double d){return (p-Math.floor(p))<d?1:-1;} static double tri(double p){p-=Math.floor(p);return 4*Math.abs(p-.5)-1;} static double sin(double p){return Math.sin(p*2*Math.PI);}
  static double sweep(double a,double b,double t,double T){return a*Math.pow(b/a,Math.min(1,t/T));}
  static double ad(double t,double a,double d){return t<a?t/a:Math.exp(-(t-a)/d*4.6);}
  interface V{double s(double t);}
  /** state-variable filter; mode 0 low 1 band 2 high */
  static double[] svf(double[] x,DoubleUnaryOperator fc,double q,int mode){double lo=0,ba=0;double[] y=new double[x.length];for(int i=0;i<x.length;i++)for(int o=0;o<2;o++){double f=2*Math.sin(Math.PI*Math.min(.24,fc.applyAsDouble(i/(double)SR)/(SR*2.0)));lo+=f*ba;double hi=x[i]-lo-ba/q;ba+=f*hi;y[i]=mode==0?lo:mode==1?ba:hi;}return y;}
  static double[] noise(double T,DoubleUnaryOperator e){double[] y=new double[(int)(T*SR)];for(int i=0;i<y.length;i++)y[i]=(R.nextDouble()*2-1)*e.applyAsDouble(i/(double)SR);return y;}
  static double[] osc(double T,DoubleUnaryOperator f,ToDoubleFunction<Double> w,DoubleUnaryOperator e){double[] y=new double[(int)(T*SR)];double p=0;for(int i=0;i<y.length;i++){double t=i/(double)SR;p+=f.applyAsDouble(t)/SR;y[i]=w.applyAsDouble(p)*e.applyAsDouble(t);}return y;}
  static double[] mix(Object... a){int n=0;for(int i=0;i<a.length;i+=2)n=Math.max(n,((double[])a[i]).length);double[] y=new double[n];for(int i=0;i<a.length;i+=2){double[] x=(double[])a[i];double g=(Double)a[i+1];for(int k=0;k<x.length;k++)y[k]+=x[k]*g;}return y;}
  static double[] fin(double[] x,double drive,double peak){double m=0,dc=0,px=0;for(int i=0;i<x.length;i++){double v=Math.tanh(x[i]*drive);dc=.997*dc+v-px;px=v;x[i]=dc;int e=x.length-1-i;if(e<220)x[i]*=e/220.;m=Math.max(m,Math.abs(x[i]));}for(int i=0;i<x.length;i++)x[i]*=peak/m;return x;}
  static double[] reverb(double[] x,double wet){int[] d={1557,1617,1491,1422};double[] y=new double[x.length];for(int c=0;c<4;c++){double[] b=new double[d[c]*2];int p=0;double lp=0;for(int i=0;i<x.length;i++){double o=b[p];lp=lp*.45+o*.55;b[p]=x[i]+lp*.84;p=(p+1)%b.length;y[i]+=o*.25;}}for(int[] a:new int[][]{{556},{441}}){double[] b=new double[a[0]];int p=0;for(int i=0;i<y.length;i++){double o=b[p],v=y[i]-.5*o;b[p]=v;p=(p+1)%b.length;y[i]=o+.5*v;}}for(int i=0;i<x.length;i++)y[i]=x[i]+y[i]*wet;return y;}
  static void wav(String n,double[] x)throws Exception{byte[] b=new byte[x.length*2];double rms=0,pk=0;int clip=0;for(int i=0;i<x.length;i++){if(Double.isNaN(x[i]))throw new Error("NaN "+n);int v=(int)Math.round(x[i]*32767);if(Math.abs(v)>32767)clip++;v=Math.max(-32768,Math.min(32767,v));b[i*2]=(byte)v;b[i*2+1]=(byte)(v>>8);rms+=x[i]*x[i];pk=Math.max(pk,Math.abs(x[i]));}
    AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(b),new AudioFormat(SR,16,1,true,false),x.length),AudioFileFormat.Type.WAVE,new File(n+".wav"));System.out.printf("%-14s %.2fs peak %.2f rms %.1f dB clipped %d%n",n,x.length/(double)SR,pk,10*Math.log10(rms/x.length),clip);}
  static double mt(double m){return 440*Math.pow(2,(m-69)/12);}
  public static void main(String[] z)throws Exception{
    long t0=System.nanoTime();
    wav("rivet_shot",fin(mix(svf(noise(.22,t->ad(t,.001,.12)),t->sweep(6500,700,t,.12),1.2,0),1.0,osc(.22,t->sweep(210,55,t,.09),p->sin(p),t->ad(t,.001,.13)),1.1,osc(.05,t->2400,p->sq(p,.3),t->ad(t,.0005,.02)),.18),1.8,.8));
    wav("pick_stone",fin(mix(svf(noise(.14,t->ad(t,.001,.05)),t->2600,4,1),.9,osc(.14,t->1870,p->sin(p),t->ad(t,.001,.05)),.25,osc(.14,t->sweep(240,110,t,.05),p->tri(p),t->ad(t,.001,.08)),.7),1.4,.7));
    wav("explosion",reverb(fin(mix(svf(noise(1.4,t->ad(t,.002,.9)),t->sweep(3200,90,t,.8),.9,0),1.4,osc(1.4,t->sweep(120,28,t,.5),p->sin(p),t->ad(t,.002,.8)),1.2),2.6,.8),.12));
    double[] pk=new double[(int)(.32*SR)];double[] n1=osc(.25,t->mt(81),p->tri(p)*.8+sin(p*2)*.2,t->ad(t,.002,.2)),n2=osc(.25,t->mt(88),p->tri(p)*.8+sin(p*2)*.2,t->ad(t,.002,.22));for(int i=0;i<n1.length;i++){pk[i]+=n1[i];pk[i+(int)(.055*SR)]+=n2[i];}wav("pickup",fin(pk,1.1,.5));
    System.out.printf("4 sfx %.0f ms%n",(System.nanoTime()-t0)/1e6);t0=System.nanoTime();
    // 32 s music: 72 bpm, D dorian/phrygian pad + bass + plucks + heartbeat
    double beat=60/72.0;int bars=9;double T=bars*4*beat+3;double[] m=new double[(int)(T*SR)];int[][] ch={{38,50,57,62,65},{34,46,53,62,65},{43,50,55,58,65},{33,45,52,57,64}};int[] sc={62,64,65,67,69,72,74,76,77};
    for(int b=0;b<bars;b++){int[] c=ch[b%4];double L=4*beat+1.5;for(int k=1;k<5;k++)for(int v=-1;v<=1;v+=2){double f=mt(c[k])*(1+v*.0022);double[] s=svf(osc(L,t->f,p->sq(p,.38)*.5+tri(p)*.5,t->Math.min(1,t/1.2)*Math.min(1,Math.max(0,(L-t)/1.5))),t->500+260*Math.sin(t*.7),.8,0);add(m,s,b*4*beat,.045);}
      double bf=mt(c[0]);add(m,osc(3.6*beat,t->bf,p->sin(p)+.3*tri(p),t->Math.min(1,t/.03)*Math.exp(-t*.5)),b*4*beat,.16);
      for(int s=0;s<8;s++){double pr=new double[]{.75,.2,.45,.3,.6,.25,.5,.35}[s];if(R.nextDouble()<pr*.7){double f=mt(sc[R.nextInt(sc.length)]+(R.nextInt(5)==0?12:0));double[] n=mix(osc(1.2,t->f,p->sin(p+.35*sin(p*2)),t->ad(t,.003,1.0)),1.0);add(m,n,(b*4+s*.5)*beat,.07);add(m,n,(b*4+s*.5+.75)*beat,.03);}}
      for(int s=0;s<4;s+=2){add(m,osc(.3,t->sweep(95,42,t,.12),p->sin(p),t->ad(t,.004,.25)),(b*4+s)*beat,.22);}}
    m=reverb(m,.35);wav("music",fin(m,1.0,.7));System.out.printf("music %.0f ms%n",(System.nanoTime()-t0)/1e6);
  }
  static void add(double[] m,double[] s,double t,double g){int o=(int)(t*SR);for(int i=0;i<s.length&&i+o<m.length;i++)m[i+o]+=s[i]*g;}
}
