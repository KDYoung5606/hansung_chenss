// 2271323 김동영
package chenss.server;

import chenss.common.Board;
import chenss.common.ChessMessage;
import chenss.common.Move;
import chenss.common.MoveRecord;
import chenss.common.PieceColor;
import chenss.common.RoomInfo;
import chenss.common.RoomState;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// 방 하나 = 선수 자리 2개 + 관전자 + 한 판의 상태. 판과 수 기록은 서버만 들고 있다.
// 관전자가 특정 수에서 새 방을 만들 때는 이 방의 수 기록 앞부분을 복사해 간다 (forkOf)
// 모든 호출은 ChessServer의 락 안에서 이루어진다
public class GameRoom {
  static final int CHANCE_COOLDOWN_MOVES = 4; // 미션 후 4수 동안은 새 찬스 칸이 생기지 않는다
  // 아래 값들은 테스트에서 바꿀 수 있도록 상수로 두지 않았다
  // 서버 실행 시 -Dchenss.chanceScoreLimit=100 처럼 주면 기물을 많이 잡지 않아도 찬스를 확인할 수 있다
  static int chanceScoreLimit = Integer.getInteger("chenss.chanceScoreLimit", 25); // 이 값 이하가 되면 찬스 칸 생성
  // 서버 실행 시 -Dchenss.chanceEveryMove=true 를 주면 한 수 둘 때마다 미션이 시작된다 (테스트용)
  static boolean chanceEveryMove = Boolean.getBoolean("chenss.chanceEveryMove");
  static int missionSeconds = 20;             // 미션 제한 시간(초)

  private final int id;
  private final String name;
  private Board board = new Board();
  private final List<MoveRecord> history = new ArrayList<>();
  private final Random random = new Random();

  private ChessServer.ClientHandler host;
  private ChessServer.ClientHandler white;
  private ChessServer.ClientHandler black;
  private final List<ChessServer.ClientHandler> spectators = new ArrayList<>();
  private boolean whiteReady = false;
  private boolean blackReady = false;
  private boolean playing = false;
  private boolean preloaded = false; // 분기로 만든 방의 첫 게임은 가져온 판에서 시작한다

  // 찬스 칸은 서버만 알고 있다 (클라이언트에는 보내지 않아 깜짝 이벤트가 된다)
  private int hiddenRow = -1;
  private int hiddenCol = -1;
  private int cooldown = 0;
  private Mission mission;
  private PieceColor extraMoveFor = null; // 한 번 더 이동 효과를 받은 편

  public GameRoom(int id, String name) {
    this.id = id;
    this.name = name;
  }

  // source 방의 수 기록 앞 count개를 가져와 그 판에서 시작하는 새 방을 만든다
  public static GameRoom forkOf(GameRoom source, int id, int count) {
    GameRoom room = new GameRoom(id, "방 " + id + " (방 " + source.id + "의 " + count + "수에서 분기)");
    room.history.addAll(source.history.subList(0, count));
    room.board = Board.replay(room.history.toArray(new MoveRecord[0]), count);
    room.preloaded = true;
    return room;
  }

  public int getId() {
    return id;
  }

  public boolean isPlaying() {
    return playing;
  }

  // ---------- 자리 ----------

  public ChessServer.ClientHandler getHost() {
    return host;
  }

  // 선수 자리에 앉힌다 (관전자였다면 관전 목록에서 뺀다). 앉은 색을 돌려주고, 자리가 없으면 null
  public PieceColor sit(ChessServer.ClientHandler player) {
    PieceColor color;
    if (white == null) {
      white = player;
      whiteReady = false;
      color = PieceColor.WHITE;
    } else if (black == null) {
      black = player;
      blackReady = false;
      color = PieceColor.BLACK;
    } else {
      return null;
    }
    spectators.remove(player);
    if (host == null) {
      host = player;
    }
    return color;
  }

  public void addSpectator(ChessServer.ClientHandler member) {
    spectators.add(member);
    if (host == null) {
      host = member;
    }
  }

  // 방에서 내보낸다. 방장이었다면 다음 사람에게 넘긴다 (선수 먼저, 없으면 관전자)
  public void remove(ChessServer.ClientHandler member) {
    if (white == member) {
      white = null;
      whiteReady = false;
    } else if (black == member) {
      black = null;
      blackReady = false;
    } else {
      spectators.remove(member);
    }
    if (host == member) {
      host = white != null ? white : black != null ? black : spectators.isEmpty() ? null : spectators.get(0);
    }
  }

  public PieceColor seatOf(ChessServer.ClientHandler member) {
    if (white == member) {
      return PieceColor.WHITE;
    }
    return black == member ? PieceColor.BLACK : null;
  }

  public boolean isSpectator(ChessServer.ClientHandler member) {
    return spectators.contains(member);
  }

  public boolean hasFreeSeat() {
    return white == null || black == null;
  }

  public boolean isEmpty() {
    return white == null && black == null && spectators.isEmpty();
  }

  public List<ChessServer.ClientHandler> getPlayers() {
    List<ChessServer.ClientHandler> players = new ArrayList<>();
    if (white != null) {
      players.add(white);
    }
    if (black != null) {
      players.add(black);
    }
    return players;
  }

  public List<ChessServer.ClientHandler> getMembers() {
    List<ChessServer.ClientHandler> members = getPlayers();
    members.addAll(spectators);
    return members;
  }

  public void broadcast(ChessMessage message) {
    for (ChessServer.ClientHandler member : getMembers()) {
      member.sendMessage(message);
    }
  }

