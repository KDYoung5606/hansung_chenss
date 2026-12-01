// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 객체 스트림으로 주고받는 메시지. 보내고 싶은 메시지만 넣고, 넣고싶지 않는 부분에는 null을 넣어서 진행한다.
public class ChessMessage implements Serializable {
    private final MessageType type;
    private final String text;
    private final ErrorCode error;
    private final int roomId;
    private final RoomInfo room;
    private final RoomInfo[] rooms;
    private final int from;
    private final int to;
    private final Board board;
    private final Side side;
    private final int seconds;
    private final MissionType mission;
    private final RewardType reward;
    private final PieceType pieceType;
    private final int square;

    private ChessMessage(MessageType type, String text, ErrorCode error, int roomId, RoomInfo room, RoomInfo[] rooms) {
        this(type, text, error, roomId, room, rooms, 0, 0, null, null);
    }

    private ChessMessage(MessageType type, String text, ErrorCode error, int roomId, RoomInfo room, RoomInfo[] rooms,
                         int from, int to, Board board, Side side) {
        this(type, text, error, roomId, room, rooms, from, to, board, side, 0);
    }

    private ChessMessage(MessageType type, String text, ErrorCode error, int roomId, RoomInfo room, RoomInfo[] rooms,
                         int from, int to, Board board, Side side, int seconds) {
        this(type, text, error, roomId, room, rooms, from, to, board, side, seconds, null, null, null, -1);
    }

    // 이벤트용 필드: mission(미션 종류), reward(보상), pieceType(바꿀 기물), square(고른 칸, 없으면 -1)
    private ChessMessage(MessageType type, String text, ErrorCode error, int roomId, RoomInfo room, RoomInfo[] rooms,
                         int from, int to, Board board, Side side, int seconds,
                         MissionType mission, RewardType reward, PieceType pieceType, int square) {
        this.mission = mission;
        this.reward = reward;
        this.pieceType = pieceType;
        this.square = square;
        this.seconds = seconds;
        this.type = type;
        this.text = text;
        this.error = error;
        this.roomId = roomId;
        this.room = room;
        this.rooms = rooms;
        this.from = from;
        this.to = to;
        this.board = board;
        this.side = side;
    }

    // C -> S

    public static ChessMessage login(String name) {
        return new ChessMessage(MessageType.LOGIN, name, null, 0, null, null);
    }

    public static ChessMessage createRoom() {
        return new ChessMessage(MessageType.CREATE_ROOM, null, null, 0, null, null);
    }

    public static ChessMessage joinRoom(int roomId) {
        return new ChessMessage(MessageType.JOIN_ROOM, null, null, roomId, null, null);
    }

    public static ChessMessage leaveRoom() {
        return new ChessMessage(MessageType.LEAVE_ROOM, null, null, 0, null, null);
    }

    // 클라이언트가 보낼 때는 내용만, 서버가 보낼 때는 "이름 : 내용"
    public static ChessMessage chat(String text) {
        return new ChessMessage(MessageType.CHAT, text, null, 0, null, null);
    }

    public static ChessMessage ready() {
        return new ChessMessage(MessageType.READY, null, null, 0, null, null);
    }

    public static ChessMessage startGame() {
        return new ChessMessage(MessageType.START_GAME, null, null, 0, null, null);
    }

    public static ChessMessage resign() {
        return new ChessMessage(MessageType.RESIGN, null, null, 0, null, null);
    }

    // 이벤트 미션의 답
    public static ChessMessage answer(String text) {
        return new ChessMessage(MessageType.ANSWER, text, null, 0, null, null);
    }

    // 보상으로 고른 기물의 칸. 변신 보상일 때만 pieceType(바꿀 기물)을 넣고, 아니면 null
    public static ChessMessage rewardPick(int square, PieceType pieceType) {
        return new ChessMessage(MessageType.REWARD_PICK, null, null, 0, null, null, 0, 0, null, null, 0,
                null, null, pieceType, square);
    }

    // from -> to 칸 번호 (0~63)
    public static ChessMessage move(int from, int to) {
        return new ChessMessage(MessageType.MOVE, null, null, 0, null, null, from, to, null, null);
    }

    // S -> C

    public static ChessMessage loginOk(String name) {
        return new ChessMessage(MessageType.LOGIN_OK, name, null, 0, null, null);
    }

