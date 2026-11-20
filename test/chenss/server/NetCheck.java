// 2271323 김동영
package chenss.server;

import chenss.client.ServerConnection;
import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.GameEndReason;
import chenss.common.MessageType;
import chenss.common.Move;
import chenss.common.PieceColor;
import chenss.common.Role;
import chenss.common.RoomState;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

// 서버-클라이언트 통신 확인용. 서버 창이 뜨므로 화면이 있는 환경에서 실행. 마지막에 "OK"가 나오면 통과
public class NetCheck {

  private static class Client implements ServerConnection.MessageListener {
    final LinkedBlockingQueue<ChessMessage> received = new LinkedBlockingQueue<>();
    final ServerConnection connection = new ServerConnection(this);

    @Override
    public void onMessage(ChessMessage message) {
      received.add(message);
    }

    @Override
    public void onDisconnected() {
    }

    void send(ChessMessage message) {
      connection.send(message);
    }

    // 조건에 맞는 메시지가 올 때까지 기다린다 (그 전에 온 다른 메시지는 버림). 시간 안에 안 오면 null
    ChessMessage await(Predicate<ChessMessage> condition, long millis) throws InterruptedException {
      long end = System.currentTimeMillis() + millis;
      while (true) {
        long left = end - System.currentTimeMillis();
        if (left <= 0) {
          return null;
        }
        ChessMessage m = received.poll(left, TimeUnit.MILLISECONDS);
        if (m != null && condition.test(m)) {
          return m;
        }
      }
    }

    ChessMessage await(MessageType type, long millis) throws InterruptedException {
      return await(m -> m.getType() == type, millis);
    }

    ChessMessage awaitError(ErrorCode code) throws InterruptedException {
      return await(m -> m.getType() == MessageType.ERROR && m.getError() == code, 2000);
    }

    // 조건에 맞는 방 상태를 기다려 돌려준다. 안 오면 null
    RoomState awaitState(Predicate<RoomState> condition) throws InterruptedException {
      ChessMessage m = await(x -> x.getType() == MessageType.ROOM_STATE && condition.test(x.getState()), 2000);
      return m == null ? null : m.getState();
    }

    // 방이 count개인 방 목록이 올 때까지 기다린다
    ChessMessage awaitRooms(int count) throws InterruptedException {
      return await(m -> m.getType() == MessageType.ROOM_LIST && m.getRooms().length == count, 2000);
    }
  }

  private static void check(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }

  // 접속하고 name으로 로그인까지 끝낸 클라이언트
  private static Client connect(int port, String name) throws Exception {
    Client client = new Client();
    client.connection.connect("localhost", port);
    client.send(ChessMessage.login(name));
    check(client.await(MessageType.LOGIN_OK, 2000) != null, name + " 로그인 성공");
    return client;
  }

