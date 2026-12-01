package chenss.common;

import java.io.Serializable;

// 체스 기물 하나(종류 + 편). 만든 뒤에는 바뀌지 않는다
// 이벤트 보상으로 변신한 기물은 type이 바뀐 종류, baseType이 원래 종류, remaining이 변신이 유지될 남은 이동 횟수이다
public class Piece implements Serializable {
    private final PieceType type;
    private final PieceType baseType;
    private final Side side;
    private final int remaining;

    public Piece(PieceType type, Side side) {
        this(type, type, side, 0);
    }

    private Piece(PieceType type, PieceType baseType, Side side, int remaining) {
        this.type = type;
        this.baseType = baseType;
        this.side = side;
        this.remaining = remaining;
    }

    // 지금 움직이는 방식을 정하는 종류 (변신 중이면 변신한 종류)
    public PieceType getType() {
        return type;
    }

    public PieceType getBaseType() {
        return baseType;
    }

    public Side getSide() {
        return side;
    }

    public int getRemaining() {
        return remaining;
    }

    public boolean isDisguised() {
        return remaining > 0;
    }

    // 원래 종류는 그대로 두고 newType으로 변신한 기물을 만든다
    public Piece disguisedAs(PieceType newType, int moves) {
        return new Piece(newType, baseType, side, moves);
    }

    // 이 편이 한 번 이동했을 때의 기물: 남은 횟수가 줄고, 0이 되면 원래 기물로 돌아온다
    public Piece ticked() {
        if (remaining <= 1) {
            return new Piece(baseType, baseType, side, 0);
        }
        return new Piece(type, baseType, side, remaining - 1);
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
