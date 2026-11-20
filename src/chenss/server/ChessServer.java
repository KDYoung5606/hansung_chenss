// 2271323 김동영
package chenss.server;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.GameEndReason;
import chenss.common.MessageType;
import chenss.common.Move;
import chenss.common.PieceColor;
import chenss.common.Role;
import chenss.common.RoomInfo;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.Vector;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

public class ChessServer extends JFrame {

  private static final int MAX_NAME_LENGTH = 10;
  private static final int MAX_CHAT_LENGTH = 200;

  private JTextArea t_display;
  private JButton b_exit;
  private ServerSocket serverSocket;
  private int port;
  private JButton b_connect;
  private JButton b_disconnect;
  private Thread serverThread = null;
  private Vector<ClientHandler> users = new Vector<ClientHandler>();

  // 방 목록. 아래 방/게임 관련 메서드는 모두 synchronized로 한 번에 하나씩만 실행된다
  private Map<Integer, GameRoom> rooms = new LinkedHashMap<Integer, GameRoom>();
  private int nextRoomId = 1;

  public ChessServer(int port) {
    this(port, 100, 100);
  }

  public ChessServer(int port, int x, int y) {
    super("Chenss Server");
    this.port = port;
    this.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    this.setBounds(x, y, 480, 230);

    buildGUI();

    this.setVisible(true);
  }

  private void buildGUI() {
    add(createDisplayPanel(), BorderLayout.CENTER);
    add(createControlPanel(), BorderLayout.SOUTH);
  }

  private JPanel createDisplayPanel() {
    t_display = new JTextArea();
    t_display.setEditable(false);
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(new JScrollPane(t_display), BorderLayout.CENTER);
    return panel;
  }