  public static void main(String[] args) throws Exception {
    int port = 54399;
    ChessServer server = new ChessServer(port);
    server.runServer();
    Thread.sleep(500);

    // ===== 1단계: 로그인 (이름 규칙, 로그인 전 요청 거절, 중복 이름 거절, 나가면 이름 반납) =====
    Client a = connect(port, "alice");
    Client x = new Client();
    x.connection.connect("localhost", port);
    x.send(ChessMessage.createRoom());
    check(x.awaitError(ErrorCode.NOT_LOGGED_IN) != null, "로그인 전 요청은 거절");
    x.send(ChessMessage.login("   "));
    check(x.awaitError(ErrorCode.NAME_INVALID) != null, "공백만 있는 이름은 거절");
    x.send(ChessMessage.login("12345678901"));
    check(x.awaitError(ErrorCode.NAME_INVALID) != null, "11자 이름은 거절");
    x.send(ChessMessage.login("ALICE"));
    check(x.awaitError(ErrorCode.NAME_TAKEN) != null, "이미 접속 중인 이름은 거절 (대소문자 무시)");
    x.send(ChessMessage.login("xavier"));
    check(x.await(MessageType.LOGIN_OK, 2000) != null, "다른 이름으로 다시 입력하면 성공");
    x.connection.disconnect();
    Thread.sleep(300);
    Client y = connect(port, "xavier");
    y.connection.disconnect();

    // ===== 2단계: 방 만들기, 선수 입장, 준비, 시작 =====
    check(a.awaitRooms(0) != null, "로그인하면 빈 방 목록");
    a.send(ChessMessage.createRoom());
    RoomState s = a.awaitState(st -> true);
    check(s != null && s.colorOf("alice") == PieceColor.WHITE && "alice".equals(s.getHostName()) && !s.isPlaying(),
        "방을 만든 사람은 WHITE 선수이자 방장");
    int roomId = s.getId();

    Client b = connect(port, "bob");
    ChessMessage list = b.awaitRooms(1);
    check(list != null && list.getRooms()[0].hasOpenSeat(), "빈 자리가 있는 방이 목록에 보임");
    b.send(ChessMessage.joinRoom(roomId, Role.PLAYER));
    check(b.awaitState(st -> "bob".equals(st.getBlackName())) != null, "선수로 입장하면 BLACK");

    a.send(ChessMessage.startGame());
    check(a.awaitError(ErrorCode.NOT_ALLOWED) != null, "상대가 준비하기 전에는 시작 불가");
    b.send(ChessMessage.startGame());
    check(b.awaitError(ErrorCode.NOT_ALLOWED) != null, "방장이 아니면 시작 불가");
    b.send(ChessMessage.move(new Move(1, 4, 3, 4)));
    check(b.awaitError(ErrorCode.NOT_ALLOWED) != null, "게임 시작 전에는 이동 불가");
    a.send(ChessMessage.ready());
    check(a.awaitError(ErrorCode.NOT_ALLOWED) != null, "방장은 준비할 필요 없음");

    b.send(ChessMessage.ready());
    check(a.awaitState(st -> st.isBlackReady()) != null, "준비 상태가 방 전체에 전달");
    a.send(ChessMessage.startGame());
    check(a.awaitState(st -> st.isPlaying()) != null && b.awaitState(st -> st.isPlaying()) != null,
        "방장이 시작하면 양쪽 게임 시작");

    // ===== 관전: 게임 중에도 입장 가능, 선수는 불가, 관전자는 이동 불가 =====
    Client c = connect(port, "carol");
    ChessMessage full = c.awaitRooms(1);
    check(full != null && full.getRooms()[0].isPlaying() && !full.getRooms()[0].hasOpenSeat(), "게임 중인 방으로 표시");
    c.send(ChessMessage.joinRoom(roomId, Role.PLAYER));
    check(c.awaitError(ErrorCode.SEAT_UNAVAILABLE) != null, "게임 중인 방에는 선수로 입장 불가");
    c.send(ChessMessage.joinRoom(roomId, Role.SPECTATOR));
    s = c.awaitState(st -> st.getSpectators().length == 1);
    check(s != null && s.colorOf("carol") == null && s.isPlaying(), "게임 중에도 관전으로 입장");
    check(a.awaitState(st -> st.getSpectators().length == 1) != null, "관전자 입장이 선수에게도 전달");
    c.send(ChessMessage.move(new Move(6, 4, 4, 4)));
    check(c.awaitError(ErrorCode.NOT_ALLOWED) != null, "관전자는 이동 불가");
    c.send(ChessMessage.sit());
    check(c.awaitError(ErrorCode.SEAT_UNAVAILABLE) != null, "자리가 없으면 참여 불가");

    // ===== 이동: 방 상태(수 기록 포함)가 관전자에게도 전달 =====
    b.send(ChessMessage.move(new Move(1, 4, 3, 4)));
    check(b.awaitError(ErrorCode.INVALID_MOVE) != null, "차례가 아니면 거부");
    a.send(ChessMessage.move(new Move(6, 4, 4, 4)));
    s = c.awaitState(st -> st.getHistory().length == 1);
    check(s != null && s.getTurn() == PieceColor.BLACK, "관전자도 이동을 봄");
    c.send(ChessMessage.chat("hi"));
    check("carol : hi".equals(a.await(MessageType.CHAT, 2000).getText()), "관전자 채팅이 선수에게 전달");

    // ===== 찬스 미션: 선수에게만 창이 뜬다 =====
    GameRoom.missionSeconds = 1;
    server.findRoom(roomId).setHiddenSquare(3, 3);
    b.send(ChessMessage.move(new Move(1, 3, 3, 3)));
    check(a.await(MessageType.MISSION_START, 2000) != null, "WHITE에게 미션 시작");
    check(b.await(MessageType.MISSION_START, 2000) != null, "BLACK에게 미션 시작");
    check(c.await(MessageType.MISSION_START, 500) == null, "관전자에게는 미션 창이 가지 않음");
    ChessMessage timeout = a.await(MessageType.MISSION_RESULT, 3000);
    check(timeout != null && timeout.getColor() == null, "시간 초과면 승자 없음");
    check(b.await(MessageType.MISSION_RESULT, 2000) != null, "양쪽에 결과 전달");

    GameRoom.missionSeconds = 20;
    server.findRoom(roomId).setHiddenSquare(4, 3);
    a.send(ChessMessage.move(new Move(6, 3, 4, 3)));
    ChessMessage mission = a.await(MessageType.MISSION_START, 2000);
    check(mission != null && b.await(MessageType.MISSION_START, 2000) != null, "두 번째 미션 시작");
    b.send(ChessMessage.move(new Move(1, 4, 3, 4)));
    check(b.awaitError(ErrorCode.MISSION_IN_PROGRESS) != null, "미션 중 이동은 거부");
    b.send(ChessMessage.missionAnswer("1"));
    check(b.awaitError(ErrorCode.WRONG_ANSWER) != null, "오답이면 WRONG_ANSWER");
    String[] parts = mission.getMission().getPrompt().split(" ");
    a.send(ChessMessage.missionAnswer("" + (Integer.parseInt(parts[0]) + Integer.parseInt(parts[2]))));
    ChessMessage won = a.await(MessageType.MISSION_RESULT, 2000);
    check(won != null && won.getColor() == PieceColor.WHITE, "먼저 맞힌 WHITE가 승자");
    check(b.await(MessageType.MISSION_RESULT, 2000) != null, "BLACK에게도 결과 전달");

    // 한 번 더 이동: BLACK이 두 번 연달아 둘 수 있다
    server.findRoom(roomId).grantExtraMove(PieceColor.BLACK);
    b.send(ChessMessage.move(new Move(1, 4, 3, 4)));
    s = a.awaitState(st -> st.getHistory().length == 4);
    check(s != null && s.getTurn() == PieceColor.BLACK, "한 번 더 이동 효과로 차례 유지");
    b.send(ChessMessage.move(new Move(0, 6, 2, 5)));
    s = a.awaitState(st -> st.getHistory().length == 5);
    check(s != null && s.getTurn() == PieceColor.WHITE, "효과는 한 번만");

    // ===== 3단계: 관전자가 수 기록의 한 시점에서 새 방 만들기 (분기) =====
    b.send(ChessMessage.forkRoom(3));
    check(b.awaitError(ErrorCode.NOT_ALLOWED) != null, "선수는 새 방을 만들 수 없음");
    c.send(ChessMessage.forkRoom(99));
    check(c.awaitError(ErrorCode.NOT_ALLOWED) != null, "없는 수에서는 새 방 불가");
    c.send(ChessMessage.forkRoom(3));
    RoomState fork = c.awaitState(st -> st.getId() != roomId);
    check(fork != null && fork.getHistory().length == 3 && !fork.isPlaying() && fork.getName().contains("분기")
        && "carol".equals(fork.getHostName()) && fork.getTurn() == PieceColor.BLACK, "3수 시점의 판으로 새 방 생성");
    check(a.awaitState(st -> st.getSpectators().length == 0) != null, "원래 방은 계속 진행되고 관전자만 줄어듦");

    Client d = connect(port, "dave");
    check(d.awaitRooms(2) != null, "분기한 방이 대기방 목록에 보임");
    d.send(ChessMessage.joinRoom(fork.getId(), Role.PLAYER));
    check(d.awaitState(st -> "dave".equals(st.getBlackName())) != null, "분기한 방에 선수로 입장");
    d.send(ChessMessage.ready());
    check(c.awaitState(st -> st.isBlackReady()) != null, "준비");
    c.send(ChessMessage.startGame());
    RoomState started = d.awaitState(st -> st.isPlaying());
    check(started != null && started.getHistory().length == 3 && started.getTurn() == PieceColor.BLACK,
        "분기한 방은 가져온 판(3수)에서 시작");
    d.send(ChessMessage.move(new Move(1, 4, 3, 4)));
    check(c.awaitState(st -> st.getHistory().length == 4) != null, "분기한 방에서 게임 진행");

    // ===== 항복: 방은 그대로 남고 관전자에게도 결과가 전달 =====
    Client e = connect(port, "ellen");
    check(e.awaitRooms(2) != null, "목록에 방 2개");
    e.send(ChessMessage.joinRoom(roomId, Role.SPECTATOR));
    check(e.awaitState(st -> st.getSpectators().length == 1) != null, "관전자 입장");
    b.send(ChessMessage.resign());
    ChessMessage over = a.await(MessageType.GAME_OVER, 2000);
    check(over != null && over.getColor() == PieceColor.WHITE && over.getReason() == GameEndReason.RESIGN,
        "BLACK 항복 -> WHITE 승리");
    check(e.await(MessageType.GAME_OVER, 2000) != null, "관전자에게도 종료 알림");
    s = a.awaitState(st -> !st.isPlaying() && st.getHistory().length == 5);
    check(s != null && s.getHostName() != null, "게임이 끝나도 방은 그대로, 마지막 판 유지");

    // 관전 -> 참여: 자리가 비면 앉을 수 있다
    e.send(ChessMessage.sit());
    check(e.awaitError(ErrorCode.SEAT_UNAVAILABLE) != null, "자리가 모두 찼으면 참여 불가");
    b.send(ChessMessage.leaveRoom());
    check(b.await(MessageType.LOBBY, 2000) != null, "방 나가기 -> 대기방");
    check(e.awaitState(st -> st.getBlackName() == null) != null, "나간 자리가 빔");
    e.send(ChessMessage.sit());
    check(a.awaitState(st -> "ellen".equals(st.getBlackName())) != null, "관전자가 빈 자리에 참여");

    // 게임 중 방장이 나가면 상대가 이기고, 방장이 넘어간다
    e.send(ChessMessage.ready());
    check(a.awaitState(st -> st.isBlackReady()) != null, "준비");
    a.send(ChessMessage.startGame());
    check(e.awaitState(st -> st.isPlaying()) != null, "다시 시작");
    a.send(ChessMessage.leaveRoom());
    ChessMessage left = e.await(MessageType.GAME_OVER, 2000);
    check(left != null && left.getColor() == PieceColor.BLACK && left.getReason() == GameEndReason.LEAVE, "상대가 나가면 승리");
    check(a.await(MessageType.LOBBY, 2000) != null, "나간 사람은 대기방으로");
    check(e.awaitState(st -> "ellen".equals(st.getHostName()) && !st.isPlaying()) != null, "방장이 남은 사람에게 넘어감");

    // 접속이 끊겨도 같은 처리
    d.connection.disconnect();
    ChessMessage dropped = c.await(MessageType.GAME_OVER, 2000);
    check(dropped != null && dropped.getColor() == PieceColor.WHITE && dropped.getReason() == GameEndReason.LEAVE,
        "접속이 끊기면 상대 승리");

    // 모두 나가면 방이 사라진다
    c.send(ChessMessage.leaveRoom());
    e.send(ChessMessage.leaveRoom());
    check(a.awaitRooms(0) != null, "빈 방은 삭제");

    // ===== 허용 목록에 없는 클래스(ArrayList)를 보내면 서버는 읽기를 거부하고 연결을 닫는다 =====
    java.net.Socket raw = new java.net.Socket("localhost", port);
    java.io.ObjectOutputStream rawOut = new java.io.ObjectOutputStream(raw.getOutputStream());
    rawOut.flush();
    raw.setSoTimeout(2000);
    try {
      rawOut.writeObject(new java.util.ArrayList<String>());
      rawOut.flush();
      while (raw.getInputStream().read() != -1) {
        // 연결이 닫히면 끝난다
      }
    } catch (java.net.SocketTimeoutException ex) {
      throw new AssertionError("허용되지 않은 객체를 보냈는데 연결이 닫히지 않음");
    } catch (java.io.IOException ex) {
      // 서버가 연결을 닫아 쓰기/읽기가 끊긴 것 = 기대한 동작
    }
    raw.close();

    System.out.println("OK");
    System.exit(0);
  }
}
