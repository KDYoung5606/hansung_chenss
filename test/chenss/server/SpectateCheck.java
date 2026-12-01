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

// 관전(중간 입장, 실시간 중계, [관전] 채팅, 미션 중 채팅 차단, 나가기)과 차례 제한 시간 확인용.
// 서버 창이 뜨므로 화면이 있는 환경에서 실행. 마지막에 "OK"가 나오면 통과
public class SpectateCheck {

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

        // 조건에 맞는 메시지가 올 때까지 기다린다 (그 전에 온 다른 메시지는 버림). 시간 안에 안 오면 null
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

        ChessMessage await(Predicate<ChessMessage> condition) throws Exception {
            return await(condition, 3000);
        }

        ChessMessage await(MessageType type) throws Exception {
            return await(m -> m.getType() == type, 3000);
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

    private static int sq(String name) {
        return (8 - (name.charAt(1) - '0')) * 8 + (name.charAt(0) - 'a');
    }

    // 이동을 보내고 상대와 관전자가 같은 이동 결과를 받는지 확인한다
    private static ChessMessage move(Client mover, Client other, Client spectator, String from, String to) throws Exception {
        mover.send(ChessMessage.move(sq(from), sq(to)));
        ChessMessage seen = mover.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == sq(from));
        check(seen != null, from + "에서 " + to + "로 이동");
        check(other.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == sq(from)) != null, "상대도 이동을 받음");
        ChessMessage watched = spectator.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == sq(from));
        check(watched != null && watched.getBoard().get(sq(to)) != null, "관전자도 같은 이동을 받음");
        return seen;
    }

    public static void main(String[] args) throws Exception {
        int port = 54397;
        ChessServer server = new ChessServer(port);
        server.setEventTimes(3, 2, 0); // 미션 3초, 보상 선택 2초, 안내 없음
        server.setTurnSeconds(3);      // 차례 제한 3초
        server.runServer();
        Thread.sleep(500);

        Client white = login(port, "wendy");
        Client black = login(port, "brian");
        Client sam = login(port, "sam");

        white.send(ChessMessage.createRoom());
        check(white.await(MessageType.ROOM_STATE) != null, "방 만들기");
        black.send(ChessMessage.joinRoom(1));
        ChessMessage second = black.await(MessageType.ROOM_STATE);
        check(second != null && second.getRoom().getMemberCount() == 2 && second.getRoom().getSpectatorCount() == 0,
                "두 번째 사람은 선수");
        black.send(ChessMessage.ready());
        check(white.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady()) != null, "준비");

        // 대기 중에 세 번째 사람이 들어오면 관전자
        sam.send(ChessMessage.joinRoom(1));
        ChessMessage samState = sam.await(MessageType.ROOM_STATE);
        check(samState != null && samState.getRoom().getMemberCount() == 2 && samState.getRoom().getSpectatorCount() == 1
                && "sam".equals(samState.getRoom().getSpectatorNames()[0]), "세 번째 사람은 관전자");
        check(samState.getRoom().toString().contains("선수 2/2") && samState.getRoom().toString().contains("관전 1명"), "목록 표시");
        check(white.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getSpectatorCount() == 1) != null,
                "선수도 관전자가 들어온 것을 앎");

        // 관전자는 준비, 시작, 항복, 이동을 할 수 없다
        sam.send(ChessMessage.ready());
        ChessMessage noReady = sam.await(MessageType.ERROR);
        check(noReady != null && noReady.getError() == ErrorCode.CANNOT_START, "관전자는 준비 불가");
        sam.send(ChessMessage.startGame());
        check(sam.await(MessageType.ERROR) != null, "관전자는 시작 불가");

        white.send(ChessMessage.startGame());
        check(white.await(m -> m.getType() == MessageType.GAME_START, 6000) != null, "게임 시작");
        ChessMessage spectateStart = sam.await(m -> m.getType() == MessageType.SPECTATE, 6000);
        check(spectateStart != null && spectateStart.getSide() == Side.WHITE && spectateStart.getSeconds() == 3,
                "게임이 시작되면 관전자도 판과 차례(백)를 받음");
        black.await(m -> m.getType() == MessageType.GAME_START, 6000);

        sam.send(ChessMessage.resign());
        check(sam.await(MessageType.ERROR) != null, "관전자는 항복 불가");
        sam.send(ChessMessage.move(sq("e2"), sq("e4")));
        ChessMessage noMove = sam.await(MessageType.ERROR);
        check(noMove != null && noMove.getError() == ErrorCode.NOT_YOUR_TURN, "관전자는 이동 불가");

        // 이동과 채팅이 관전자에게도 실시간으로 간다. 관전자 채팅에는 [관전]이 붙고 선수들도 본다
        move(white, black, sam, "e2", "e4");
        sam.send(ChessMessage.chat("폰 앞으로"));
        ChessMessage watchChat = white.await(MessageType.CHAT);
        check(watchChat != null && "[관전] sam : 폰 앞으로".equals(watchChat.getText()), "선수가 관전자 채팅을 [관전]과 함께 받음");
        check(black.await(MessageType.CHAT) != null, "상대 선수도 받음");
        white.send(ChessMessage.chat("고마워요"));
        ChessMessage toSam = sam.await(m -> m.getType() == MessageType.CHAT && m.getText().startsWith("wendy"));
        check(toSam != null, "관전자도 선수 채팅을 받음");
        move(black, white, sam, "e7", "e5");

        // 3수가 되면 이벤트가 열린다. 미션 중에는 관전자가 채팅할 수 없고 선수는 할 수 있다
        move(white, black, sam, "d2", "d4");
        ChessMessage event = sam.await(MessageType.EVENT_START);
        check(event != null, "관전자도 이벤트를 받음");
        sam.send(ChessMessage.chat("정답은 이거야"));
        ChessMessage blocked = sam.await(MessageType.ERROR);
        check(blocked != null && blocked.getError() == ErrorCode.CHAT_BLOCKED, "미션 중에는 관전자 채팅 차단");
        black.send(ChessMessage.chat("조용히 해 줘"));
        check(sam.await(m -> m.getType() == MessageType.CHAT && m.getText().startsWith("brian")) != null, "선수 채팅은 미션 중에도 가능");

        String[] parts = event.getText().split(" ");
        int sum = Integer.parseInt(parts[0]) + Integer.parseInt(parts[2]);
        black.send(ChessMessage.answer(String.valueOf(sum)));
        ChessMessage result = sam.await(MessageType.EVENT_RESULT);
        check(result != null && result.getSide() == Side.BLACK && result.getReward() != null, "관전자도 이벤트 결과를 받음");
        sam.send(ChessMessage.chat("축하해요"));
        check(white.await(m -> m.getType() == MessageType.CHAT && m.getText().startsWith("[관전]")) != null, "보상 선택 중에는 관전자 채팅 가능");
        black.send(ChessMessage.rewardPick(sq("a7"), PieceType.QUEEN));
        ChessMessage transformed = sam.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1);
        check(transformed != null && transformed.getBoard().get(sq("a7")).getType() == PieceType.QUEEN, "변신도 관전자에게 전달");
        check(white.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1) != null, "상대 선수에게도 전달");
        black.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1);

        // 차례 제한: 흑이 3초 안에 두지 않으면 차례가 백에게 넘어가고, 모두에게 알려진다
        ChessMessage passed = sam.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1, 6000);
        check(passed != null && passed.getSide() == Side.WHITE && passed.getSeconds() == 3, "시간이 지나면 차례가 넘어감");
        check(white.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1 && m.getSide() == Side.WHITE, 6000) != null,
                "선수에게도 차례 넘김이 알려짐");

        // 관전자는 게임 중에도 나갈 수 있다
        sam.send(ChessMessage.leaveRoom());
        check(sam.await(MessageType.LOBBY) != null, "관전자는 게임 중에도 나갈 수 있음");
        check(white.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().getSpectatorCount() == 0) != null,
                "나간 뒤 관전자 수가 줄어듦");

        // 게임 중에 들어와도 현재 판과 차례를 받는다 (이동한 판)
        sam.send(ChessMessage.joinRoom(1));
        check(sam.await(MessageType.ROOM_STATE) != null, "관전 재입장");
        ChessMessage late = sam.await(MessageType.SPECTATE);
        check(late != null && late.getBoard().get(sq("e4")) != null && late.getBoard().get(sq("a7")).isDisguised(),
                "중간에 들어온 관전자가 지금 판(이동, 변신 포함)을 받음");

        // 항복으로 게임이 끝나면 관전자도 결과를 받고, 선수가 모두 나가면 방이 닫혀 관전자는 대기방으로 돌아간다
        white.send(ChessMessage.resign());
        ChessMessage over = sam.await(MessageType.GAME_OVER);
        check(over != null && over.getSide() == Side.BLACK && "항복".equals(over.getText()), "관전자도 종료 결과를 받음");
        white.send(ChessMessage.leaveRoom());
        check(white.await(MessageType.LOBBY) != null, "백 나가기");
        black.send(ChessMessage.leaveRoom());
        check(black.await(MessageType.LOBBY) != null, "흑 나가기");
        check(sam.await(MessageType.LOBBY) != null, "선수가 모두 나가면 관전자도 대기방으로 돌아감");

        System.out.println("OK");
        System.exit(0);
    }
}