  public void broadcastToPlayers(ChessMessage message) {
    for (ChessServer.ClientHandler player : getPlayers()) {
      player.sendMessage(message);
    }
  }

  // ---------- 준비 / 시작 ----------

  // 방장이 아닌 선수의 준비 상태를 바꾼다
  public void toggleReady(ChessServer.ClientHandler player) {
    if (white == player) {
      whiteReady = !whiteReady;
    } else if (black == player) {
      blackReady = !blackReady;
    }
  }

  // 방장이 선수로 앉아 있고, 두 자리가 차고, 방장이 아닌 선수가 준비를 마쳤을 때
  public boolean canStart() {
    if (playing || white == null || black == null || (host != white && host != black)) {
      return false;
    }
    return host == white ? blackReady : whiteReady;
  }

  public void startGame() {
    playing = true;
    whiteReady = false;
    blackReady = false;
    if (!preloaded) {
      board = new Board();
      history.clear();
    }
    preloaded = false;
    hiddenRow = -1;
    hiddenCol = -1;
    cooldown = 0;
    mission = null;
    extraMoveFor = null;
  }

  // 게임이 끝나면 방은 그대로 두고 대기 상태로 돌아간다 (판은 마지막 모습 그대로 보여 준다)
  public void finishGame() {
    playing = false;
    whiteReady = false;
    blackReady = false;
    mission = null;
    extraMoveFor = null;
    hiddenRow = -1;
    hiddenCol = -1;
  }

  // ---------- 이동 ----------

  // 게임 중이고, 미션 중이 아니고, 내 차례이고, 합법적인 이동일 때만 적용하고 기록한다
  public boolean tryMove(PieceColor color, Move move) {
    if (!playing || mission != null || board.getTurn() != color || !board.applyMove(move)) {
      return false;
    }
    // 한 번 더 이동: 효과를 받은 편이 이동하면 차례를 넘기지 않고 효과를 소모한다
    if (extraMoveFor == color && board.getWinner() == null) {
      board.setTurn(color);
      extraMoveFor = null;
    }
    history.add(new MoveRecord(move, color, board.getTurn()));
    updateChance(move);
    return true;
  }

  // 이동 후 찬스 상태 갱신: 찬스 칸에 도착하면 미션 시작, 아니면 쿨다운/찬스 칸 생성
  private void updateChance(Move move) {
    if (board.getWinner() != null) {
      return;
    }
    if (chanceEveryMove) {
      mission = new CalcMission(missionSeconds);
      return;
    }
    if (move.getToRow() == hiddenRow && move.getToCol() == hiddenCol) {
      hiddenRow = -1;
      hiddenCol = -1;
      cooldown = CHANCE_COOLDOWN_MOVES;
      mission = new CalcMission(missionSeconds);
      return;
    }
    if (cooldown > 0) {
      cooldown--;
    }
    int lowest = Math.min(board.getScore(PieceColor.WHITE), board.getScore(PieceColor.BLACK));
    if (cooldown == 0 && hiddenRow < 0 && lowest <= chanceScoreLimit) {
      pickHiddenSquare();
    }
  }

  // 지금 기물이 없는 칸 중에서 무작위로 고른다
  private void pickHiddenSquare() {
    List<int[]> empty = new ArrayList<>();
    for (int r = 0; r < Board.SIZE; r++) {
      for (int c = 0; c < Board.SIZE; c++) {
        if (board.getPiece(r, c) == null) {
          empty.add(new int[] {r, c});
        }
      }
    }
    int[] pick = empty.get(random.nextInt(empty.size()));
    hiddenRow = pick[0];
    hiddenCol = pick[1];
  }

  // 테스트용
  boolean hasHiddenSquare() {
    return hiddenRow >= 0;
  }

  // 테스트용: 찬스 칸을 직접 지정
  void setHiddenSquare(int row, int col) {
    hiddenRow = row;
    hiddenCol = col;
    cooldown = 0;
  }

  public Mission getMission() {
    return mission;
  }

  public void endMission() {
    mission = null;
  }

  public PieceColor getTurn() {
    return board.getTurn();
  }

  public PieceColor getWinner() {
    return board.getWinner();
  }

  public int getScore(PieceColor color) {
    return board.getScore(color);
  }

  public int getMoveCount() {
    return history.size();
  }

  // 이 수까지의 판이 아직 끝나지 않은 판이어야 거기서 새 방을 만들 수 있다 (1 ~ 기록 수)
  public boolean canForkAt(int count) {
    if (count < 1 || count > history.size()) {
      return false;
    }
    return Board.replay(history.toArray(new MoveRecord[0]), count).getWinner() == null;
  }

  public void grantExtraMove(PieceColor color) {
    extraMoveFor = color;
  }

  // ---------- 클라이언트에 보낼 모습 ----------

  public RoomInfo toInfo() {
    return new RoomInfo(id, name, getPlayers().size(), spectators.size(), playing);
  }

  public RoomState toState() {
    String[] spectatorNames = new String[spectators.size()];
    for (int i = 0; i < spectatorNames.length; i++) {
      spectatorNames[i] = spectators.get(i).name;
    }
    return new RoomState(id, name, nameOf(host), nameOf(white), nameOf(black), whiteReady, blackReady,
        spectatorNames, playing, board.getTurn(), history.toArray(new MoveRecord[0]));
  }

  private static String nameOf(ChessServer.ClientHandler member) {
    return member == null ? null : member.name;
  }
}
