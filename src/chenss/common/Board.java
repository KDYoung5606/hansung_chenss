package chenss.common;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// 8x8 체스판. 칸 번호는 행 * 8 + 열 (0~63). 0행이 흑 진영(위), 7행이 백 진영(아래)이다
// 이번 단계의 규칙: 기물별 기본 이동과 잡기, 폰의 첫 두 칸 이동까지. 체크 검사, 캐슬링, 앙파상, 프로모션은 아직 없다
public class Board implements Serializable {
    public static final int SIZE = 8;

    private static final int[][] STRAIGHT = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final int[][] DIAGONAL = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
    private static final int[][] KNIGHT_STEPS = {{-2, -1}, {-2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}, {2, -1}, {2, 1}};
    private static final int[][] KING_STEPS = {{-1, -1}, {-1, 0}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, 0}, {1, 1}};

    private final Piece[][] grid = new Piece[SIZE][SIZE];

    // 시작 배치
    public static Board initial() {
        Board board = new Board();
        PieceType[] back = {PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
                PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK};
        for (int col = 0; col < SIZE; col++) {
            board.grid[0][col] = new Piece(back[col], Side.BLACK);
            board.grid[1][col] = new Piece(PieceType.PAWN, Side.BLACK);
            board.grid[6][col] = new Piece(PieceType.PAWN, Side.WHITE);
            board.grid[7][col] = new Piece(back[col], Side.WHITE);
        }
        return board;
    }

    public static int square(int row, int col) {
        return row * SIZE + col;
    }

    public static int rowOf(int square) {
        return square / SIZE;
    }

    public static int colOf(int square) {
        return square % SIZE;
    }

    public Piece get(int square) {
        return grid[rowOf(square)][colOf(square)];
    }

    // 그 칸의 기물이 갈 수 있는 칸 번호들 (기물이 없으면 빈 목록)
    public List<Integer> legalMoves(int from) {
        List<Integer> moves = new ArrayList<Integer>();
        Piece piece = get(from);
        if (piece == null) {
            return moves;
        }
        int row = rowOf(from);
        int col = colOf(from);
        switch (piece.getType()) {
            case PAWN -> addPawnMoves(moves, piece, row, col);
            case KNIGHT -> addSteps(moves, piece, row, col, KNIGHT_STEPS);
            case KING -> addSteps(moves, piece, row, col, KING_STEPS);
            case ROOK -> addSlides(moves, piece, row, col, STRAIGHT);
            case BISHOP -> addSlides(moves, piece, row, col, DIAGONAL);
            case QUEEN -> {
                addSlides(moves, piece, row, col, STRAIGHT);
                addSlides(moves, piece, row, col, DIAGONAL);
            }
        }
        return moves;
    }

    // 기물을 옮기고, 그 칸에 있던 (잡힌) 기물을 돌려준다. 없으면 null. 이동이 가능한지는 확인하지 않는다
    public Piece move(int from, int to) {
        Piece captured = get(to);
        grid[rowOf(to)][colOf(to)] = get(from);
        grid[rowOf(from)][colOf(from)] = null;
        return captured;
    }

    // 그 칸의 기물을 newType으로 바꾼다. moves번 이동하면 원래 기물로 돌아온다
    public void transform(int square, PieceType newType, int moves) {
        grid[rowOf(square)][colOf(square)] = get(square).disguisedAs(newType, moves);
    }

    // side가 한 번 이동한 뒤에 부른다. 그 편의 변신 기물이 남은 횟수를 하나 줄이고, 끝나면 원래대로 돌아온다
    public void tickDisguise(Side side) {
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = grid[row][col];
                if (piece != null && piece.getSide() == side && piece.isDisguised()) {
                    grid[row][col] = piece.ticked();
                }
            }
        }
    }

    private void addPawnMoves(List<Integer> moves, Piece pawn, int row, int col) {
        int dir = pawn.getSide() == Side.WHITE ? -1 : 1;
        int startRow = pawn.getSide() == Side.WHITE ? 6 : 1;
        if (isEmpty(row + dir, col)) {
            moves.add(square(row + dir, col));
            if (row == startRow && isEmpty(row + 2 * dir, col)) {
                moves.add(square(row + 2 * dir, col));
            }
        }
        for (int dc = -1; dc <= 1; dc += 2) {
            if (isEnemy(pawn, row + dir, col + dc)) {
                moves.add(square(row + dir, col + dc));
            }
        }
    }

    // 나이트, 킹: 정해진 칸으로 한 번에 간다
    private void addSteps(List<Integer> moves, Piece piece, int row, int col, int[][] steps) {
        for (int[] step : steps) {
            int r = row + step[0];
            int c = col + step[1];
            if (inBoard(r, c) && (isEmpty(r, c) || isEnemy(piece, r, c))) {
                moves.add(square(r, c));
            }
        }
    }

    // 룩, 비숍, 퀸: 막히기 전까지 한 방향으로 계속 간다
    private void addSlides(List<Integer> moves, Piece piece, int row, int col, int[][] directions) {
        for (int[] d : directions) {
            int r = row + d[0];
            int c = col + d[1];
            while (inBoard(r, c) && isEmpty(r, c)) {
                moves.add(square(r, c));
                r += d[0];
                c += d[1];
            }
            if (inBoard(r, c) && isEnemy(piece, r, c)) {
                moves.add(square(r, c));
            }
        }
    }

    private boolean inBoard(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }

    private boolean isEmpty(int row, int col) {
        return inBoard(row, col) && grid[row][col] == null;
    }

    private boolean isEnemy(Piece piece, int row, int col) {
        return inBoard(row, col) && grid[row][col] != null && grid[row][col].getSide() != piece.getSide();
    }
}
