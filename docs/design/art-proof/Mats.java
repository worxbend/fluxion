public class Mats{public static void main(String[] z)throws Exception{String[] m="loam clay sand gravel stone sandstone basalt quartz obsidian root moss snow ice ash built_metal bedrock water oil acid lava cryo molten_gold ichor steam smoke methane fire iron coal gold blastspar rimeglass ember ember_quenched".split(" ");
  int cw=62,ch=42,cols=7,W=cols*cw+4,H=((m.length+cols-1)/cols)*ch+4;int[] o=new int[W*H];java.util.Arrays.fill(o,0x141a26);
  for(int i=0;i<m.length;i++){int X=4+(i%cols)*cw,Y=4+(i/cols)*ch;for(int y=0;y<28;y++)for(int x=0;x<58;x++){float e=(y==0?1.9f:y<4?.9f-y*.2f:0)+(x==0?.6f:x==57?-.6f:0)-(y==27?1:0);o[(Y+y)*W+X+x]=Mat.col(m[i],X+x+500,Y+y+300,e,y);}
    Font.draw(m[i].replace('_',' '),X,Y+30,(a,b)->{if(a<W&&b<H)o[b*W+a]=Pal.BONE[4];});}
  Px.save(o,W,H,3,"mats.png");}}
