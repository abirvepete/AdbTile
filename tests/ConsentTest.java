package cn.abirve.adbtile;
public class ConsentTest {
    static final String name=HotspotRequest.NAME, mac=HotspotRequest.BSSID;
    static final HotspotRequest p=new HotspotRequest();
    static void arm(){p.begin(100);p.observed(true);}
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        p.observed(true);
        check(!p.consume(101,name,mac,true));
        arm(); check(p.consume(101,name,mac,true));
        check(!p.consume(102,name,mac,true));
        arm(); check(!p.consume(5100,name,mac,true));
        arm(); check(!p.consume(101,name,mac,false));
        arm(); p.observed(false); check(!p.consume(101,name,mac,true));
        arm(); check(!p.consume(101,"other",mac,true));
        arm(); check(!p.consume(101,name,"other",true));
        arm(); p.reset(); check(!p.consume(101,name,mac,true));
        p.begin(100); check(!p.consume(101,name,mac,true));
        arm();
        java.util.concurrent.FutureTask<Boolean> other=new java.util.concurrent.FutureTask<>(()->p.consume(101,name,mac,true));
        new Thread(other).start();check(!other.get());
        System.out.println("11 hotspot consent checks passed");
    }
}
