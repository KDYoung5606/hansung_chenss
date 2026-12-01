package chenss.common;

import java.io.Serializable;

// 체스 기물 하나(종류 + 편). 만든 뒤에는 바뀌지 않는다
public class Piece implements Serializable {
    private final PieceType type;
    private final Side side;

    public Piece(PieceType type, Side side) {
        this.type = type;
        this.side = side;
    }

    public PieceType getType() {
        return type;
    }

    public Side getSide() {
        return side;
    }

    // 화면에 그릴 유니코드 글자. 백과 흑은 같은 (채워진) 글자를 쓰고 색으로 구분한다
    public String symbol() {
        return switch (type) {
            case KING -> "♚";
            case QUEEN -> "♛";
            case ROOK -> "♜";
            case BISHOP -> "♝";
            case KNIGHT -> "♞";
            case PAWN -> "♟";
        };
    }
}
