// 2271323 김동영
package chenss.common;

public enum PieceColor {
  WHITE, BLACK;

  public PieceColor opposite() {
    return this == WHITE ? BLACK : WHITE;
  }
}
