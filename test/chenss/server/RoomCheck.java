// 2271323 김동영
package chenss.server;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.MessageType;
import chenss.common.PieceType;
import chenss.common.Side;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

// 방 만들기 / 방 목록 / 방 입장 / 채팅 / 방 나가기 확인용. 서버 창이 뜨므로 화면이 있는 환경에서 실행. 마지막에 "OK"가 나오면 통과
public class RoomCheck {

    // 테스트용 클라이언트: 서버가 보낸 메시지를 받는 대로 큐에 쌓는다
    private static class Client {
        final Socket socket;
        final ObjectOutputStream out;
        final LinkedBlockingQueue<ChessMessage> received = new LinkedBlockingQueue<>();

        Client(int port) throws Exception {
            socket = new Socket("localhost", port);
            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            final ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
            Thread reader = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        while (true) {
                            received.add((ChessMessage) in.readObject());
                        }
                    } catch (Exception e) {
                        // 연결이 닫히면 끝
                    }
                }
            });
            reader.setDaemon(true);
            reader.start();
        }

        void send(ChessMessage message) throws Exception {
            out.writeObject(message);
            out.flush();
        }

        // 조건에 맞는 메시지가 올 때까지 기다린다 (그 전에 온 다른 메시지는 버림). 2초 안에 안 오면 null
        ChessMessage await(Predicate<ChessMessage> condition) throws Exception {
            return await(condition, 2000);
        }

        ChessMessage await(Predicate<ChessMessage> condition, long millis) throws Exception {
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

        ChessMessage await(MessageType type) throws Exception {
            return await(m -> m.getType() == type);
        }

        ChessMessage await(MessageType type, long millis) throws Exception {
            return await(m -> m.getType() == type, millis);
        }

        // 방이 count개인 방 목록이 올 때까지 기다린다
        ChessMessage awaitRooms(int count) throws Exception {
            return await(m -> m.getType() == MessageType.ROOM_LIST && m.getRooms().length == count);
        }

        void close() throws Exception {
            socket.close();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Client login(int port, String name) throws Exception {
        Client client = new Client(port);
        client.send(ChessMessage.login(name));
        check(client.await(MessageType.LOGIN_OK) != null, name + " 로그인");
        return client;
    }

    public static void main(String[] args) throws Exception {
        int port = 54399;
        ChessServer server = new ChessServer(port);
        server.setTurnSeconds(600);
        server.setEventsEnabled(false); // 이 점검은 이동을 많이 하므로 3수마다 열리는 이벤트는 끈다 (EventCheck에서 확인)
        server.runServer();
        Thread.sleep(500);

        // 로그인하지 않고 방을 만들 수 없다
        Client anonymous = new Client(port);
        anonymous.send(ChessMessage.createRoom());
        ChessMessage notLoggedIn = anonymous.await(MessageType.ERROR);
        check(notLoggedIn != null && notLoggedIn.getError() == ErrorCode.NOT_LOGGED_IN, "로그인 전 방 만들기는 거절");
        anonymous.close();

        // 로그인하면 방 목록(방 0개)을 받는다
        Client a = login(port, "alice");
        check(a.awaitRooms(0) != null, "로그인하면 방 목록을 받음");
        Client b = login(port, "bob");
        check(b.awaitRooms(0) != null, "다른 사용자도 방 목록을 받음");
        Client c = login(port, "carol");
        check(c.awaitRooms(0) != null, "세 번째 사용자도 방 목록을 받음");

        // 방을 만들면 만든 사람은 방장으로 들어가고, 대기방에 있는 사람들의 목록이 갱신된다
        a.send(ChessMessage.createRoom());
        ChessMessage entered = a.await(MessageType.ROOM_STATE);
        check(entered != null && entered.getRoom().getId() == 1 && "alice".equals(entered.getRoom().getHostName())
                && entered.getRoom().getMemberCount() == 1, "방을 만들면 방장으로 들어감");
        check(b.awaitRooms(1) != null, "대기방의 다른 사람이 새 방을 목록에서 봄");
        check(c.awaitRooms(1) != null, "다른 대기방 사람도 새 방을 목록에서 봄");

        // 이미 방에 있으면 또 만들거나 입장할 수 없고, 방에 없으면 나갈 수 없다
        a.send(ChessMessage.createRoom());
        ChessMessage already = a.await(MessageType.ERROR);
        check(already != null && already.getError() == ErrorCode.ROOM_UNAVAILABLE, "이미 방에 있으면 새 방 불가");
        b.send(ChessMessage.leaveRoom());
        ChessMessage notInRoom = b.await(MessageType.ERROR);
        check(notInRoom != null && notInRoom.getError() == ErrorCode.ROOM_UNAVAILABLE, "방에 없으면 나가기 불가");

        // 없는 방에는 입장할 수 없다
        b.send(ChessMessage.joinRoom(99));
        ChessMessage noRoom = b.await(MessageType.ERROR);
        check(noRoom != null && noRoom.getError() == ErrorCode.ROOM_UNAVAILABLE, "없는 방 입장은 거절");

        // 방에 입장하면 입장 안내와 방 정보(참가자 2명)가 방 안 모두에게 가고, 목록의 인원도 갱신된다
        b.send(ChessMessage.joinRoom(1));
        ChessMessage bState = b.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getMemberCount() == 2);
        check(bState != null && bState.getRoom().getMemberNames()[0].equals("alice")
                && bState.getRoom().getMemberNames()[1].equals("bob"), "입장한 사람이 참가자 목록을 받음");
        ChessMessage notice = a.await(MessageType.SYSTEM);
        check(notice != null && notice.getText().contains("bob"), "방 안 사람이 입장 안내를 받음");
        check(a.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getMemberCount() == 2) != null,
                "방 안 사람이 갱신된 방 정보를 받음");
        ChessMessage updated = c.await(m -> m.getType() == MessageType.ROOM_LIST && m.getRooms().length == 1
                && m.getRooms()[0].getMemberCount() == 2);
        check(updated != null, "대기방 사람의 목록에 인원이 2명으로 갱신됨");

        // 이미 방에 있으면 다시 입장할 수 없다
        b.send(ChessMessage.joinRoom(1));
        ChessMessage again = b.await(MessageType.ERROR);
        check(again != null && again.getError() == ErrorCode.ROOM_UNAVAILABLE, "이미 방에 있으면 입장 불가");

        // 채팅은 같은 방 사람들에게 "이름 : 내용"으로 전달되고, 방 밖(대기방)에서는 할 수 없다
        b.send(ChessMessage.chat("hi"));
        ChessMessage toAlice = a.await(MessageType.CHAT);
        ChessMessage toBob = b.await(MessageType.CHAT);
        check(toAlice != null && "bob : hi".equals(toAlice.getText()), "같은 방 사람이 채팅을 받음");
        check(toBob != null && "bob : hi".equals(toBob.getText()), "보낸 사람도 자기 채팅을 받음");
        c.send(ChessMessage.chat("들려요?"));
        ChessMessage lobbyChat = c.await(MessageType.ERROR);
        check(lobbyChat != null && lobbyChat.getError() == ErrorCode.ROOM_UNAVAILABLE, "대기방에서는 채팅 불가");
        b.send(ChessMessage.chat("   "));
        check(a.await(MessageType.CHAT) == null, "공백만 있는 채팅은 전달되지 않음");

        // 방장이 나가면 남은 사람에게 퇴장 안내가 가고, 방장이 넘어간다
        a.send(ChessMessage.leaveRoom());
        check(a.await(MessageType.LOBBY) != null, "나가면 대기방으로");
        ChessMessage leftNotice = b.await(MessageType.SYSTEM);
        check(leftNotice != null && leftNotice.getText().contains("alice"), "남은 사람이 퇴장 안내를 받음");
        ChessMessage hostChanged = b.await(MessageType.ROOM_STATE);
        check(hostChanged != null && "bob".equals(hostChanged.getRoom().getHostName())
                && hostChanged.getRoom().getMemberCount() == 1, "방장이 남은 사람에게 넘어감");

        // 마지막 사람이 나가면 방이 사라진다
        b.send(ChessMessage.leaveRoom());
        check(b.await(MessageType.LOBBY) != null, "마지막 사람도 대기방으로");
        check(c.awaitRooms(0) != null, "빈 방은 목록에서 사라짐");

        // 두 번째 방은 번호가 이어지고, 방 안에서 접속이 끊겨도 정리된다 (남은 사람은 방장이 됨)
        a.send(ChessMessage.createRoom());
        ChessMessage second = a.await(MessageType.ROOM_STATE);
        check(second != null && second.getRoom().getId() == 2, "두 번째 방은 번호 2");
        c.send(ChessMessage.joinRoom(2));
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getMemberCount() == 2) != null,
                "대기방에 있던 사람이 입장");
        a.close();
        ChessMessage afterDrop = c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getMemberCount() == 1);
        check(afterDrop != null && "carol".equals(afterDrop.getRoom().getHostName()), "접속이 끊겨도 남은 사람이 방장이 됨");

        // 게임: 방장(carol)이 백, 상대(bob)가 흑. 두 명이 아니거나 방장이 아니면 시작할 수 없다
        b.send(ChessMessage.startGame());
        ChessMessage notInGame = b.await(MessageType.ERROR);
        check(notInGame != null && notInGame.getError() == ErrorCode.ROOM_UNAVAILABLE, "방 밖에서는 게임 시작 불가");
        c.send(ChessMessage.startGame());
        ChessMessage alone = c.await(MessageType.ERROR);
        check(alone != null && alone.getError() == ErrorCode.CANNOT_START, "혼자서는 게임 시작 불가");

        b.send(ChessMessage.joinRoom(2));
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getMemberCount() == 2) != null, "bob 입장");

        // 준비: 상대가 준비해야 방장이 시작할 수 있다. 방장은 준비할 수 없고, 준비는 취소할 수 있다
        c.send(ChessMessage.startGame());
        ChessMessage notReady = c.await(MessageType.ERROR);
        check(notReady != null && notReady.getError() == ErrorCode.CANNOT_START, "상대가 준비하지 않으면 시작 불가");
        c.send(ChessMessage.ready());
        ChessMessage hostReady = c.await(MessageType.ERROR);
        check(hostReady != null && hostReady.getError() == ErrorCode.CANNOT_START, "방장은 준비할 수 없음");
        b.send(ChessMessage.ready());
        ChessMessage readyOn = c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady());
        check(readyOn != null, "준비하면 방장도 준비 상태를 받음");
        check(b.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady()) != null, "준비한 사람도 상태를 받음");
        b.send(ChessMessage.ready());
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && !m.getRoom().isGuestReady()) != null, "준비를 취소할 수 있음");
        b.send(ChessMessage.startGame());
        check(b.await(MessageType.ERROR) != null, "방장이 아니면 시작 불가");
        b.send(ChessMessage.ready());
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady()) != null, "다시 준비");

        // 시작: 3, 2, 1 카운트다운 뒤에 게임이 시작된다. 카운트다운과 게임 중에는 나갈 수 없다
        c.send(ChessMessage.startGame());
        ChessMessage three = c.await(MessageType.COUNTDOWN);
        check(three != null && three.getSeconds() == 3, "카운트다운 3");
        check(b.await(m -> m.getType() == MessageType.COUNTDOWN && m.getSeconds() == 3) != null, "상대도 카운트다운을 받음");
        b.send(ChessMessage.leaveRoom());
        ChessMessage noLeave = b.await(MessageType.ERROR);
        check(noLeave != null && noLeave.getError() == ErrorCode.GAME_IN_PROGRESS, "카운트다운 중에는 나갈 수 없음");
        b.send(ChessMessage.ready());
        ChessMessage noCancel = b.await(MessageType.ERROR);
        check(noCancel != null && noCancel.getError() == ErrorCode.GAME_IN_PROGRESS, "카운트다운 중에는 준비를 취소할 수 없음");
        check(c.await(m -> m.getType() == MessageType.COUNTDOWN && m.getSeconds() == 2, 3000) != null, "카운트다운 2");
        check(c.await(m -> m.getType() == MessageType.COUNTDOWN && m.getSeconds() == 1, 3000) != null, "카운트다운 1");
        ChessMessage whiteStart = c.await(MessageType.GAME_START, 3000);
        ChessMessage blackStart = b.await(MessageType.GAME_START, 3000);
        check(whiteStart != null && whiteStart.getSide() == Side.WHITE, "방장이 백");
        check(blackStart != null && blackStart.getSide() == Side.BLACK, "상대가 흑");
        check(whiteStart.getBoard().get(52).getType() == PieceType.PAWN, "시작 판이 전달됨");
        c.send(ChessMessage.startGame());
        check(c.await(MessageType.ERROR) != null, "게임 중에는 다시 시작 불가");
        c.send(ChessMessage.leaveRoom());
        ChessMessage noLeaveInGame = c.await(MessageType.ERROR);
        check(noLeaveInGame != null && noLeaveInGame.getError() == ErrorCode.GAME_IN_PROGRESS, "게임 중에는 나갈 수 없음");

        // 차례와 이동 규칙: 흑이 먼저 둘 수 없고, 갈 수 없는 칸으로는 못 가고, 되면 두 사람에게 같은 판이 간다
        b.send(ChessMessage.move(12, 28));
        ChessMessage wrongTurn = b.await(MessageType.ERROR);
        check(wrongTurn != null && wrongTurn.getError() == ErrorCode.NOT_YOUR_TURN, "흑은 먼저 둘 수 없음");
        c.send(ChessMessage.move(52, 20));
        ChessMessage invalid = c.await(MessageType.ERROR);
        check(invalid != null && invalid.getError() == ErrorCode.INVALID_MOVE, "폰이 3칸 갈 수 없음");
        c.send(ChessMessage.move(52, 36));
        ChessMessage seenByWhite = c.await(MessageType.MOVE);
        ChessMessage seenByBlack = b.await(MessageType.MOVE);
        check(seenByWhite != null && seenByWhite.getSide() == Side.BLACK && seenByWhite.getBoard().get(36) != null
                && seenByWhite.getBoard().get(52) == null, "이동한 판과 다음 차례(흑)가 전달됨");
        check(seenByBlack != null && seenByBlack.getBoard().get(36) != null, "상대에게도 같은 판이 전달됨");

        // 킹 잡기: e5, 퀸 h5, 나이트 c6, 퀸 f7 잡기, 아무 수, 퀸 e8 잡기(킹)
        b.send(ChessMessage.move(12, 28));
        check(c.await(MessageType.MOVE) != null, "흑 e5");
        c.send(ChessMessage.move(59, 31));
        check(b.await(m -> m.getType() == MessageType.MOVE && m.getSide() == Side.BLACK) != null, "백 퀸 h5");
        b.send(ChessMessage.move(1, 18));
        check(c.await(m -> m.getType() == MessageType.MOVE && m.getSide() == Side.WHITE) != null, "흑 나이트 c6");
        c.send(ChessMessage.move(31, 13));
        check(b.await(m -> m.getType() == MessageType.MOVE && m.getSide() == Side.BLACK) != null, "백 퀸이 f7 폰을 잡음");
        b.send(ChessMessage.move(8, 16));
        check(c.await(m -> m.getType() == MessageType.MOVE && m.getSide() == Side.WHITE) != null, "흑 a6");
        c.send(ChessMessage.move(13, 4));
        ChessMessage over = c.await(MessageType.GAME_OVER);
        check(over != null && over.getSide() == Side.WHITE && "킹 포획".equals(over.getText()), "킹을 잡으면 백 승리로 종료");
        check(b.await(MessageType.GAME_OVER) != null, "상대에게도 종료가 전달됨");
        b.send(ChessMessage.move(16, 24));
        ChessMessage afterOver = b.await(MessageType.ERROR);
        check(afterOver != null && afterOver.getError() == ErrorCode.GAME_NOT_STARTED, "종료 뒤에는 이동 불가");
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && !m.getRoom().isGuestReady()) != null, "종료되면 준비가 풀림");

        // 항복: 두 번째 게임은 상대가 다시 준비해야 시작할 수 있다. 항복한 쪽이 지고, 끝나면 나갈 수 있다
        c.send(ChessMessage.startGame());
        check(c.await(MessageType.ERROR) != null, "준비가 풀려서 바로 시작할 수 없음");
        b.send(ChessMessage.resign());
        ChessMessage notPlaying = b.await(MessageType.ERROR);
        check(notPlaying != null && notPlaying.getError() == ErrorCode.GAME_NOT_STARTED, "게임 중이 아니면 항복 불가");
        b.send(ChessMessage.ready());
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady()) != null, "다시 준비");
        c.send(ChessMessage.startGame());
        check(c.await(MessageType.GAME_START, 5000) != null, "두 번째 게임 시작");
        check(b.await(MessageType.GAME_START, 5000) != null, "상대도 두 번째 게임 시작");
        b.send(ChessMessage.resign());
        ChessMessage resigned = c.await(MessageType.GAME_OVER);
        check(resigned != null && resigned.getSide() == Side.WHITE && "항복".equals(resigned.getText()), "항복하면 상대가 이김");
        check(b.await(MessageType.GAME_OVER) != null, "항복한 사람에게도 종료가 전달됨");
        b.send(ChessMessage.leaveRoom());
        check(b.await(MessageType.LOBBY) != null, "게임이 끝나면 나갈 수 있음");

        // 게임 중에 접속이 끊기면 남은 사람의 승리로 끝난다
        b.send(ChessMessage.joinRoom(2));
        check(b.await(MessageType.ROOM_STATE) != null, "bob 재입장");
        b.send(ChessMessage.ready());
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady()) != null, "다시 준비");
        c.send(ChessMessage.startGame());
        check(c.await(MessageType.GAME_START, 5000) != null, "세 번째 게임 시작");
        b.close();
        ChessMessage forfeit = c.await(MessageType.GAME_OVER);
        check(forfeit != null && forfeit.getSide() == Side.WHITE, "상대의 접속이 끊기면 남은 사람이 승리");

        // 카운트다운 중에 접속이 끊기면 시작이 취소되고 대기 상태로 돌아간다
        Client d = login(port, "dave");
        d.send(ChessMessage.joinRoom(2));
        check(d.await(MessageType.ROOM_STATE) != null, "dave 입장");
        d.send(ChessMessage.ready());
        check(c.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady()) != null, "dave 준비");
        c.send(ChessMessage.startGame());
        check(c.await(MessageType.COUNTDOWN) != null, "카운트다운 시작");
        d.close();
        ChessMessage cancelled = c.await(m -> m.getType() == MessageType.COUNTDOWN && m.getSeconds() == 0);
        check(cancelled != null, "카운트다운 중에 나가면 시작이 취소됨");
        check(c.await(MessageType.GAME_START, 4000) == null, "취소된 뒤에는 게임이 시작되지 않음");

        System.out.println("OK");
        System.exit(0);
    }
}
