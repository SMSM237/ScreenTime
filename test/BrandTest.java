package kr.smsm.sigak;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BrandTest {
    // Read the same compiled resources the launcher sees.
    @Test public void launcherAndThemedIcon() throws Exception {
        Resources res = RuntimeEnvironment.getApplication().getResources();
        assertEquals("ScreenTime",res.getString(R.string.app_name));
        AdaptiveIconDrawable icon = (AdaptiveIconDrawable)res.getDrawable(R.mipmap.ic_launcher,null);
        assertNotNull(icon.getMonochrome());
        Bitmap bitmap = Bitmap.createBitmap(432,432,Bitmap.Config.ARGB_8888);
        icon.setBounds(0,0,432,432);
        icon.draw(new Canvas(bitmap));
        save(bitmap,"launcher");
        int mint=0, white=0;
        for(int y=0;y<432;y++)for(int x=0;x<432;x++){
            int pixel=bitmap.getPixel(x,y);
            if(pixel==0xff9fe9d1)mint++;
            if(pixel==0xfff4f6f7)white++;
        }
        assertTrue("Mint letter missing",mint>4000);
        assertTrue("White letter missing",white>4000);
        bitmap.eraseColor(Color.TRANSPARENT);
        Drawable mono = icon.getMonochrome();
        mono.setBounds(0,0,432,432);
        mono.draw(new Canvas(bitmap));
        int opaque=0;
        for(int y=0;y<432;y++)for(int x=0;x<432;x++){
            if(Color.alpha(bitmap.getPixel(x,y))>127){
                assertTrue("Glyph exceeds adaptive icon safe area",
                        Math.hypot(x+0.5-216,y+0.5-216)<=132);
                opaque++;
            }
        }
        assertTrue(opaque>5000);
        bitmap.recycle();
    }

    private static void save(Bitmap bitmap,String name) throws Exception {
        String dir=System.getProperty("screentime.screenshots");
        if(dir==null)return;
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
        }
    }
}
