// 2271323 김동영
package chenss.common;

// 규칙 확인용. 실행해서 아무 오류 없이 "OK"가 나오면 통과
public class BoardCheck {

  private static void check(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }

  public static void main(String[] args) {
    Board board = new Board();
    check(board.getTurn() == PieceColor.WHITE, "백이 먼저 시작");
    check(board.getLegalMoves(6, 4).size() == 2, "처음 폰은 1칸/2칸");
    check(board.getLegalMoves(7, 1).size() == 2, "처음 나이트는 2곳");
    check(board.getLegalMoves(1, 4).isEmpty(), "흑 기물은 백 차례에 이동 불가");
    check(!board.applyMove(new Move(6, 4, 3, 4)), "폰 3칸 이동은 불가");
    check(board.getScore(PieceColor.WHITE) == 39 && board.getScore(PieceColor.BLACK) == 39, "시작 점수 39점");

    // 1.e4 f5 2.Qh5 a6 3.Qxe8 : 킹을 잡으면 승리
    check(board.applyMove(new Move(6, 4, 4, 4)), "e2-e4");
    check(board.applyMove(new Move(1, 5, 3, 5)), "f7-f5");
    check(board.applyMove(new Move(7, 3, 3, 7)), "Qd1-h5");
    check(board.applyMove(new Move(1, 0, 2, 0)), "a7-a6");
    check(board.getWinner() == null, "아직 승자 없음");
    check(board.applyMove(new Move(3, 7, 0, 4)), "Qxe8");
    check(board.getWinner() == PieceColor.WHITE, "킹을 잡은 백 승리");
    check(board.getLegalMoves(0, 0).isEmpty(), "종료 후에는 이동 불가");

    // 수 기록 재생: 한 번 더 이동처럼 같은 편이 연달아 둔 기록도 그대로 재생된다
    MoveRecord[] records = {
        new MoveRecord(new Move(6, 4, 4, 4), PieceColor.WHITE, PieceColor.WHITE),
        new MoveRecord(new Move(6, 3, 4, 3), PieceColor.WHITE, PieceColor.BLACK)
    };
    Board replayed = Board.replay(records, 2);
    check(replayed.getPiece(4, 4) != null && replayed.getPiece(4, 3) != null, "두 수가 모두 재생됨");
    check(replayed.getTurn() == PieceColor.BLACK, "기록에 적힌 다음 차례로 끝남");
    check(Board.replay(records, 1).getTurn() == PieceColor.WHITE, "1수까지만 재생하면 WHITE 차례");

    System.out.println("OK");
  }
}
