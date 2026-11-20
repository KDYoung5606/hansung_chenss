// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 객체 스트림으로 주고받을 수 있도록 Serializable 구현
public class Piece implements Serializable {
  private static final long serialVersionUID = 1L;

  private final PieceColor color;
  private final PieceType type;

  public Piece(PieceColor color, PieceType type) {
    this.color = color;
    this.type = type;
  }

  public PieceColor getColor() {
    return color;
  }

  public PieceType getType() {
    return type;
  }

  public String getSymbol() {
    return type.getSymbol(color);
  }
}
