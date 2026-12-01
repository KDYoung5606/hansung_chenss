package chenss.server;

import chenss.common.Board;
import chenss.common.Piece;
import chenss.common.PieceType;
import chenss.common.Side;

import java.util.List;

// 체스판의 기본 이동 규칙 확인용. 화면이 필요 없다. 마지막에 "OK"가 나오면 통과
public class BoardCheck {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    // 칸 이름(예: e2)을 칸 번호로 바꾼다. a~h가 열, 1~8이 행(1이 백 진영)
    private static int sq(String name) {
        return Board.square(8 - (name.charAt(1) - '0'), name.charAt(0) - 'a');
    }

    private static boolean canMove(Board board, String from, String to) {
        return board.legalMoves(sq(from)).contains(sq(to));
    }

    public static void main(String[] args) {
        Board board = Board.initial();

        // 시작 배치
        check(board.get(sq("e1")).getType() == PieceType.KING && board.get(sq("e1")).getSide() == Side.WHITE, "백 킹은 e1");
        check(board.get(sq("d8")).getType() == PieceType.QUEEN && board.get(sq("d8")).getSide() == Side.BLACK, "흑 퀸은 d8");
        check(board.get(sq("e4")) == null, "가운데는 비어 있음");

        // 폰: 첫 이동은 1칸 또는 2칸, 옆으로는 못 감
        List<Integer> pawn = board.legalMoves(sq("e2"));
        check(pawn.size() == 2 && canMove(board, "e2", "e3") && canMove(board, "e2", "e4"), "폰의 첫 이동");
        check(board.legalMoves(sq("e7")).size() == 2 && canMove(board, "e7", "e5"), "흑 폰은 아래로");

        // 나이트: 자기 기물 위로는 못 가고 뛰어넘을 수 있다
        check(board.legalMoves(sq("g1")).size() == 2 && canMove(board, "g1", "f3") && canMove(board, "g1", "h3"), "나이트 시작 이동");

        // 막힌 기물은 갈 곳이 없다
        check(board.legalMoves(sq("a1")).isEmpty() && board.legalMoves(sq("c1")).isEmpty(), "룩, 비숍은 막혀 있음");
        check(board.legalMoves(sq("e4")).isEmpty(), "빈 칸은 이동 없음");

        // e4, e5, 퀸 h5, 나이트 c6, 퀸 f7 잡기 -> 퀸이 대각선으로 가고 폰을 잡는다
        board.move(sq("e2"), sq("e4"));
        board.move(sq("e7"), sq("e5"));
        check(canMove(board, "d1", "h5") && canMove(board, "d1", "e2"), "퀸은 길이 열리면 대각선으로 감");
        check(!canMove(board, "d1", "d2"), "자기 폰 위로는 못 감");
        board.move(sq("d1"), sq("h5"));
        board.move(sq("b8"), sq("c6"));
        check(canMove(board, "h5", "f7"), "퀸이 f7의 폰을 잡을 수 있음");
        check(!canMove(board, "h5", "e8"), "막혀서 e8까지는 못 감");
        Piece pawnCaptured = board.move(sq("h5"), sq("f7"));
        check(pawnCaptured != null && pawnCaptured.getType() == PieceType.PAWN, "잡힌 폰을 돌려줌");

        // 킹 잡기
        check(canMove(board, "f7", "e8"), "퀸이 킹을 잡을 수 있음");
        Piece kingCaptured = board.move(sq("f7"), sq("e8"));
        check(kingCaptured != null && kingCaptured.getType() == PieceType.KING, "잡힌 킹을 돌려줌");

        // 폰 잡기: 앞은 막히고 대각선만 잡는다
        Board pawns = Board.initial();
        pawns.move(sq("e2"), sq("e4"));
        pawns.move(sq("d7"), sq("d5"));
        check(canMove(pawns, "e4", "d5") && canMove(pawns, "e4", "e5"), "폰은 앞 칸으로 가고 대각선의 상대 기물을 잡음");
        pawns.move(sq("e7"), sq("e5"));
        check(!canMove(pawns, "e4", "e5"), "앞이 막히면 폰은 못 감");

        System.out.println("OK");
    }
}
