package fan.beacon;

final class Phrases {
    static final String[] fixed={"你好，博士！","好的","感谢！","抱歉！","抱歉，现在忙","下次再玩吧",
        "你开房间","我开房间","一起玩卫戍协议吗？","我有个朋友","我准备好了","再来一局吧","房间已满","密钥失效了，请重发"};
    static final String[] levels={"标准模拟","险境模拟","绝境模拟","终极模拟"};
    static String line(int id){
        if(id>=0&&id<fixed.length)return fixed[id];
        if(id>=20&&id<24)return "我想玩「"+levels[id-20]+"」难度";
        if(id>=101&&id<=199)return "等我 "+(id-100)+" 分钟";
        return null;
    }
}
