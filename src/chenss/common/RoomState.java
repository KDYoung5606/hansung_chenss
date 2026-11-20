// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 방 하나의 현재 모습 전체. 방에 변화가 생기면 서버가 방 안 모두에게 보낸다
// (자리, 준비 상태, 관전자 명단, 진행 여부, 차례, 지금까지의 수 기록)
public class RoomState implements Serializable {
  private static final long serialVersionUID = 1L;

  private final int id;
  private final String name;
  private final String hostName;
  private final String whiteName;
  private final String blackName;
  private final boolean whiteReady;
  private final boolean blackReady;
  private final String[] spectators;
  private final boolean playing;
  private final PieceColor turn;
  private final MoveRecord[] history;

  public RoomState(int id, String name, String hostName, String whiteName, String blackName,
      boolean whiteReady, boolean blackReady, String[] spectators, boolean playing,
      PieceColor turn, MoveRecord[] history) {
    this.id = id;
    this.name = name;
    this.hostName = hostName;
    this.whiteName = whiteName;
    this.blackName = blackName;
    this.whiteReady = whiteReady;
    this.blackReady = blackReady;
    this.spectators = spectators;
    this.playing = playing;
    this.turn = turn;
    this.history = history;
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

  public String getWhiteName() {
    return whiteName;
  }

  public String getBlackName() {
    return blackName;
  }

  public boolean isWhiteReady() {
    return whiteReady;
  }

  public boolean isBlackReady() {
    return blackReady;
  }

  public String[] getSpectators() {
    return spectators;
  }

  public boolean isPlaying() {
    return playing;
  }

  public PieceColor getTurn() {
    return turn;
  }

  public MoveRecord[] getHistory() {
    return history;
  }

  // 이 이름이 앉아 있는 색. 선수가 아니면 null
  public PieceColor colorOf(String userName) {
    if (userName != null && userName.equals(whiteName)) {
      return PieceColor.WHITE;
    }
    if (userName != null && userName.equals(blackName)) {
      return PieceColor.BLACK;
    }
    return null;
  }
}
