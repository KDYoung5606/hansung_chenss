package chenss.common;

// 체스의 편. 백이 먼저 둔다
public enum Side {
    WHITE("백"),
    BLACK("흑");

    private final String label;

    Side(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public Side opposite() {
        return this == WHITE ? BLACK : WHITE;
    }
}
