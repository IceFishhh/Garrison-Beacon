package fan.beacon;

import java.util.regex.*;

final class Invite {
    static final Pattern FULL=Pattern.compile("^[\\[［]([a-zA-Z0-9]{6,64})[\\]］]\\s*([^【】\\[\\]［］]{1,48}?)\\s*邀请你加入卫戍协议\\s*[:：]\\s*([^【】\\[\\]［］]{1,24})【([^【】\\[\\]［］]{1,24})】$");
    static final Pattern KEY=Pattern.compile("^(?:([a-zA-Z0-9]{6,64})|\\[([a-zA-Z0-9]{6,64})\\])$");
    final String raw,key,difficulty;
    Invite(String raw,String key,String difficulty){this.raw=raw;this.key=key;this.difficulty=difficulty;}
    static Invite parse(String raw){
        if(raw==null||raw.length()>320)return null;
        String s=raw.trim();
        if(s.matches("(?s).*[\\x00-\\x1f\\x7f\\u202a-\\u202e\\u2066-\\u2069].*"))return null;
        Matcher m=FULL.matcher(s);
        if(m.matches()&&!m.group(2).contains("邀请你加入卫戍协议")&&!m.group(2).trim().isEmpty()&&!m.group(3).trim().isEmpty()&&!m.group(4).trim().isEmpty())
            return new Invite(s,m.group(1),m.group(4).trim());
        m=KEY.matcher(s);
        if(!m.matches()||!s.matches(".*[0-9].*")||!s.matches(".*[a-zA-Z].*"))return null;
        String key=m.group(1)==null?m.group(2):m.group(1);
        return new Invite(key,key,"难度未提供");
    }
    int color(){
        switch(difficulty){
            case "标准模拟":return 0xfff6a329;
            case "险境模拟":return 0xffe85a1a;
            case "绝境模拟":return 0xffe73118;
            case "终极模拟":return 0xffff0024;
            default:return 0xffeeeeee;
        }
    }
}
