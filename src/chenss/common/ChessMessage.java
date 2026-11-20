// 2271323 김동영
package chenss.common;

import java.io.ObjectInputFilter;
import java.io.Serializable;

// 객체 스트림으로 주고받는 메시지. 종류(type)에 해당하는 필드만 채우고, 나머지는 null/0이다
public class ChessMessage implements Serializable {
  private static final long serialVersionUID = 1L;

  // 받은 객체를 만들기 전에 클래스를 검사하는 허용 목록. 상대(서버/클라이언트)가 임의 클래스를 보내도 거부된다
  // maxbytes/maxrefs는 연결 전체의 누적값이라 오래 접속하면 끊기므로 쓰지 않는다
  public static final ObjectInputFilter INPUT_FILTER = ObjectInputFilter.Config.createFilter(
      "chenss.common.*;java.lang.Enum;java.lang.String;maxdepth=10;maxarray=1000;!*");

  // 아래 필드는 정적 팩토리 메서드에서만 채우고, 밖에서는 읽기만 한다
  private MessageType type;
  private PieceColor color;
  private Move move;
  private String text;
  private int roomId;
  private int moveCount;
  private Role role;
  private RoomInfo[] rooms;
  private RoomState state;
  private GameEndReason reason;
  private MissionInfo mission;
  private ErrorCode error;

  private ChessMessage() {
  }

  private static ChessMessage of(MessageType type) {
    ChessMessage message = new ChessMessage();
    message.type = type;
    return message;
  }

  private static ChessMessage ofText(MessageType type, String text) {
    ChessMessage message = of(type);
    message.text = text;
    return message;
  }

  // ---------- 클라이언트 -> 서버 ----------

  public static ChessMessage login(String name) {
    return ofText(MessageType.LOGIN, name);
  }

  public static ChessMessage createRoom() {
    return of(MessageType.CREATE_ROOM);
  }

  public static ChessMessage joinRoom(int roomId, Role role) {
    ChessMessage message = of(MessageType.JOIN_ROOM);
    message.roomId = roomId;
    message.role = role;
    return message;
  }

  public static ChessMessage sit() {
    return of(MessageType.SIT);
  }

  public static ChessMessage ready() {
    return of(MessageType.READY);
  }

  public static ChessMessage startGame() {
    return of(MessageType.START_GAME);
  }

  public static ChessMessage leaveRoom() {
    return of(MessageType.LEAVE_ROOM);
  }

  public static ChessMessage resign() {
    return of(MessageType.RESIGN);
  }

  public static ChessMessage move(Move move) {
    ChessMessage message = of(MessageType.MOVE);
    message.move = move;
    return message;
  }

  public static ChessMessage missionAnswer(String answer) {
    return ofText(MessageType.MISSION_ANSWER, answer);
  }

  public static ChessMessage forkRoom(int moveCount) {
    ChessMessage message = of(MessageType.FORK_ROOM);
    message.moveCount = moveCount;
    return message;
  }

  public static ChessMessage chat(String text) {
    return ofText(MessageType.CHAT, text);
  }

  // ---------- 서버 -> 클라이언트 ----------

  public static ChessMessage loginOk(String name) {
    return ofText(MessageType.LOGIN_OK, name);
  }

  public static ChessMessage error(ErrorCode error, String text) {
    ChessMessage message = ofText(MessageType.ERROR, text);
    message.error = error;
    return message;
  }

  public static ChessMessage roomList(RoomInfo[] rooms) {
    ChessMessage message = of(MessageType.ROOM_LIST);
    message.rooms = rooms;
    return message;
  }

  public static ChessMessage roomState(RoomState state) {
    ChessMessage message = of(MessageType.ROOM_STATE);
    message.state = state;
    return message;
  }

  public static ChessMessage lobby() {
    return of(MessageType.LOBBY);
  }

  public static ChessMessage gameOver(PieceColor winner, GameEndReason reason) {
    ChessMessage message = of(MessageType.GAME_OVER);
    message.color = winner;
    message.reason = reason;
    return message;
  }

  public static ChessMessage missionStart(MissionInfo mission) {
    ChessMessage message = of(MessageType.MISSION_START);
    message.mission = mission;
    return message;
  }

  // winner가 null이면 승자 없음(시간 초과)
  public static ChessMessage missionResult(PieceColor winner, String text) {
    ChessMessage message = ofText(MessageType.MISSION_RESULT, text);
    message.color = winner;
    return message;
  }

  public static ChessMessage system(String text) {
    return ofText(MessageType.SYSTEM, text);
  }

  // ---------- 읽기 ----------

  public MessageType getType() {
    return type;
  }

  public PieceColor getColor() {
    return color;
  }

  public Move getMove() {
    return move;
  }

  public String getText() {
    return text;
  }

  public int getRoomId() {
    return roomId;
  }

  public int getMoveCount() {
    return moveCount;
  }

  public Role getRole() {
    return role;
  }

  public RoomInfo[] getRooms() {
    return rooms;
  }

  public RoomState getState() {
    return state;
  }

  public GameEndReason getReason() {
    return reason;
  }

  public MissionInfo getMission() {
    return mission;
  }

  public ErrorCode getError() {
    return error;
  }
}
