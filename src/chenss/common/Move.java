// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 한 번의 이동. 나중에 MOVE 메시지로 서버에 보낼 때도 그대로 사용
public class Move implements Serializable {
  private static final long serialVersionUID = 1L;

  private final int fromRow;
  private final int fromCol;
  private final int toRow;
  private final int toCol;

  public Move(int fromRow, int fromCol, int toRow, int toCol) {
    this.fromRow = fromRow;
    this.fromCol = fromCol;
    this.toRow = toRow;
    this.toCol = toCol;
  }

  public int getFromRow() {
    return fromRow;
  }

  public int getFromCol() {
    return fromCol;
  }

  public int getToRow() {
    return toRow;
  }

  public int getToCol() {
    return toCol;
  }

  // 0행이 8랭크, 0열이 A파일
  private static String square(int row, int col) {
    return "" + (char) ('A' + col) + (8 - row);
  }

  @Override
  public String toString() {
    return square(fromRow, fromCol) + " → " + square(toRow, toCol);
  }
}
