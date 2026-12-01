package chenss.client;

import chenss.common.Board;
import chenss.common.Piece;
import chenss.common.PieceType;
import chenss.common.Side;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;

// 체스판 화면: 격자 위에 유니코드 기물을 그리고, 내 기물을 누르면 갈 수 있는 칸에 파란 점을 보여 준다
// 판의 상태는 서버가 보내 준 것을 그대로 보여 주며, 이동은 listener로 알리기만 한다
public class BoardPanel extends JPanel {

    public interface MoveListener {
        void onMove(int from, int to);
    }

    // 이벤트 보상으로 기물을 고를 때 쓴다
    public interface PickListener {
        void onPick(int square);
    }

    private static final Color LIGHT = new Color(240, 217, 181);
    private static final Color DARK = new Color(181, 136, 99);
    private static final Color SELECTED = new Color(246, 246, 105);
    private static final Color HINT = new Color(30, 120, 255);

    private Board board = Board.initial();
    private Side mySide = Side.WHITE;
    private boolean myTurn = false;
    private int selected = -1;
    private List<Integer> hints = new ArrayList<Integer>();
    private MoveListener listener;
    private PickListener pickListener; // null이 아니면 이동 대신 보상으로 쓸 내 기물(킹 제외)을 고르는 중
    private int lockedSquare = -1;     // 연속으로 이동해야 하는 기물의 칸 (없으면 -1)
    private String overlay; // 판 위에 크게 보여 줄 글자 (카운트다운 숫자, 게임 스타트!). 없으면 null

