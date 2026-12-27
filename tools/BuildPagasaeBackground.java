import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;

/** Offline texture build. From the mod root run ../../jdk-23+7/bin/java tools/BuildPagasaeBackground.java */
public final class BuildPagasaeBackground {
    static final String INPUT = "graphics/source/chief_navigator_pagasae_nebula_v3_generated.png";
    static final String OUTPUT = "graphics/backgrounds/chief_navigator_pagasae_nebula_v3.jpg";
    static final int SIZE = 2048;
    static final int SEED = 244943;
    static final int[] PITCH = {184, 73, 27, 10};
    static final double[] AMPLITUDE = {13, 5, 1.9, .55};

    static double fade(double t) { return t*t*t*(t*(6*t-15)+10); }
    static double mix(double a, double b, double f) { return a + f*(b-a); }
    static int clip(int i, int n) { return Math.max(0, Math.min(n-1, i)); }

    static class Field {
        final double[][] offsets;
        final double c, s;
        final int center;
        Field(Random r, int pitch, int width) {
            center = 3 + width / pitch;
            offsets = new double[center*2][center*2];
            for (double[] row : offsets) for (int x=0; x<row.length; x++) row[x]=2*r.nextDouble()-1;
            double a = r.nextDouble()*Math.PI;
            c = Math.cos(a)/pitch;
            s = Math.sin(a)/pitch;
        }
        double at(double x, double y) {
            double u = center + c*x - s*y, v = center + s*x + c*y;
            int i=(int)u, j=(int)v;
            double f=fade(u-i);
            return mix(mix(offsets[j][i], offsets[j][i+1], f),
                       mix(offsets[j+1][i], offsets[j+1][i+1], f), fade(v-j));
        }
    }

    static double cubic(double a, double b, double c, double d, double t) {
        return b + .5*t*(c-a + t*(2*a-5*b+4*c-d + t*(3*(b-c)+d-a)));
    }
    static double sample(float[][] p, double x, double y, double[] line) {
        int n=p.length, i=(int)Math.floor(x), j=(int)Math.floor(y);
        for (int k=0;k<4;k++) {
            float[] row=p[clip(j+k-1,n)];
            line[k]=cubic(row[clip(i-1,n)],row[clip(i,n)],row[clip(i+1,n)],row[clip(i+2,n)],x-i);
        }
        return cubic(line[0],line[1],line[2],line[3],y-j);
    }

    public static void main(String[] args) throws Exception {
        BufferedImage source = ImageIO.read(new File(INPUT));
        int n=source.getWidth();
        if (source.getHeight()!=n) throw new IllegalArgumentException("Expected square art");
        Random r = new Random(SEED);
        Field[] dx=new Field[PITCH.length], dy=new Field[PITCH.length];
        for (int k=0;k<PITCH.length;k++) {
            dx[k]=new Field(r,PITCH[k],n);
            dy[k]=new Field(r,PITCH[k],n);
        }
        // Separate compact bright points from the gas so the star profiles stay round.
        float[][][] gas=new float[3][n][n], stars=new float[3][n][n];
        int[] ring={-4,0,4};
        for(int y=0;y<n;y++) for(int x=0;x<n;x++) {
            int pixel=source.getRGB(x,y);
            for (int ch=0;ch<3;ch++) {
                int shift=ch*8, value=(pixel>>shift)&255, sum=0;
                for(int j:ring) for(int i:ring) if(i!=0 || j!=0)
                    sum+=(source.getRGB(clip(x+i,n),clip(y+j,n))>>shift)&255;
                float contrast=value-sum/8f;
                float star=(float)(contrast*fade(Math.min(1,Math.max(0,(contrast-9)/18.0))));
                stars[ch][y][x]=star;
                gas[ch][y][x]=value-star;
            }
        }
        BufferedImage dst=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_RGB);
        double[] line=new double[4];
        double sum2=0, max=0;
        for(int y=0;y<SIZE;y++) for(int x=0;x<SIZE;x++) {
            double u=(x+.5)*n/SIZE-.5, v=(y+.5)*n/SIZE-.5;
            double f=fade(Math.min(1,Math.max(0,Math.min(Math.min(u,v),n-1-Math.max(u,v))/70)));
            double a=0,b=0;
            for(int k=0;k<PITCH.length;k++) {
                a+=dx[k].at(u-n*.5,v-n*.5)*AMPLITUDE[k]*f;
                b+=dy[k].at(u-n*.5,v-n*.5)*AMPLITUDE[k]*f;
            }
            int rgb=0;
            for(int ch=0;ch<3;ch++) {
                double value=sample(gas[ch],u+a,v+b,line)+sample(stars[ch],u,v,line);
                rgb|=clip((int)Math.round(value),256)<<(8*ch);
            }
            dst.setRGB(x,y,rgb);
            sum2+=a*a+b*b;
            max=Math.max(max,a*a+b*b);
        }
        var encoder=ImageIO.getImageWritersByFormatName("jpeg").next();
        try(var out=ImageIO.createImageOutputStream(new File(OUTPUT))) {
            encoder.setOutput(out);
            var params=encoder.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(.95f);
            encoder.write(null,new IIOImage(dst,null,null),params);
        } finally { encoder.dispose(); }
        System.out.printf("%s: %dx%d, warp RMS %.2f, max %.2f source pixels%n",
                OUTPUT,SIZE,SIZE,Math.sqrt(sum2)/SIZE,Math.sqrt(max));
    }
}
