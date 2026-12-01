// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 방 하나의 정보. 대기방 목록에 보여 주고, 방에 들어갔을 때도 같은 정보를 보낸다
public class RoomInfo implements Serializable {
    private final int id;
    private final String name;
    private final String hostName;
    private final String[] memberNames;
    private final boolean guestReady;
    private final String[] spectatorNames;

    // memberNames: 선수(최대 2명), spectatorNames: 관전자, guestReady: 방장이 아닌 사람이 준비를 눌렀는지
    public RoomInfo(int id, String name, String hostName, String[] memberNames, boolean guestReady, String[] spectatorNames) {
        this.id = id;
        this.name = name;
        this.hostName = hostName;
        this.memberNames = memberNames;
        this.guestReady = guestReady;
        this.spectatorNames = spectatorNames;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getHostName() {
        return hostName;
    }

    public String[] getMemberNames() {
        return memberNames;
    }

    public boolean isGuestReady() {
        return guestReady;
    }

    public String[] getSpectatorNames() {
        return spectatorNames;
    }

    // 선수 수 (관전자는 세지 않는다)
    public int getMemberCount() {
        return memberNames.length;
    }

    public int getSpectatorCount() {
        return spectatorNames.length;
    }

    // 대기방 목록(JList)에 그대로 표시된다
    @Override
    public String toString() {
        return name + "   |   방장: " + hostName + "   |   선수 " + getMemberCount() + "/2   |   관전 " + getSpectatorCount() + "명";
    }
}