    public static ChessMessage error(ErrorCode error, String text) {
        return new ChessMessage(MessageType.ERROR, text, error, 0, null, null);
    }

    public static ChessMessage roomList(RoomInfo[] rooms) {
        return new ChessMessage(MessageType.ROOM_LIST, null, null, 0, null, rooms);
    }

    public static ChessMessage roomState(RoomInfo room) {
        return new ChessMessage(MessageType.ROOM_STATE, null, null, 0, room, null);
    }

    public static ChessMessage lobby() {
        return new ChessMessage(MessageType.LOBBY, null, null, 0, null, null);
    }

    public static ChessMessage system(String text) {
        return new ChessMessage(MessageType.SYSTEM, text, null, 0, null, null);
    }

    // side = 받는 사람의 편
    // seconds = 첫 차례의 제한 시간
    public static ChessMessage gameStart(Board board, Side side, int seconds) {
        return new ChessMessage(MessageType.GAME_START, null, null, 0, null, null, 0, 0, board, side, seconds);
    }

    // 관전자에게 현재 판과 차례(turn), 연속 이동할 기물의 칸(없으면 -1), 차례의 제한 시간을 알린다
    public static ChessMessage spectate(Board board, Side turn, int lockedSquare, int seconds) {
        return new ChessMessage(MessageType.SPECTATE, null, null, 0, null, null, 0, 0, board, turn, seconds,
                null, null, null, lockedSquare);
    }

    // 이동 결과: 바뀐 판과 다음 차례(side). lockedSquare는 연속으로 이동해야 하는 기물의 칸(없으면 -1), seconds는 다음 차례의 제한 시간
    public static ChessMessage move(int from, int to, Board board, Side nextTurn, int lockedSquare, int seconds) {
        return new ChessMessage(MessageType.MOVE, null, null, 0, null, null, from, to, board, nextTurn, seconds,
                null, null, null, lockedSquare);
    }

    // 이동 없이 판만 바뀐 경우(변신 보상 적용 등): from, to는 -1, text는 안내 문구
    public static ChessMessage boardUpdate(Board board, Side nextTurn, int lockedSquare, String text, int seconds) {
        return new ChessMessage(MessageType.MOVE, text, null, 0, null, null, -1, -1, board, nextTurn, seconds,
                null, null, null, lockedSquare);
    }

    // 이벤트 시작: 미션 종류, 문제(text), 제한 시간(seconds)
    public static ChessMessage eventStart(MissionType mission, String question, int seconds) {
        return new ChessMessage(MessageType.EVENT_START, question, null, 0, null, null, 0, 0, null, null, seconds,
                mission, null, null, -1);
    }

    // 이벤트 결과: winner가 null이면 이긴 사람이 없음, reward는 이긴 사람이 받을 보상(없으면 null)
    // seconds: 이동이 다시 시작될 때(보상 없음) 차례의 제한 시간
    public static ChessMessage eventResult(Side winner, RewardType reward, String text, int seconds) {
        return new ChessMessage(MessageType.EVENT_RESULT, text, null, 0, null, null, 0, 0, null, winner, seconds,
                null, reward, null, -1);
    }

    // 시작까지 남은 초
    public static ChessMessage countdown(int seconds) {
        return new ChessMessage(MessageType.COUNTDOWN, null, null, 0, null, null, 0, 0, null, null, seconds);
    }

    // side = 이긴 편, reason = 종료 이유("킹 포획", "항복", "상대가 나감")
    public static ChessMessage gameOver(Board board, Side winner, String reason) {
        return new ChessMessage(MessageType.GAME_OVER, reason, null, 0, null, null, 0, 0, board, winner);
    }


    public MessageType getType() {
        return type;
    }

    public String getText() {
        return text;
    }

    public ErrorCode getError() {
        return error;
    }

    public int getRoomId() {
        return roomId;
    }

    public RoomInfo getRoom() {
        return room;
    }

    public RoomInfo[] getRooms() {
        return rooms;
    }

    public int getFrom() {
        return from;
    }

    public int getTo() {
        return to;
    }

    public Board getBoard() {
        return board;
    }

    public Side getSide() {
        return side;
    }

    public int getSeconds() {
        return seconds;
    }

    public MissionType getMission() {
        return mission;
    }

    public RewardType getReward() {
        return reward;
    }

    public PieceType getPieceType() {
        return pieceType;
    }

    public int getSquare() {
        return square;
    }
}
