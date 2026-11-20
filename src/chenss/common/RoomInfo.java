// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 대기방 목록에 보여 줄 방 정보
public class RoomInfo implements Serializable {
  private static final long serialVersionUID = 1L;

  private final int id;
  private final String name;
  private final int playerCount;
  private final int spectatorCount;
  private final boolean playing;

  public RoomInfo(int id, String name, int playerCount, int spectatorCount, boolean playing) {
    this.id = id;
    this.name = name;
    this.playerCount = playerCount;
    this.spectatorCount = spectatorCount;
    this.playing = playing;
  }

  public int getId() {
    return id;
  }

  public int getPlayerCount() {
    return playerCount;
  }

  public boolean isPlaying() {
    return playing;
  }

  // 선수로 참여할 수 있는 방인지 (게임 중이 아니고 빈 자리가 있음)
  public boolean hasOpenSeat() {
    return !playing && playerCount < 2;
  }

  // JList에 그대로 표시된다
  @Override
  public String toString() {
    return name + "   |   선수 " + playerCount + " / 2   |   관전 " + spectatorCount + "명   |   "
        + (playing ? "게임 중" : "대기 중");
  }
}
