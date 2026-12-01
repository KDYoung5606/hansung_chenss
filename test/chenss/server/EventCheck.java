package chenss.server;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.MessageType;
import chenss.common.PieceType;
import chenss.common.RewardType;
import chenss.common.Side;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

// 이벤트(3수마다 열리는 미션, 변신, 2번 이동, 시간 초과) 확인용. 서버 창이 뜨므로 화면이 있는 환경에서 실행. 마지막에 "OK"가 나오면 통과
public class EventCheck {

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

    // 칸 이름(예: e2)을 칸 번호로 바꾼다
    private static int sq(String name) {
        return (8 - (name.charAt(1) - '0')) * 8 + (name.charAt(0) - 'a');
    }

    // 이동을 보내고 두 사람이 같은 이동 결과를 받는지 확인한다
    private static ChessMessage move(Client mover, Client other, String from, String to) throws Exception {
        mover.send(ChessMessage.move(sq(from), sq(to)));
        ChessMessage seen = mover.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == sq(from), 3000);
        check(seen != null, from + "에서 " + to + "로 이동");
        check(other.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == sq(from), 3000) != null, "상대도 이동을 받음");
        return seen;
    }

    public static void main(String[] args) throws Exception {
        int port = 54398;
        ChessServer server = new ChessServer(port);
        server.setEventTimes(2, 2, 0); // 미션 2초, 보상 선택 2초, 안내 없음
        server.setTurnSeconds(600);    // 이 점검에서는 차례 시간이 끼어들지 않게 한다 (SpectateCheck에서 확인)
        server.runServer();
        Thread.sleep(500);

        Client white = login(port, "wendy");
        Client black = login(port, "brian");
        white.send(ChessMessage.createRoom());
        check(white.await(MessageType.ROOM_STATE) != null, "방 만들기");
        black.send(ChessMessage.joinRoom(1));
        check(black.await(MessageType.ROOM_STATE) != null, "입장");
        black.send(ChessMessage.ready());
        check(white.await(m -> m.getType() == MessageType.ROOM_STATE && m.getRoom().isGuestReady(), 3000) != null, "준비");
        white.send(ChessMessage.startGame());
        check(white.await(m -> m.getType() == MessageType.GAME_START, 6000) != null, "게임 시작");
        check(black.await(m -> m.getType() == MessageType.GAME_START, 6000) != null, "상대도 게임 시작");

        // 합쳐서 3수가 되면 첫 이벤트(덧셈)가 열리고, 그동안은 이동할 수 없다
        move(white, black, "e2", "e4");
        move(black, white, "e7", "e5");
        move(white, black, "d2", "d4");
        ChessMessage start = white.await(MessageType.EVENT_START);
        check(start != null && start.getMission() != null && start.getSeconds() == 2, "3수 뒤 이벤트가 열림");
        check(black.await(MessageType.EVENT_START) != null, "상대도 같은 이벤트를 받음");
        black.send(ChessMessage.move(sq("a7"), sq("a6")));
        ChessMessage blocked = black.await(MessageType.ERROR);
        check(blocked != null && blocked.getError() == ErrorCode.EVENT_IN_PROGRESS, "이벤트 중에는 이동할 수 없음");

        // 오답은 거절되고 다시 낼 수 있다. 흑이 먼저 맞히면 흑이 이긴다 (보상: 변신)
        String[] parts = start.getText().split(" ");
        int sum = Integer.parseInt(parts[0]) + Integer.parseInt(parts[2]);
        black.send(ChessMessage.answer(String.valueOf(sum + 1)));
        ChessMessage wrong = black.await(MessageType.ERROR);
        check(wrong != null && wrong.getError() == ErrorCode.WRONG_ANSWER, "오답은 거절");
        black.send(ChessMessage.answer(String.valueOf(sum)));
        ChessMessage resultBlack = black.await(MessageType.EVENT_RESULT);
        ChessMessage resultWhite = white.await(MessageType.EVENT_RESULT);
        check(resultBlack != null && resultBlack.getSide() == Side.BLACK && resultBlack.getReward() == RewardType.TRANSFORM,
                "먼저 맞힌 흑이 이기고 첫 보상은 변신");
        check(resultWhite != null && resultWhite.getSide() == Side.BLACK, "상대도 결과를 받음");
        white.send(ChessMessage.answer(String.valueOf(sum)));
        check(white.await(MessageType.ERROR) != null, "늦게 맞히면 인정되지 않음");

        // 보상 선택: 킹은 고를 수 없고, 상대는 고를 수 없다. 흑 폰(a7)을 퀸으로 변신
        black.send(ChessMessage.rewardPick(sq("e8"), PieceType.QUEEN));
        ChessMessage kingPick = black.await(MessageType.ERROR);
        check(kingPick != null && kingPick.getError() == ErrorCode.INVALID_PICK, "킹은 고를 수 없음");
        white.send(ChessMessage.rewardPick(sq("d4"), PieceType.QUEEN));
        check(white.await(MessageType.ERROR) != null, "이긴 사람이 아니면 고를 수 없음");
        black.send(ChessMessage.rewardPick(sq("a7"), PieceType.QUEEN));
        ChessMessage transformed = black.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1);
        check(transformed != null && transformed.getBoard().get(sq("a7")).getType() == PieceType.QUEEN
                && transformed.getBoard().get(sq("a7")).isDisguised()
                && transformed.getBoard().get(sq("a7")).getRemaining() == 2, "폰이 퀸으로 변신 (남은 2번)");
        check(transformed.getSide() == Side.BLACK, "원래 차례(흑)로 돌아옴");
        check(white.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1) != null, "상대도 변신을 받음");

        // 변신한 퀸으로 이동하고, 흑이 2번 이동하면 폰으로 돌아온다
        ChessMessage afterFirst = move(black, white, "a7", "a3");
        check(afterFirst.getBoard().get(sq("a3")).getRemaining() == 1, "한 번 이동하면 남은 1번");
        move(white, black, "b2", "b3");
        ChessMessage afterSecond = move(black, white, "a3", "b3");
        check(afterSecond.getBoard().get(sq("b3")).getType() == PieceType.PAWN
                && !afterSecond.getBoard().get(sq("b3")).isDisguised(), "2번 이동하면 원래 폰으로 돌아옴");

        // 이벤트 뒤 이동이 3번(흑, 백, 흑)이 되었으므로 바로 두 번째 이벤트(단어 입력)가 열린다. 흰색이 맞히면 보상은 2번 이동
        ChessMessage second = white.await(MessageType.EVENT_START);
        check(second != null, "두 번째 이벤트");
        black.await(MessageType.EVENT_START);
        String word = second.getText().substring(second.getText().indexOf(": ") + 2);
        white.send(ChessMessage.answer(word));
        ChessMessage resultDouble = white.await(MessageType.EVENT_RESULT);
        check(resultDouble != null && resultDouble.getSide() == Side.WHITE && resultDouble.getReward() == RewardType.DOUBLE_MOVE,
                "두 번째 보상은 2번 이동");
        black.await(MessageType.EVENT_RESULT);

        // 2번 이동: 나이트(g1)를 고르면 흰색이 그 기물로 연속 2번 이동한다. 다른 기물은 안 되고, 중간에 상대 차례가 없다
        white.send(ChessMessage.rewardPick(sq("g1"), null));
        ChessMessage lock = white.await(m -> m.getType() == MessageType.MOVE && m.getFrom() == -1);
        check(lock != null && lock.getSide() == Side.WHITE && lock.getSquare() == sq("g1"), "고른 기물이 잠김");
        white.send(ChessMessage.move(sq("h2"), sq("h3")));
        check(white.await(MessageType.ERROR) != null, "고른 기물이 아니면 이동 불가");
        ChessMessage firstJump = move(white, black, "g1", "f3");
        check(firstJump.getSide() == Side.WHITE && firstJump.getSquare() == sq("f3"), "한 번 더 이동해야 함");
        ChessMessage secondJump = move(white, black, "f3", "e5");
        check(secondJump.getSide() == Side.BLACK && secondJump.getSquare() == -1, "2번 이동 뒤 상대 차례");

        // 3수 뒤 세 번째 이벤트: 아무도 답하지 않으면 시간이 지나 보상 없이 끝나고 이동을 다시 할 수 있다
        move(black, white, "d7", "d6");
        move(white, black, "h2", "h3");
        move(black, white, "c8", "d7");
        check(white.await(MessageType.EVENT_START) != null, "세 번째 이벤트");
        ChessMessage timeout = white.await(m -> m.getType() == MessageType.EVENT_RESULT, 6000);
        check(timeout != null && timeout.getSide() == null && timeout.getReward() == null, "아무도 못 맞히면 보상 없이 끝남");
        black.await(MessageType.EVENT_RESULT);
        move(white, black, "e5", "d7");

        System.out.println("OK");
        System.exit(0);
    }
}
