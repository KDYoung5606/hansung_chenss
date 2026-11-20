// 2271323 김동영
package chenss.common;

public enum PieceType {
  KING("♔", "♚", 0),
  QUEEN("♕", "♛", 9),
  ROOK("♖", "♜", 5),
  BISHOP("♗", "♝", 3),
  KNIGHT("♘", "♞", 3),
  PAWN("♙", "♟", 1);

  private final String whiteSymbol;
  private final String blackSymbol;
  private final int value;

  PieceType(String whiteSymbol, String blackSymbol, int value) {
    this.whiteSymbol = whiteSymbol;
    this.blackSymbol = blackSymbol;
    this.value = value;
  }

  public String getSymbol(PieceColor color) {
    return color == PieceColor.WHITE ? whiteSymbol : blackSymbol;
  }

  // 기물 점수. 킹은 점수에 넣지 않는다
  public int getValue() {
    return value;
  }
}
