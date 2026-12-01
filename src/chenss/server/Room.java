// 2271323 김동영
package chenss.server;

import chenss.common.Board;
import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.Piece;
import chenss.common.PieceType;
import chenss.common.RewardType;
import chenss.common.RoomInfo;
import chenss.common.Side;

import java.util.ArrayList;
import java.util.List;

// 방 하나: 번호, 이름, 방장, 들어와 있는 사람들. 모든 호출은 ChessServer의 락 안에서 이루어진다
public class Room {
    private final int id;
    private final String name;
    private ChessServer.ClientHandler host;
    private final List<ChessServer.ClientHandler> members = new ArrayList<ChessServer.ClientHandler>(); // 선수 (최대 2명)
    private final List<ChessServer.ClientHandler> spectators = new ArrayList<ChessServer.ClientHandler>(); // 관전자
    private long turnId; // 차례 제한 시간 스레드가 "아직 같은 차례인지" 확인하기 위한 번호 (차례가 바뀌거나 게임이 끝나면 커진다)

    // 게임 상태: 게임이 끝나도 마지막 판과 두 선수는 다음 게임을 시작할 때까지 남겨 둔다
    // 방 상태: 대기 -> (방장이 시작) 카운트다운 -> 게임 중 -> (종료) 대기
    // 게임 중에는 3수마다 이벤트가 열린다: PLAYING -> EVENT(미션) -> REWARD(이긴 사람이 보상 선택) -> PLAYING
    private enum Phase { WAITING, COUNTDOWN, PLAYING, EVENT, REWARD }

    private static final int MOVES_PER_EVENT = 3; // 합쳐서 이 횟수만큼 이동하면 이벤트가 열린다
    private static final int TRANSFORM_MOVES = 2; // 변신은 이긴 사람이 이 횟수만큼 이동할 때까지 유지된다
    private static final int DOUBLE_MOVES = 2;    // 2번 이동 보상의 이동 횟수

    private Phase phase = Phase.WAITING;
    private int moveCount;      // 마지막 이벤트(또는 게임 시작) 뒤의 이동 횟수
    private int eventCount;     // 이번 게임에서 열린 이벤트 수
    private long eventId;       // 시간 초과 스레드가 "아직 같은 이벤트인지" 확인하기 위한 번호 (게임이 바뀌어도 계속 커진다)
    private MissionBank.Mission mission;
    private Side winnerSide;    // 이벤트에서 이긴 편
    private RewardType reward;
    private int bonusSquare = -1; // 2번 이동 중인 기물의 칸 (없으면 -1)
    private int bonusLeft;        // 2번 이동 중 남은 이동 횟수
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

    // 만들어진 방에 다른 클라이언트가 들어오면 선수 자리(2명)가 비어 있을 때는 선수로, 이미 차 있으면 관전자로 추가한다.
    public void add(ChessServer.ClientHandler member) {
        if (members.size() < 2) {
            members.add(member);
        } else {
            spectators.add(member);
        }
    }

    public boolean isSpectator(ChessServer.ClientHandler member) {
        return spectators.contains(member);
    }

    // 지금 방에 있는 관전자들 (복사본)
    public List<ChessServer.ClientHandler> getSpectators() {
        return new ArrayList<ChessServer.ClientHandler>(spectators);
    }

    // 차례 제한 시간을 새로 시작한다. 이 번호와 같을 때만 시간 초과로 인정된다
    public long nextTurnId() {
        return ++turnId;
    }

    public long getTurnId() {
        return turnId;
    }

    // 이동 중인 단계일 때만 true (미션, 보상 선택, 대기 중에는 false)
    public boolean isMovePhase() {
        return phase == Phase.PLAYING;
    }

    // 차례 시간이 지났을 때: 차례를 상대에게 넘기고 2번 이동 중이었다면 그것도 끝낸다
    public void passTurn() {
        bonusSquare = -1;
        bonusLeft = 0;
        turn = turn.opposite();
    }

