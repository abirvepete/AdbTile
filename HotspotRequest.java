package cn.abirve.adbtile;

/** A single, short-lived request originating from an unlocked tile click. */
final class HotspotRequest {
    static final String NAME = "本机个人热点";
    static final String BSSID = "02:00:00:00:ad:17";
    private long deadline;
    private Thread localHandler;

    synchronized void reset() {
        deadline = 0;
        localHandler = null;
    }

    synchronized void begin(long now) {
        reset();
        deadline = now + 5000;
    }

    synchronized void observed(boolean local) {
        if (!local) reset();
        else if (deadline != 0) localHandler = Thread.currentThread();
    }

    synchronized boolean consume(long now, Object ssid, Object bssid, boolean eligible) {
        boolean ok = eligible && now < deadline && localHandler == Thread.currentThread()
                && NAME.equals(ssid) && BSSID.equals(bssid);
        reset();
        return ok;
    }
}
