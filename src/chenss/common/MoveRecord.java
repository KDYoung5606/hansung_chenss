// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 수 기록 한 줄. 누가 두었는지와 그 뒤 차례를 같이 저장한다.
// '한 번 더 이동'처럼 같은 편이 연달아 두는 경우에도 기록을 그대로 다시 재생할 수 있다
public class MoveRecord implements Serializable {
  private static final long serialVersionUID = 1L;

  private final Move move;
  private final PieceColor mover;
  private final PieceColor nextTurn;

  public MoveRecord(Move move, PieceColor mover, PieceColor nextTurn) {
    this.move = move;
    this.mover = mover;
    this.nextTurn = nextTurn;
  }

  public Move getMove() {
    return move;
  }

  public PieceColor getMover() {
    return mover;
  }

  public PieceColor getNextTurn() {
    return nextTurn;
  }

  // 수 기록 목록에 보여 줄 문구. number는 1부터 시작
  public String toText(int number) {
    return number + ". " + mover + "  " + move;
  }
}
