// 2271323 김동영
package chenss.common;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// 체스판 상태와 이동 규칙. Swing에 의존하지 않아 서버에서도 그대로 사용 가능
// shortcut: 체크·체크메이트·캐슬링·앙파상은 없음(킹을 잡으면 승리), 폰 승급은 퀸 고정. 필요해지면 getLegalMoves에 추가
public class Board implements Serializable {
  private static final long serialVersionUID = 1L;

  public static final int SIZE = 8;

  private static final PieceType[] BACK_RANK = {
      PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
      PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
  };
  private static final int[][] KNIGHT_STEPS = {
      {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}, {2, -1}, {2, 1}
  };
  private static final int[][] STRAIGHT = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
  private static final int[][] DIAGONAL = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};

  private final Piece[][] squares = new Piece[SIZE][SIZE];
  private PieceColor turn;
  private PieceColor winner;

  public Board() {
    reset();
  }

  public void reset() {
    for (int r = 0; r < SIZE; r++) {
      for (int c = 0; c < SIZE; c++) {
        squares[r][c] = null;
      }
    }
    for (int c = 0; c < SIZE; c++) {
      squares[0][c] = new Piece(PieceColor.BLACK, BACK_RANK[c]);
      squares[1][c] = new Piece(PieceColor.BLACK, PieceType.PAWN);
      squares[6][c] = new Piece(PieceColor.WHITE, PieceType.PAWN);
      squares[7][c] = new Piece(PieceColor.WHITE, BACK_RANK[c]);
    }
    turn = PieceColor.WHITE;
    winner = null;
  }

  public Piece getPiece(int row, int col) {
    return squares[row][col];
  }

  public PieceColor getTurn() {
    return turn;
  }

  public PieceColor getWinner() {
    return winner;
  }

  // 수 기록의 앞 count개를 처음부터 다시 두어 그 시점의 판을 만든다
  public static Board replay(MoveRecord[] records, int count) {
    Board board = new Board();
    for (int i = 0; i < count; i++) {
      board.setTurn(records[i].getMover());
      board.applyMove(records[i].getMove());
      board.setTurn(records[i].getNextTurn());
    }
    return board;
  }

  // 한 번 더 이동 효과처럼 차례를 직접 지정할 때 사용
  public void setTurn(PieceColor turn) {
    this.turn = turn;
  }

  // color 편이 가진 기물의 점수 합 (시작 시 39점)
  public int getScore(PieceColor color) {
    int score = 0;
    for (int r = 0; r < SIZE; r++) {
      for (int c = 0; c < SIZE; c++) {
        if (squares[r][c] != null && squares[r][c].getColor() == color) {
          score += squares[r][c].getType().getValue();
        }
      }
    }
    return score;
  }

  // 현재 차례인 편의 기물만, 게임이 끝나지 않았을 때만 이동 가능
  public List<Move> getLegalMoves(int row, int col) {
    List<Move> moves = new ArrayList<>();
    Piece piece = squares[row][col];
    if (winner != null || piece == null || piece.getColor() != turn) {
      return moves;
    }

    switch (piece.getType()) {
      case PAWN:
        addPawnMoves(moves, row, col, piece.getColor());
        break;
      case KNIGHT:
        for (int[] s : KNIGHT_STEPS) {
          addStep(moves, row, col, row + s[0], col + s[1], piece.getColor());
        }
        break;
      case KING:
        for (int[] d : STRAIGHT) {
          addStep(moves, row, col, row + d[0], col + d[1], piece.getColor());
        }
        for (int[] d : DIAGONAL) {
          addStep(moves, row, col, row + d[0], col + d[1], piece.getColor());
        }
        break;
      case ROOK:
        addSlides(moves, row, col, piece.getColor(), STRAIGHT);
        break;
      case BISHOP:
        addSlides(moves, row, col, piece.getColor(), DIAGONAL);
        break;
      case QUEEN:
        addSlides(moves, row, col, piece.getColor(), STRAIGHT);
        addSlides(moves, row, col, piece.getColor(), DIAGONAL);
        break;
    }
    return moves;
  }

  // 합법적인 이동이면 적용하고 true, 아니면 아무것도 하지 않고 false
  public boolean applyMove(Move move) {
    boolean legal = false;
    for (Move m : getLegalMoves(move.getFromRow(), move.getFromCol())) {
      if (m.getToRow() == move.getToRow() && m.getToCol() == move.getToCol()) {
        legal = true;
        break;
      }
    }
    if (!legal) {
      return false;
    }

    Piece piece = squares[move.getFromRow()][move.getFromCol()];
    Piece captured = squares[move.getToRow()][move.getToCol()];
    squares[move.getFromRow()][move.getFromCol()] = null;
    squares[move.getToRow()][move.getToCol()] = piece;

    boolean lastRank = move.getToRow() == (piece.getColor() == PieceColor.WHITE ? 0 : SIZE - 1);
    if (piece.getType() == PieceType.PAWN && lastRank) {
      squares[move.getToRow()][move.getToCol()] = new Piece(piece.getColor(), PieceType.QUEEN);
    }
    if (captured != null && captured.getType() == PieceType.KING) {
      winner = piece.getColor();
    }
    turn = turn.opposite();
    return true;
  }

  private void addPawnMoves(List<Move> moves, int row, int col, PieceColor color) {
    int dir = color == PieceColor.WHITE ? -1 : 1;
    int startRow = color == PieceColor.WHITE ? 6 : 1;

    int oneStep = row + dir;
    if (inBounds(oneStep, col) && squares[oneStep][col] == null) {
      moves.add(new Move(row, col, oneStep, col));
      int twoStep = row + 2 * dir;
      if (row == startRow && squares[twoStep][col] == null) {
        moves.add(new Move(row, col, twoStep, col));
      }
    }
    for (int dc = -1; dc <= 1; dc += 2) {
      int r = row + dir;
      int c = col + dc;
      if (inBounds(r, c) && squares[r][c] != null && squares[r][c].getColor() != color) {
        moves.add(new Move(row, col, r, c));
      }
    }
  }

  private void addSlides(List<Move> moves, int row, int col, PieceColor color, int[][] dirs) {
    for (int[] d : dirs) {
      int r = row + d[0];
      int c = col + d[1];
      while (inBounds(r, c)) {
        if (squares[r][c] == null) {
          moves.add(new Move(row, col, r, c));
        } else {
          if (squares[r][c].getColor() != color) {
            moves.add(new Move(row, col, r, c));
          }
          break;
        }
        r += d[0];
        c += d[1];
      }
    }
  }

  private void addStep(List<Move> moves, int row, int col, int r, int c, PieceColor color) {
    if (inBounds(r, c) && (squares[r][c] == null || squares[r][c].getColor() != color)) {
      moves.add(new Move(row, col, r, c));
    }
  }

  private boolean inBounds(int r, int c) {
    return r >= 0 && r < SIZE && c >= 0 && c < SIZE;
  }
}
