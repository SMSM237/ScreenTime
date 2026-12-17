package kr.smsm.sigak;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.view.*;

/**
 * Some large display windows stay rotatable even after an orientation request.
 * Use a single transformed child for the dial and settings. ViewGroup then
 * applies the inverse matrix to input, including drag and fling events.
 */
final class LandscapeFrame extends ViewGroup implements DisplayManager.DisplayListener {
    private final Options options;
    private final DisplayManager manager;
    private int previousAutoSide=Options.NORMAL,appliedRotation=-1;
    LandscapeFrame(Context activity,View deck,Options prefs) {
        super(activity);
        options=prefs;
        manager=activity.getSystemService(DisplayManager.class);
        setBackgroundColor(Color.BLACK);
        setClipChildren(false);
        setClipToPadding(false);
        addView(deck,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
    }
    static int request(int mode) {
        if(mode==Options.NORMAL)return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        if(mode==Options.REVERSE)return ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
        return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    }
    // Rotation is in clockwise quarter turns relative to the natural display.
    // If Android has already performed the requested rotation, the result is zero.
    static int turns(int side,int rotation,boolean tall){
        int primary=((rotation&1)^(tall?1:0));
        int target=primary+(side==Options.REVERSE?2:0);
        return (target+4-rotation)&3;
    }
    int currentRotation(){
        Display d=getDisplay();
        return d==null?Surface.ROTATION_0:d.getRotation();
    }
    @Override protected void onMeasure(int ws,int hs) {
        int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
        setMeasuredDimension(w,h);
        getChildAt(0).measure(MeasureSpec.makeMeasureSpec(Math.max(w,h),MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.min(w,h),MeasureSpec.EXACTLY));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        View deck=getChildAt(0);
        int w=r-l,h=b-t,cw=deck.getMeasuredWidth(),ch=deck.getMeasuredHeight();
        int x=(w-cw)/2,y=(h-ch)/2;
        deck.layout(x,y,x+cw,y+ch);
        int rot=currentRotation();
        appliedRotation=rot;
        int mode=options.orientation;
        if(mode==Options.AUTO) {
            if(w>=h)previousAutoSide=rot>=2?Options.REVERSE:Options.NORMAL;
            mode=previousAutoSide;
        }
        int turn=turns(mode,rot,w<h);
        deck.setPivotX(cw*.5f);deck.setPivotY(ch*.5f);
        deck.setTranslationX((w-cw)*.5f-x);deck.setTranslationY((h-ch)*.5f-y);
        deck.setRotation(turn==3?-90:turn*90);
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(manager!=null)manager.registerDisplayListener(this,null);
    }
    @Override protected void onDetachedFromWindow(){
        if(manager!=null)manager.unregisterDisplayListener(this);
        super.onDetachedFromWindow();
    }
    @Override public void onDisplayAdded(int id){}
    @Override public void onDisplayRemoved(int id){}
    @Override public void onDisplayChanged(int id){
        if(getDisplay()!=null&&getDisplay().getDisplayId()==id&&currentRotation()!=appliedRotation)requestLayout();
    }
}
