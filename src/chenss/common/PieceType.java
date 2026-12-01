package chenss.common;

public enum PieceType {
    KING("킹"),
    QUEEN("퀸"),
    ROOK("룩"),
    BISHOP("비숍"),
    KNIGHT("나이트"),
    PAWN("폰");

    private final String label;

    PieceType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