    // 나간다. 방장이 나가면 남은 사람 중 먼저 들어온 사람이 방장이 된다
    public void remove(ChessServer.ClientHandler member) {
        members.remove(member);
        spectators.remove(member);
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

    // 게임이 진행 중인 모든 단계 (이동 중, 이벤트 미션 중, 보상 선택 중)
    public boolean isPlaying() {
        return phase == Phase.PLAYING || phase == Phase.EVENT || phase == Phase.REWARD;
    }

    public boolean isEventPhase() {
        return phase == Phase.EVENT;
    }

    public boolean isRewardPhase() {
        return phase == Phase.REWARD;
    }

    public long getEventId() {
        return eventId;
    }

    public Side getWinnerSide() {
        return winnerSide;
    }

    public RewardType getReward() {
        return reward;
    }

    public MissionBank.Mission getMission() {
        return mission;
    }

    public int getBonusSquare() {
        return bonusSquare;
    }

    // 이동이 쌓여서 이벤트를 열 때가 됐는지 (2번 이동 중에는 열지 않는다)
    public boolean isEventDue() {
        return phase == Phase.PLAYING && bonusLeft == 0 && moveCount >= MOVES_PER_EVENT;
    }

    // 이벤트를 연다: 이동은 멈추고 미션이 시작된다
    public void startEvent(MissionBank.Mission newMission, int number) {
        turnId++; // 미션 중에는 차례 시간이 멈춘다
        phase = Phase.EVENT;
        eventCount = number;
        eventId++;
        mission = newMission;
        winnerSide = null;
        reward = null;
        moveCount = 0;
    }

    // 미션에 성공한 사람이 정해졌다. 보상을 고를 때까지 REWARD 단계
    public void startReward(Side winner, RewardType newReward) {
        phase = Phase.REWARD;
        eventId++;
        winnerSide = winner;
        reward = newReward;
    }

    // 이벤트를 끝내고 이동으로 돌아간다 (승자가 없거나 보상을 고르지 못한 경우)
    public void resumePlay() {
        phase = Phase.PLAYING;
        eventId++;
        moveCount = 0;
    }

    public int getEventCount() {
        return eventCount;
    }

    // 승자가 고른 보상이 규칙에 맞으면 적용하고 true. 변신이면 변신, 2번 이동이면 그 기물을 연속 이동하도록 정한다
    public boolean applyReward(int square, PieceType pieceType) {
        if (phase != Phase.REWARD || square < 0 || square >= Board.SIZE * Board.SIZE) {
            return false;
        }
        Piece piece = board.get(square);
        if (piece == null || piece.getSide() != winnerSide || piece.getType() == PieceType.KING) {
            return false;
        }
        if (reward == RewardType.TRANSFORM) {
            boolean allowed = pieceType == PieceType.QUEEN || pieceType == PieceType.ROOK
                    || pieceType == PieceType.BISHOP || pieceType == PieceType.KNIGHT;
            if (!allowed || pieceType == piece.getType()) {
                return false;
            }
            board.transform(square, pieceType, TRANSFORM_MOVES);
        } else {
            if (board.legalMoves(square).isEmpty()) {
                return false;
            }
            turn = winnerSide;
            bonusSquare = square;
            bonusLeft = DOUBLE_MOVES;
        }
        resumePlay();
        return true;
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
        moveCount = 0;
        eventCount = 0;
        bonusSquare = -1;
        bonusLeft = 0;
        phase = Phase.PLAYING;
    }

    // 이동 요청이 잘못됐으면 이유를, 괜찮으면 null을 돌려준다
    public ErrorCode checkMove(ChessServer.ClientHandler player, int from, int to) {
        if (phase == Phase.EVENT || phase == Phase.REWARD) {
            return ErrorCode.EVENT_IN_PROGRESS;
        }
        if (phase != Phase.PLAYING) {
            return ErrorCode.GAME_NOT_STARTED;
        }
        if (sideOf(player) != turn) {
            return ErrorCode.NOT_YOUR_TURN;
        }
        if (bonusSquare != -1 && from != bonusSquare) {
            return ErrorCode.INVALID_MOVE;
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

    // 기물을 옮긴다. 잡힌 기물을 돌려준다(없으면 null)
    // 보통은 차례를 넘기고 이동 횟수를 센다. 2번 이동 중에는 같은 사람이 같은 기물로 한 번 더 움직이고, 이동 횟수에는 세지 않는다
    public Piece applyMove(int from, int to) {
        Piece captured = board.move(from, to);
        board.tickDisguise(turn); // 변신은 이긴 사람이 이동할 때마다 한 번씩 줄어든다
        if (bonusLeft > 0) {
            bonusLeft--;
            bonusSquare = to;
            // 더 갈 수 없는 기물이면 남은 이동은 건너뛴다
            if (bonusLeft == 0 || board.get(to) == null || board.legalMoves(to).isEmpty()) {
                bonusLeft = 0;
                bonusSquare = -1;
                turn = turn.opposite();
            }
        } else {
            moveCount++;
            turn = turn.opposite();
        }
        return captured;
    }

    // 게임이 끝나면 대기 상태로 돌아가고, 다시 하려면 상대가 다시 준비해야 한다
    public void endGame() {
        turnId++;
        phase = Phase.WAITING;
        readyMember = null;
        bonusSquare = -1;
        bonusLeft = 0;
    }

    // 방 안에 있는 모든 사람에게 보낸다
    public void broadcast(ChessMessage message) {
        for (ChessServer.ClientHandler member : members) {
            member.sendMessage(message);
        }
        for (ChessServer.ClientHandler spectator : spectators) {
            spectator.sendMessage(message);
        }
    }

    // 방 번호, 이름, 방장, 참가자 이름들을 RoomInfo로 만들어 돌려준다. 방 목록과 방 안 화면에 보여줄 정보이다.
    public RoomInfo toInfo() {
        String[] names = new String[members.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = members.get(i).name;
        }
        String[] spectatorNames = new String[spectators.size()];
        for (int i = 0; i < spectatorNames.length; i++) {
            spectatorNames[i] = spectators.get(i).name;
        }
        return new RoomInfo(id, name, host.name, names, readyMember != null, spectatorNames);
    }
}
