// 2271323 김동영
package chenss.client;

import chenss.common.Board;
import chenss.common.Move;
import chenss.common.Piece;
import chenss.common.PieceColor;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;

// 체스판 화면: 칸 그리기, 기물 선택, 이동 가능한 칸 표시
public class BoardPanel extends JPanel {

  // 사용자가 이동을 요청했을 때 알려 줄 대상. 판에는 바로 반영하지 않고, 서버가 확정해 새 방 상태를 보내 주면 showBoard로 반영한다
  public interface MoveListener {
    void onMoveRequested(Move move);
  }

  private static final Color LIGHT_SQUARE = new Color(0xF0F1FA);
  private static final Color DARK_SQUARE = new Color(0xB1BAE8);
  private static final Color SELECTED_SQUARE = new Color(0xFFE27A);
  private static final Color MOVE_DOT = new Color(0x3C9B50);
  private static final Color CAPTURE_DOT = new Color(0xD93A3A);
  private static final Color PIECE_COLOR = new Color(0x262932);

  // 칸 색은 그대로 두고, 이동 가능한 칸에는 가운데에 점, 잡을 수 있는 칸에는 모서리에 붉은 점을 위에 그림
  private static class SquareButton extends JButton {
    private boolean moveHint;
    private boolean captureHint;

    void setHint(boolean moveHint, boolean captureHint) {
      this.moveHint = moveHint;
      this.captureHint = captureHint;
    }

    @Override
    protected void paintComponent(Graphics g) {
      super.paintComponent(g);
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      int size = Math.min(getWidth(), getHeight());
      if (moveHint) {
        int d = size / 4;
        g2.setColor(MOVE_DOT);
        g2.fillOval((getWidth() - d) / 2, (getHeight() - d) / 2, d, d);
      } else if (captureHint) {
        int d = size / 5;
        g2.setColor(CAPTURE_DOT);
        g2.fillOval(getWidth() - d - size / 10, size / 10, d, d);
      }
      g2.dispose();
    }
  }

  private Board board = new Board();
  private Board previewBoard = null; // 수 기록 미리보기 중일 때 보여 줄 판 (읽기 전용)
  private SquareButton[][] squares = new SquareButton[Board.SIZE][Board.SIZE];
  private int selectedRow = -1;
  private int selectedCol = -1;
  private List<Move> legalMoves = new ArrayList<>();
  private MoveListener moveListener;
  private PieceColor playerColor = null;
  private boolean playing = false;
  private boolean locked = false;

  public BoardPanel() {
    super(new GridLayout(Board.SIZE, Board.SIZE));
    buildSquares();
    refresh();
  }

  public void setMoveListener(MoveListener moveListener) {
    this.moveListener = moveListener;
  }

  public boolean isPlaying() {
    return playing;
  }

  // 서버가 보내 준 판을 보여 준다. playing이 true이고 playerColor 편일 때만 기물을 움직일 수 있다
  public void showBoard(Board board, PieceColor playerColor, boolean playing) {
    this.board = board;
    this.playerColor = playerColor;
    this.playing = playing;
    clearSelection();
    refresh();
  }

  // 찬스 미션 중에는 말을 움직일 수 없다
  public void setLocked(boolean locked) {
    this.locked = locked;
    clearSelection();
    refresh();
  }

  // 수 기록의 한 시점을 미리 보여 준다. 이 동안은 조작할 수 없다
  public void showPreview(Board preview) {
    previewBoard = preview;
    clearSelection();
    refresh();
  }

  public void clearPreview() {
    previewBoard = null;
    refresh();
  }

  private void buildSquares() {
    Font pieceFont = new Font("Segoe UI Symbol", Font.PLAIN, 32);
    for (int r = 0; r < Board.SIZE; r++) {
      for (int c = 0; c < Board.SIZE; c++) {
        final int row = r;
        final int col = c;
        SquareButton square = new SquareButton();
        square.setFont(pieceFont);
        square.setForeground(PIECE_COLOR);
        square.setOpaque(true);
        square.setBorderPainted(false);
        square.setFocusPainted(false);
        square.setMargin(new Insets(0, 0, 0, 0));
        square.addActionListener(new ActionListener() {
          @Override
          public void actionPerformed(ActionEvent e) {
            onSquareClicked(row, col);
          }
        });
        squares[r][c] = square;
        add(square);
      }
    }
  }

  private void onSquareClicked(int row, int col) {
    // 게임 중이 아니거나 내 차례가 아니면 조작 불가
    if (previewBoard != null || !playing || locked || board.getTurn() != playerColor) {
      return;
    }

    // 선택한 기물이 갈 수 있는 칸이면 이동을 요청 (반영은 서버 확정 후)
    Move target = findLegalMove(row, col);
    if (target != null) {
      clearSelection();
      refresh();
      if (moveListener != null) {
        moveListener.onMoveRequested(target);
      }
      return;
    }

    // 아니면 내 기물을 선택, 그 외에는 선택 해제
    Piece piece = board.getPiece(row, col);
    if (piece != null && piece.getColor() == playerColor && board.getWinner() == null) {
      selectedRow = row;
      selectedCol = col;
      legalMoves = board.getLegalMoves(row, col);
    } else {
      clearSelection();
    }
    refresh();
  }

  private Move findLegalMove(int row, int col) {
    for (Move m : legalMoves) {
      if (m.getToRow() == row && m.getToCol() == col) {
        return m;
      }
    }
    return null;
  }

  private void clearSelection() {
    selectedRow = -1;
    selectedCol = -1;
    legalMoves = new ArrayList<>();
  }

  // 보드 상태와 선택 상태를 화면에 반영
  private void refresh() {
    Board shown = previewBoard != null ? previewBoard : board;
    for (int r = 0; r < Board.SIZE; r++) {
      for (int c = 0; c < Board.SIZE; c++) {
        Piece piece = shown.getPiece(r, c);
        boolean target = findLegalMove(r, c) != null;
        squares[r][c].setText(piece == null ? "" : piece.getSymbol());
        squares[r][c].setBackground(squareColor(r, c));
        squares[r][c].setHint(target && piece == null, target && piece != null);
        squares[r][c].repaint();
      }
    }
  }

  private Color squareColor(int row, int col) {
    if (row == selectedRow && col == selectedCol) {
      return SELECTED_SQUARE;
    }
    return (row + col) % 2 == 0 ? LIGHT_SQUARE : DARK_SQUARE;
  }
}
