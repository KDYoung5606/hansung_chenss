// 2271323 김동영
package chenss.server;

import chenss.common.Board;
import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.Piece;
import chenss.common.RoomInfo;
import chenss.common.Side;

import java.util.ArrayList;
import java.util.List;

// 방 하나: 번호, 이름, 방장, 들어와 있는 사람들. 모든 호출은 ChessServer의 락 안에서 이루어진다
public class Room {
    private final int id;
    private final String name;
    private ChessServer.ClientHandler host;
    private final List<ChessServer.ClientHandler> members = new ArrayList<ChessServer.ClientHandler>();

    // 게임 상태: 게임이 끝나도 마지막 판과 두 선수는 다음 게임을 시작할 때까지 남겨 둔다
    // 방 상태: 대기 -> (방장이 시작) 카운트다운 -> 게임 중 -> (종료) 대기
    private enum Phase { WAITING, COUNTDOWN, PLAYING }

    private Phase phase = Phase.WAITING;
    private ChessServer.ClientHandler readyMember; // 준비를 누른 사람 (방장이 아닌 사람만 누를 수 있다)
    private Board board;
    private Side turn;
    private ChessServer.ClientHandler white;
    private ChessServer.ClientHandler black;

    // 방을 만든 사람이 방장이 되어 처음으로 들어간다
    public Room(int id, ChessServer.ClientHandler host) {
        this.id = id;
        this.name = "방 " + id;
        this.host = host;
        this.members.add(host);
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    // 만들어진 방에 다른 클라이언트가 들어오면 members에 해당 클라이언트를 추가한다.
    public void add(ChessServer.ClientHandler member) {
        members.add(member);
    }

    // 나간다. 방장이 나가면 남은 사람 중 먼저 들어온 사람이 방장이 된다
    public void remove(ChessServer.ClientHandler member) {
        members.remove(member);
        if (host == member && !members.isEmpty()) {
            host = members.get(0);
        }
        // 준비한 사람이 나가거나 방장이 되면 준비는 풀린다
        if (readyMember == member || readyMember == host) {
            readyMember = null;
        }
    }

    // 방에 아무도 없는지 확인하기 위한 메서드.
    public boolean isEmpty() {
        return members.isEmpty();
    }

    public boolean isPlaying() {
        return phase == Phase.PLAYING;
    }

    public boolean isCountingDown() {
        return phase == Phase.COUNTDOWN;
    }

    // 카운트다운 중이거나 게임 중
    public boolean isBusy() {
        return phase != Phase.WAITING;
    }

    // 준비를 켜고 끈다. 대기 중에 방장이 아닌 사람만 할 수 있다
    public boolean toggleReady(ChessServer.ClientHandler member) {
        if (member == host || phase != Phase.WAITING || !members.contains(member)) {
            return false;
        }
        readyMember = readyMember == member ? null : member;
        return true;
    }

    public Board getBoard() {
        return board;
    }

    public Side getTurn() {
        return turn;
    }

    public ChessServer.ClientHandler getWhite() {
        return white;
    }

    public ChessServer.ClientHandler getBlack() {
        return black;
    }

    // 게임 중인 선수의 편. 선수가 아니면 null
    public Side sideOf(ChessServer.ClientHandler member) {
        if (member == white) {
            return Side.WHITE;
        }
        if (member == black) {
            return Side.BLACK;
        }
        return null;
    }

    // 방장이 시작을 요청했고, 방에 두 명이 있고, 대기 중이고, 상대가 준비했을 때만 시작할 수 있다
    public boolean canStart(ChessServer.ClientHandler requester) {
        return requester == host && members.size() == 2 && phase == Phase.WAITING && readyMember != null;
    }

    // 방장이 백, 상대가 흑으로 정하고 카운트다운을 시작한다
    public void startCountdown() {
        white = host;
        black = members.get(0) == host ? members.get(1) : members.get(0);
        phase = Phase.COUNTDOWN;
    }

    // 카운트다운 중에 선수가 나가면 대기 상태로 돌아간다
    public void cancelCountdown() {
        phase = Phase.WAITING;
        readyMember = null;
    }

    // 카운트다운이 끝나면 새 판으로 게임을 시작한다
    public void startGame() {
        board = Board.initial();
        turn = Side.WHITE;
        phase = Phase.PLAYING;
    }

    // 이동 요청이 잘못됐으면 이유를, 괜찮으면 null을 돌려준다
    public ErrorCode checkMove(ChessServer.ClientHandler player, int from, int to) {
        if (phase != Phase.PLAYING) {
            return ErrorCode.GAME_NOT_STARTED;
        }
        if (sideOf(player) != turn) {
            return ErrorCode.NOT_YOUR_TURN;
        }
        if (from < 0 || from >= Board.SIZE * Board.SIZE || to < 0 || to >= Board.SIZE * Board.SIZE) {
            return ErrorCode.INVALID_MOVE;
        }
        Piece piece = board.get(from);
        if (piece == null || piece.getSide() != turn || !board.legalMoves(from).contains(to)) {
            return ErrorCode.INVALID_MOVE;
        }
        return null;
    }

    // 기물을 옮기고 차례를 넘긴다. 잡힌 기물을 돌려준다(없으면 null)
    public Piece applyMove(int from, int to) {
        Piece captured = board.move(from, to);
        turn = turn.opposite();
        return captured;
    }

    // 게임이 끝나면 대기 상태로 돌아가고, 다시 하려면 상대가 다시 준비해야 한다
    public void endGame() {
        phase = Phase.WAITING;
        readyMember = null;
    }

    // 방 안에 있는 모든 사람에게 보낸다
    public void broadcast(ChessMessage message) {
        for (ChessServer.ClientHandler member : members) {
            member.sendMessage(message);
        }
    }

    // 방 번호, 이름, 방장, 참가자 이름들을 RoomInfo로 만들어 돌려준다. 방 목록과 방 안 화면에 보여줄 정보이다.
    public RoomInfo toInfo() {
        String[] names = new String[members.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = members.get(i).name;
        }
        return new RoomInfo(id, name, host.name, names, readyMember != null);
    }
}