    public BoardPanel(MoveListener listener) {
        this.listener = listener;
        setPreferredSize(new Dimension(400, 400));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                clicked(e.getX(), e.getY());
            }
        });
    }

    // 서버가 보낸 판을 보여 준다. myTurn이 true일 때만 기물을 누를 수 있다
    public void update(Board board, Side mySide, boolean myTurn) {
        update(board, mySide, myTurn, -1);
    }

    // lockedSquare가 있으면 그 기물을 미리 선택해 두고 다른 기물은 고를 수 없다 (2번 이동 보상)
    public void update(Board board, Side mySide, boolean myTurn, int lockedSquare) {
        this.board = board;
        this.mySide = mySide;
        this.myTurn = myTurn;
        this.lockedSquare = myTurn ? lockedSquare : -1;
        selected = -1;
        hints.clear();
        if (this.lockedSquare != -1 && board.get(this.lockedSquare) != null) {
            selected = this.lockedSquare;
            hints = board.legalMoves(this.lockedSquare);
        }
        repaint();
    }

    // 이벤트 중에는 이동을 막고, 끝나면 다시 내 차례일 때만 열어 준다
    public void setMyTurn(boolean myTurn) {
        this.myTurn = myTurn;
        selected = -1;
        hints.clear();
        lockedSquare = -1;
        repaint();
    }

    // 보상 기물 고르기를 시작한다. null이면 끝낸다
    public void setPickListener(PickListener pickListener) {
        this.pickListener = pickListener;
        repaint();
    }

    // 게임 밖의 상태: 시작 배치를 보여 주고 누를 수 없게 한다
    public void reset() {
        overlay = null;
        update(Board.initial(), Side.WHITE, false);
    }

    public void setOverlay(String overlay) {
        this.overlay = overlay;
        repaint();
    }

    private int cell() {
        return Math.min(getWidth(), getHeight()) / Board.SIZE;
    }

    private int originX() {
        return (getWidth() - cell() * Board.SIZE) / 2;
    }

    private int originY() {
        return (getHeight() - cell() * Board.SIZE) / 2;
    }

    // 흑은 판을 뒤집어서 자기 기물이 아래에 오게 한다
    private int displayIndex(int index) {
        return mySide == Side.BLACK ? Board.SIZE - 1 - index : index;
    }

    private void clicked(int x, int y) {
        int cell = cell();
        if (cell == 0 || x < originX() || y < originY()) {
            return;
        }
        int displayCol = (x - originX()) / cell;
        int displayRow = (y - originY()) / cell;
        if (displayCol >= Board.SIZE || displayRow >= Board.SIZE) {
            return;
        }
        int square = Board.square(displayIndex(displayRow), displayIndex(displayCol));

        // 보상 기물 고르기: 내 기물(킹 제외)을 누르면 알린다
        if (pickListener != null) {
            if (isPickable(square)) {
                pickListener.onPick(square);
            }
            return;
        }
        if (!myTurn) {
            return;
        }
        if (selected != -1 && hints.contains(square)) {
            int from = selected;
            selected = -1;
            hints.clear();
            repaint();
            listener.onMove(from, square);
            return;
        }
        if (lockedSquare != -1) {
            return; // 2번 이동 중에는 다른 기물을 고를 수 없다
        }
        Piece piece = board.get(square);
        if (piece != null && piece.getSide() == mySide) {
            selected = square;
            hints = board.legalMoves(square);
        } else {
            selected = -1;
            hints.clear();
        }
        repaint();
    }

    private boolean isPickable(int square) {
        Piece piece = board.get(square);
        return piece != null && piece.getSide() == mySide && piece.getType() != PieceType.KING;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int cell = cell();
        int ox = originX();
        int oy = originY();
        g.setFont(new Font("Segoe UI Symbol", Font.PLAIN, cell * 3 / 4));

        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                int square = Board.square(row, col);
                int x = ox + displayIndex(col) * cell;
                int y = oy + displayIndex(row) * cell;

                boolean pickable = pickListener != null && isPickable(square);
                g.setColor(square == selected || pickable ? SELECTED : ((row + col) % 2 == 0 ? LIGHT : DARK));
                g.fillRect(x, y, cell, cell);

                Piece piece = board.get(square);
                if (piece != null) {
                    drawPiece(g, piece, x, y, cell);
                }
                if (hints.contains(square)) {
                    drawHint(g, piece != null, x, y, cell);
                }
            }
        }
        if (overlay != null) {
            drawOverlay(g, ox, oy, cell);
        }
    }

    // 판 전체를 어둡게 덮고 가운데에 큰 글자를 보여 준다
    private void drawOverlay(Graphics2D g, int ox, int oy, int cell) {
        int size = cell * Board.SIZE;
        g.setColor(new Color(0, 0, 0, 130));
        g.fillRect(ox, oy, size, size);
        g.setFont(new Font("Malgun Gothic", Font.BOLD, overlay.length() == 1 ? cell * 2 : cell));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Color.WHITE);
        g.drawString(overlay, ox + (size - fm.stringWidth(overlay)) / 2, oy + (size - fm.getHeight()) / 2 + fm.getAscent());
    }

    // 백은 흰색 글자에 어두운 테두리, 흑은 검은색 글자로 구분한다
    private void drawPiece(Graphics2D g, Piece piece, int x, int y, int cell) {
        if (piece.isDisguised()) {
            // 변신 중인 기물: 파란 테두리와 남은 이동 횟수
            g.setColor(HINT);
            g.setStroke(new BasicStroke(3));
            g.drawRect(x + 2, y + 2, cell - 4, cell - 4);
            g.setFont(new Font("Malgun Gothic", Font.BOLD, Math.max(10, cell / 4)));
            g.drawString(String.valueOf(piece.getRemaining()), x + 5, y + 5 + g.getFontMetrics().getAscent());
            g.setFont(new Font("Segoe UI Symbol", Font.PLAIN, cell * 3 / 4));
        }
        String symbol = piece.symbol();
        FontMetrics fm = g.getFontMetrics();
        int tx = x + (cell - fm.stringWidth(symbol)) / 2;
        int ty = y + (cell - fm.getHeight()) / 2 + fm.getAscent();
        if (piece.getSide() == Side.WHITE) {
            g.setColor(new Color(50, 50, 50));
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    g.drawString(symbol, tx + dx, ty + dy);
                }
            }
            g.setColor(Color.WHITE);
        } else {
            g.setColor(new Color(25, 25, 25));
        }
        g.drawString(symbol, tx, ty);
    }

    // 빈 칸은 파란 점, 상대 기물이 있는 칸(잡을 수 있는 칸)은 파란 테두리
    private void drawHint(Graphics2D g, boolean capture, int x, int y, int cell) {
        g.setColor(HINT);
        if (capture) {
            g.setStroke(new BasicStroke(4));
            g.drawOval(x + 5, y + 5, cell - 10, cell - 10);
        } else {
            int d = cell / 3;
            g.fillOval(x + (cell - d) / 2, y + (cell - d) / 2, d, d);
        }
    }
}
