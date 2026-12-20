package fan.beacon;

import android.content.Context;
import android.graphics.*;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.regex.*;

final class Reader {
    private static final int W=640,H=448;
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private final Context c;
    private String[] alphabet;
    Reader(Context context){c=context;}
    private OrtSession model(String name,OrtSession.SessionOptions options)throws Exception{
        try(InputStream in=c.getAssets().open("ch_PP-OCRv4_"+name+"_infer.onnx")){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] block=new byte[65536];int n;
            while((n=in.read(block))!=-1)out.write(block,0,n);
            return env.createSession(out.toByteArray(),options);
        }
    }
    private Object infer(OrtSession model,Bitmap src,Rect box,boolean detect)throws Exception{
        int h=detect?H:48;
        int scaled=detect?W:Math.min(480,Math.max(1,Math.round(48f*box.width()/box.height())));
        int w=detect?W:Math.max(320,scaled);
        Bitmap b=Bitmap.createBitmap(scaled,h,Bitmap.Config.ARGB_8888);
        new Canvas(b).drawBitmap(src,box,new Rect(0,0,scaled,h),new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] pixels=new int[scaled*h];b.getPixels(pixels,0,scaled,0,0,scaled,h);b.recycle();
        float[] x=new float[3*w*h];
        float[] mean={.485f,.456f,.406f},sd={.229f,.224f,.225f};
        for(int k=0;k<3;k++)for(int y=0;y<h;y++)for(int i=0;i<scaled;i++){
            float f=((pixels[y*scaled+i]>>(8*k))&255)/255f;
            x[k*w*h+w*y+i]=detect?(f-mean[k])/sd[k]:2*f-1;
        }
        try(OnnxTensor input=OnnxTensor.createTensor(env,FloatBuffer.wrap(x),new long[]{1,3,h,w});
            OrtSession.Result r=model.run(Collections.singletonMap(model.getInputNames().iterator().next(),input))){
            return r.get(0).getValue();
        }
    }
    private String line(OrtSession rec,Bitmap b,Rect box)throws Exception{
        if(!box.intersect(0,0,b.getWidth(),b.getHeight()))return "";
        float[][] scores=((float[][][])infer(rec,b,box,false))[0];
        StringBuilder out=new StringBuilder();int last=0;
        for(float[] row:scores){
            int best=0;for(int j=1;j<row.length;j++)if(row[j]>row[best])best=j;
            if(best>0&&best<=alphabet.length&&best!=last)out.append(alphabet[best-1]);
            last=best;
        }
        return out.toString().trim();
    }
    private List<Rect> regions(float[][] heat,Rect area){
        List<Rect> boxes=new ArrayList<>();int[] q=new int[W*H];
        for(int i=0;i<W*H;i++){
            if(heat[i/W][i%W]<=.3f)continue;
            int head=0,tail=1;q[0]=i;heat[i/W][i%W]=0;
            int l=W,r=0,t=H,b=0;
            while(head<tail){
                int p=q[head++],x=p%W,y=p/W;
                l=Math.min(l,x);r=Math.max(r,x+1);t=Math.min(t,y);b=Math.max(b,y+1);
                for(int n:new int[]{p-1,p+1,p-W,p+W}){
                    if(n<0||n>=W*H||Math.abs(n%W-x)>1||heat[n/W][n%W]<=.3f)continue;
                    heat[n/W][n%W]=0;q[tail++]=n;
                }
            }
            if(r-l<15||b-t<4||t<90||t>365||l>305)continue;
            float z=(b-t)*.48f;
            boxes.add(new Rect((int)((l-z)*area.width()/W),area.top+(int)((t-z)*area.height()/H),
                (int)((r+z)*area.width()/W),area.top+(int)((b+z)*area.height()/H)));
        }
        return boxes;
    }
    private static final Pattern UID=Pattern.compile("(?i)(?:[I1L]?D\\s*[:：]?\\s*)([0-9]{6,14})(?![0-9])");
    Role read(Bitmap b)throws Exception{
        int w=b.getWidth(),h=b.getHeight();
        if(w<h||h<320)throw new IOException("landscape");
        Rect area=new Rect(0,(int)(h*.30f),(int)(w*.43f),(int)(h*.79f));
        Role role=new Role();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
            List<Rect> boxes;
            try(OrtSession det=model("det",options)){
                boxes=regions(((float[][][][])infer(det,b,area,true))[0][0],area);
            }
            try(OrtSession rec=model("rec",options)){
                alphabet=rec.getMetadata().getCustomMetadata().get("character").split("\\r?\\n");
                Rect anchor=null;
                boxes.sort(Comparator.comparingInt(v->Math.abs(v.centerY()-(int)(h*.59))));
                for(int i=0;i<Math.min(10,boxes.size());i++){
                    Rect box=boxes.get(i);
                    if(box.width()<box.height()*3||box.width()<h*.067)continue;
                    String s=line(rec,b,box);
                    Matcher m=UID.matcher(s.replace(" ",""));
                    if(m.find()){role.uid=m.group(1);anchor=box;break;}
                }
                if(anchor==null)return role;
                int x=anchor.centerX(),y=anchor.centerY();
                Rect closest=null;
                for(Rect box:boxes){
                    if(y-box.centerY()<h*.016||y-box.centerY()>h*.061||Math.abs(box.centerX()-x)>h*.07)continue;
                    if(closest==null||box.width()>closest.width())closest=box;
                }
                if(closest==null)closest=new Rect(x-h/9,y-(int)(h*.056),x+h/9,y-(int)(h*.012));
                String text=line(rec,b,closest);
                if(text.length()<=24)role.name=text;
                for(float radius:new float[]{.065f,.075f,.055f}){
                    String value=line(rec,b,new Rect(x-(int)(h*radius),y-(int)(h*.17),x+(int)(h*radius),y-(int)(h*.107)));
                    Matcher m=Pattern.compile("(?<!\\d)[1-9]\\d{0,2}(?!\\d)").matcher(value);
                    if(m.find()){role.level=m.group();break;}
                }
            }
        }
        return role;
    }
}