  private JPanel createControlPanel() {
    JPanel panel = new JPanel(new GridLayout(1, 0));

    b_connect = new JButton("서버 실행");
    b_connect.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        runServer();
        b_connect.setEnabled(false);
        b_disconnect.setEnabled(true);
        b_exit.setEnabled(false);
      }
    });

    b_disconnect = new JButton("서버 종료");
    b_disconnect.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        disconnect();
        b_connect.setEnabled(true);
        b_disconnect.setEnabled(false);
        b_exit.setEnabled(true);
      }
    });
    b_disconnect.setEnabled(false);

    b_exit = new JButton("종료");
    b_exit.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        System.exit(0);
      }
    });

    panel.add(b_connect);
    panel.add(b_disconnect);
    panel.add(b_exit);
    return panel;
  }

  public void runServer() {
    serverThread = new Thread(new Runnable() {
      @Override
      public void run() {
        startServer();
      }
    });
    serverThread.start();
  }

  private void disconnect() {
    try {
      serverThread = null;
      serverSocket.close();
      for (ClientHandler user : new Vector<ClientHandler>(users)) {
        user.closeSocket();
      }
    } catch (IOException e) {
      System.err.println("<서버 닫기 오류 > : " + e.getMessage());
      System.exit(-1);
    }
  }

  public void startServer() {
    try {
      serverSocket = new ServerSocket(port);
      printDisplay("서버가 시작되었습니다: " + InetAddress.getLocalHost().getHostAddress());
      while (serverThread == Thread.currentThread()) {
        Socket clientSocket = serverSocket.accept();
        ClientHandler clientHandler = new ClientHandler(clientSocket);
        users.add(clientHandler);
        clientHandler.start();
      }
    } catch (IOException e) {
      printDisplay("서버가 종료되었습니다.");
    }
  }

  private void printDisplay(String text) {
    t_display.append(text + "\n");
    t_display.setCaretPosition(t_display.getDocument().getLength());
  }

  // ---------- 대기방(로비) ----------

  private RoomInfo[] roomInfos() {
    RoomInfo[] infos = new RoomInfo[rooms.size()];
    int i = 0;
    for (GameRoom room : rooms.values()) {
      infos[i++] = room.toInfo();
    }
    return infos;
  }

  // 로그인했고 방에 들어가지 않은(대기방에 있는) 접속자 모두에게 현재 방 목록을 보낸다
  private void broadcastRoomList() {
    ChessMessage message = ChessMessage.roomList(roomInfos());
    for (ClientHandler user : users) {
      if (user.name != null && user.room == null) {
        user.sendMessage(message);
      }
    }
  }

  private void sendRoomState(GameRoom room) {
    room.broadcast(ChessMessage.roomState(room.toState()));
  }

  private void sendError(ClientHandler handler, ErrorCode code, String text) {
    handler.sendMessage(ChessMessage.error(code, text));
  }

  // 테스트용: 방 번호로 방을 찾는다
  synchronized GameRoom findRoom(int roomId) {
    return rooms.get(roomId);
  }

  // ---------- 로그인 ----------

  // 이름 규칙(1~10자, 공백만 불가)을 확인하고, 이미 접속 중인 이름이면 막는다
  private synchronized void handleLogin(ClientHandler handler, String text) {
    if (handler.name != null) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "이미 로그인했습니다.");
      return;
    }
    String name = text == null ? "" : text.trim();
    if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
      sendError(handler, ErrorCode.NAME_INVALID, "이름은 1~" + MAX_NAME_LENGTH + "자로 입력하세요.");
      return;
    }
    for (ClientHandler user : users) {
      if (user != handler && name.equalsIgnoreCase(user.name)) {
        sendError(handler, ErrorCode.NAME_TAKEN, "해당 이름은 현재 사용중입니다. 다른 이름을 사용하세요.");
        return;
      }
    }
    handler.name = name;
    printDisplay(name + " 로그인. 현재 접속자 수 " + users.size());
    handler.sendMessage(ChessMessage.loginOk(name));
    handler.sendMessage(ChessMessage.roomList(roomInfos()));
  }

  // 로그인하지 않은 접속자의 요청은 거절한다
  private boolean requireLogin(ClientHandler handler) {
    if (handler.name == null) {
      sendError(handler, ErrorCode.NOT_LOGGED_IN, "먼저 로그인하세요.");
      return false;
    }
    return true;
  }

  // ---------- 방 ----------

  private synchronized void handleCreateRoom(ClientHandler handler) {
    if (handler.room != null) {
      sendError(handler, ErrorCode.ROOM_UNAVAILABLE, "이미 방에 들어가 있습니다.");
      return;
    }
    GameRoom room = new GameRoom(nextRoomId, "방 " + nextRoomId);
    nextRoomId++;
    rooms.put(room.getId(), room);
    room.sit(handler);
    handler.room = room;
    printDisplay("방 " + room.getId() + " 생성 (방장 " + handler.name + ")");
    sendRoomState(room);
    broadcastRoomList();
  }

  // 선수로 참여하거나 관전으로 들어간다
  private synchronized void handleJoinRoom(ClientHandler handler, int roomId, Role role) {
    GameRoom room = rooms.get(roomId);
    if (handler.room != null || room == null || role == null) {
      sendError(handler, ErrorCode.ROOM_UNAVAILABLE, "입장할 수 없는 방입니다.");
      return;
    }
    if (role == Role.PLAYER) {
      if (room.isPlaying()) {
        sendError(handler, ErrorCode.SEAT_UNAVAILABLE, "게임 중인 방에는 선수로 참여할 수 없습니다. 관전으로 입장하세요.");
        return;
      }
      if (!room.hasFreeSeat()) {
        sendError(handler, ErrorCode.SEAT_UNAVAILABLE, "선수 자리가 모두 찼습니다. 관전으로 입장하세요.");
        return;
      }
      room.sit(handler);
    } else {
      room.addSpectator(handler);
    }
    handler.room = room;
    room.broadcast(ChessMessage.system(handler.name + "님이 입장했습니다. (" + (role == Role.PLAYER ? "선수" : "관전") + ")"));
    printDisplay("방 " + room.getId() + " : " + handler.name + " 입장 (" + role + ")");
    sendRoomState(room);
    broadcastRoomList();
  }

  // 관전자가 빈 선수 자리에 앉는다 (게임 중에는 불가)
  private synchronized void handleSit(ClientHandler handler) {
    GameRoom room = handler.room;
    if (room == null || !room.isSpectator(handler)) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "관전 중인 사람만 참여할 수 있습니다.");
    } else if (room.isPlaying() || !room.hasFreeSeat()) {
      sendError(handler, ErrorCode.SEAT_UNAVAILABLE, "지금은 선수 자리에 앉을 수 없습니다.");
    } else {
      room.sit(handler);
      room.broadcast(ChessMessage.system(handler.name + "님이 선수로 참여했습니다."));
      printDisplay("방 " + room.getId() + " : " + handler.name + " 선수로 참여");
      sendRoomState(room);
      broadcastRoomList();
    }
  }

  // 방장이 아닌 선수가 준비 / 준비 취소
  private synchronized void handleReady(ClientHandler handler) {
    GameRoom room = handler.room;
    if (room == null || room.seatOf(handler) == null || room.getHost() == handler || room.isPlaying()) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "지금은 준비할 수 없습니다.");
      return;
    }
    room.toggleReady(handler);
    sendRoomState(room);
  }

  // 방장이 게임 시작
  private synchronized void handleStartGame(ClientHandler handler) {
    GameRoom room = handler.room;
    if (room == null || room.getHost() != handler || room.seatOf(handler) == null) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "방장만 게임을 시작할 수 있습니다.");
      return;
    }
    if (!room.canStart()) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "상대 선수가 없거나 아직 준비하지 않았습니다.");
      return;
    }
    room.startGame();
    room.broadcast(ChessMessage.system("게임을 시작합니다."));
    printDisplay("방 " + room.getId() + " : 게임 시작");
    sendRoomState(room);
    broadcastRoomList();
  }

  // 관전자가 count수까지의 판을 들고 나가 새 방을 만든다. 원래 방의 게임은 그대로 계속된다
  private synchronized void handleForkRoom(ClientHandler handler, int count) {
    GameRoom source = handler.room;
    if (source == null || !source.isSpectator(handler)) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "관전 중인 사람만 새 방을 만들 수 있습니다.");
      return;
    }
    if (!source.canForkAt(count)) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "그 수에서는 새 방을 만들 수 없습니다.");
      return;
    }
    GameRoom fork = GameRoom.forkOf(source, nextRoomId, count);
    nextRoomId++;
    leaveRoom(handler);
    rooms.put(fork.getId(), fork);
    fork.sit(handler);
    handler.room = fork;
    source.broadcast(ChessMessage.system(handler.name + "님이 " + count + "수에서 새 방(방 " + fork.getId() + ")을 만들었습니다."));
    printDisplay("방 " + fork.getId() + " 생성: 방 " + source.getId() + "의 " + count + "수에서 분기 (방장 " + handler.name + ")");
    sendRoomState(fork);
    broadcastRoomList();
  }

  // 방 나가기 요청. 끝나면 대기방으로 돌려보낸다
  private synchronized void handleLeaveRoom(ClientHandler handler) {
    leaveRoom(handler);
    handler.sendMessage(ChessMessage.lobby());
    handler.sendMessage(ChessMessage.roomList(roomInfos()));
  }

  // 방에서 빠진다. 게임 중인 선수가 나가면 남은 선수가 이긴다. 방은 아무도 없을 때만 사라진다
  private void leaveRoom(ClientHandler handler) {
    GameRoom room = handler.room;
    if (room == null) {
      return;
    }
    PieceColor seat = room.seatOf(handler);
    boolean wasPlaying = room.isPlaying();
    room.remove(handler);
    handler.room = null;

    if (room.isEmpty()) {
      rooms.remove(room.getId());
      printDisplay("방 " + room.getId() + " 삭제");
    } else {
      room.broadcast(ChessMessage.system(handler.name + "님이 나갔습니다."));
      if (wasPlaying && seat != null) {
        endGame(room, seat.opposite(), GameEndReason.LEAVE);
      } else {
        sendRoomState(room);
      }
    }
    broadcastRoomList();
  }

  // ---------- 게임 ----------

  private synchronized void handleMove(ClientHandler handler, Move move) {
    GameRoom room = handler.room;
    PieceColor seat = room == null ? null : room.seatOf(handler);
    if (seat == null || !room.isPlaying()) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "게임 중인 선수만 둘 수 있습니다.");
      return;
    }
    if (room.getMission() != null) {
      sendError(handler, ErrorCode.MISSION_IN_PROGRESS, "미션이 진행 중입니다.");
      return;
    }
    if (!room.tryMove(seat, move)) {
      sendError(handler, ErrorCode.INVALID_MOVE, "둘 수 없는 이동입니다.");
      return;
    }
    printDisplay("방 " + room.getId() + " : " + handler.name + " " + move + " (" + room.getMoveCount() + "수)");
    if (room.getWinner() == null && room.getTurn() == seat) {
      // 이동했는데도 차례가 그대로면 한 번 더 이동 효과를 쓴 것
      room.broadcast(ChessMessage.system(handler.name + "님이 한 번 더 이동합니다."));
    }
    sendRoomState(room);

    if (room.getWinner() != null) {
      endGame(room, room.getWinner(), GameEndReason.CAPTURE);
    } else if (room.getMission() != null) {
      startMission(room);
    }
  }

  private synchronized void handleResign(ClientHandler handler) {
    GameRoom room = handler.room;
    PieceColor seat = room == null ? null : room.seatOf(handler);
    if (seat == null || !room.isPlaying()) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "게임 중인 선수만 항복할 수 있습니다.");
      return;
    }
    endGame(room, seat.opposite(), GameEndReason.RESIGN);
  }

  // 게임을 끝낸다. 방은 그대로 두고 대기 상태로 돌아가며, 방 안 모두에게 결과를 알린다
  private void endGame(GameRoom room, PieceColor winner, GameEndReason reason) {
    printDisplay("방 " + room.getId() + " : " + winner + " 승리 (" + reason + ")");
    room.finishGame();
    room.broadcast(ChessMessage.gameOver(winner, reason));
    sendRoomState(room);
    broadcastRoomList();
  }

  private synchronized void handleChat(ClientHandler handler, String text) {
    if (handler.room == null) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "방에 들어간 뒤 채팅할 수 있습니다.");
      return;
    }
    if (text == null || text.trim().isEmpty()) {
      return;
    }
    String trimmed = text.trim();
    if (trimmed.length() > MAX_CHAT_LENGTH) {
      trimmed = trimmed.substring(0, MAX_CHAT_LENGTH);
    }
    printDisplay("방 " + handler.room.getId() + " : " + handler.name + " : " + trimmed);
    handler.room.broadcast(ChessMessage.chat(handler.name + " : " + trimmed));
  }

  // ---------- 찬스 미션 ----------

  // 선수에게 미션을 보내고(관전자에게는 안내만), 제한 시간이 지나면 승자 없이 끝낸다
  private void startMission(final GameRoom room) {
    final Mission mission = room.getMission();
    printDisplay("방 " + room.getId() + " : 찬스 미션 시작 (" + mission.getInfo().getType() + ")");
    room.broadcast(ChessMessage.system("찬스 미션이 시작되었습니다!"));
    room.broadcastToPlayers(ChessMessage.missionStart(mission.getInfo()));

    new Timer(true).schedule(new TimerTask() {
      @Override
      public void run() {
        synchronized (ChessServer.this) {
          // 그 사이 미션이 끝났거나 방이 사라졌으면 아무것도 하지 않는다
          if (rooms.get(room.getId()) == room && room.getMission() == mission) {
            finishMission(room, null);
          }
        }
      }
    }, mission.getInfo().getSeconds() * 1000L);
  }

  // 먼저 맞힌 선수가 승자. 틀린 답에는 WRONG_ANSWER를 돌려준다
  private synchronized void handleMissionAnswer(ClientHandler handler, String answer) {
    GameRoom room = handler.room;
    if (room == null || room.seatOf(handler) == null || room.getMission() == null || answer == null) {
      sendError(handler, ErrorCode.NOT_ALLOWED, "진행 중인 미션이 없습니다.");
      return;
    }
    if (room.getMission().isCorrect(answer)) {
      finishMission(room, room.seatOf(handler));
    } else {
      sendError(handler, ErrorCode.WRONG_ANSWER, "오답입니다. 다시 입력하세요.");
    }
  }

  // 미션 종료. 점수가 낮은 쪽이 이기면 '한 번 더 이동' 혜택을 받는다 (변신 효과는 아직 구현 전)
  private void finishMission(GameRoom room, PieceColor winner) {
    room.endMission();
    String text;
    if (winner == null) {
      text = "시간 초과! 아무도 맞히지 못했습니다.";
    } else if (room.getScore(winner) < room.getScore(winner.opposite())) {
      room.grantExtraMove(winner);
      text = winner + " 승리! 점수가 낮은 쪽이 이겨 '한 번 더 이동' 혜택을 받습니다.";
    } else {
      text = winner + " 승리! 점수가 높은 쪽이 이겨 혜택은 없습니다.";
    }
    printDisplay("방 " + room.getId() + " : 미션 종료 - " + text);
    room.broadcastToPlayers(ChessMessage.missionResult(winner, text));
    room.broadcast(ChessMessage.system(text));
  }

  // ---------- 접속 종료 ----------

  // 접속이 끊어진 경우: 방에서 빠지고 접속자 목록에서 제거
  private synchronized void handleDisconnect(ClientHandler handler) {
    users.remove(handler);
    leaveRoom(handler);
    printDisplay((handler.name == null ? "접속자" : handler.name) + " 퇴장. 현재 접속자 수 " + users.size());
  }

  // 로그인 이름과 방(room)은 ChessServer의 synchronized 메서드 안에서만 바꾼다
  class ClientHandler extends Thread {
    private Socket clientSocket;
    private ObjectOutputStream out;
    String name;
    GameRoom room;

    public ClientHandler(Socket clientSocket) {
      this.clientSocket = clientSocket;
    }

    private void receiveMessages(Socket cs) {
      try {
        // 양쪽이 출력 스트림을 먼저 만들어 flush해야 서로 기다리다 멈추지 않는다
        out = new ObjectOutputStream(cs.getOutputStream());
        out.flush();
        ObjectInputStream in = new ObjectInputStream(cs.getInputStream());
        in.setObjectInputFilter(ChessMessage.INPUT_FILTER);

        printDisplay("새 접속자. 현재 접속자 수 " + users.size());

        ChessMessage message;
        while ((message = (ChessMessage) in.readObject()) != null) {
          if (message.getType() == MessageType.LOGIN) {
            handleLogin(this, message.getText());
            continue;
          }
          if (!requireLogin(this)) {
            continue;
          }
          switch (message.getType()) {
            case CREATE_ROOM:
              handleCreateRoom(this);
              break;
            case JOIN_ROOM:
              handleJoinRoom(this, message.getRoomId(), message.getRole());
              break;
            case SIT:
              handleSit(this);
              break;
            case READY:
              handleReady(this);
              break;
            case START_GAME:
              handleStartGame(this);
              break;
            case LEAVE_ROOM:
              handleLeaveRoom(this);
              break;
            case FORK_ROOM:
              handleForkRoom(this, message.getMoveCount());
              break;
            case RESIGN:
              handleResign(this);
              break;
            case MOVE:
              handleMove(this, message.getMove());
              break;
            case MISSION_ANSWER:
              handleMissionAnswer(this, message.getText());
              break;
            case CHAT:
              handleChat(this, message.getText());
              break;
            default:
              break;
          }
        }
      } catch (IOException | ClassNotFoundException e) {
        // 접속이 끊어진 경우 run()에서 정리
      }
    }

    // 다른 접속자의 스레드에서도 보내므로 한 번에 하나씩만 쓴다
    public synchronized void sendMessage(ChessMessage msg) {
      try {
        if (out != null) {
          out.writeObject(msg);
          out.flush();
        }
      } catch (IOException e) {
        System.err.println("<서버 메시지 전송 오류 > : " + e.getMessage());
      }
    }

    public void closeSocket() {
      try {
        clientSocket.close();
      } catch (IOException e) {
        System.err.println("<클라이언트 닫기 오류 > : " + e.getMessage());
      }
    }

    @Override
    public void run() {
      receiveMessages(clientSocket);
      handleDisconnect(this);
      closeSocket();
    }
  }

  // 인자: [x] [y]. 한 PC에서 클라이언트와 겹치지 않게 서버 창 위치를 줄 수 있다
  public static void main(String[] args) {
    int port = 54321;
    int x = args.length > 0 ? Integer.parseInt(args[0]) : 100;
    int y = args.length > 1 ? Integer.parseInt(args[1]) : 100;
    new ChessServer(port, x, y);
  }
}
