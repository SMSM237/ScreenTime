package kr.smsm.sigak;

import android.graphics.drawable.Drawable;
import java.util.*;

final class Notice {
    final String id,app,message,stamp;
    final Drawable icon;
    final int example;
    final long messageTime;
    Notice(String key,String title,String value,String time,Drawable logo,int sample){
        this(key,title,value,time,logo,sample,0);
    }
    Notice(String key,String title,String value,String time,Drawable logo,int sample,long latest){
        id=key;app=title;message=value;stamp=time;icon=logo;example=sample;messageTime=latest;
    }
    boolean changedFrom(Notice old){
        return old==null || !message.equals(old.message) || messageTime>old.messageTime;
    }
    static List<Notice> samples(){
        return Arrays.asList(
            new Notice("a","카카오톡","카페에 먼저 도착했어요.\n2층 창가 쪽에 있어요.","방금",null,1),
            new Notice("b","캘린더","10분 후에 디자인 회의가 시작됩니다.","2분",null,2),
            new Notice("c","서울 대중교통 실시간 도착 안내","143번 버스가 곧 도착해요.\n다음 차는 12분 뒤예요.","4분",null,3),
            new Notice("d","메시지","택배를 문 앞에 두었습니다. 확인 부탁드립니다.","8분",null,4),
            new Notice("e","카카오톡","끝나고 천천히 오세요. 커피는 미리 주문해 둘게요.","12분",null,1),
            new Notice("f","캘린더","오후 6시 헬스장에서 운동할 시간이에요.","18분",null,2));
    }
}
