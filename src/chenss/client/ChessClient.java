// 2271323 김동영
package chenss.client;

import chenss.common.Board;
import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.GameEndReason;
import chenss.common.Move;
import chenss.common.MoveRecord;
import chenss.common.PieceColor;
import chenss.common.Role;
import chenss.common.RoomInfo;
import chenss.common.RoomState;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

public class ChessClient extends JFrame {

  private static final String LOGIN_CARD = "LOGIN";
  private static final String LOBBY_CARD = "LOBBY";
  private static final String ROOM_CARD = "ROOM";

  private CardLayout cardLayout;
  private JPanel cardPanel;
  private BoardPanel boardPanel;

  // 접속
  private JTextField t_host;
  private JTextField t_port;
  private JButton b_connect;
  private JButton b_disconnect;

  // 로그인 화면
  private JTextField t_name;
  private JLabel l_loginMessage;
  private JButton b_login;

  // 대기방 화면
  private DefaultListModel<RoomInfo> roomListModel;
  private JList<RoomInfo> roomList;
  private JLabel l_lobbyMessage;
  private JButton b_createRoom;
  private JButton b_joinRoom;

  // 방 화면
  private JLabel l_roomName;
  private JLabel l_host;
  private JLabel l_white;
  private JLabel l_black;
  private JLabel l_spectators;
  private JLabel l_turn;
  private JLabel l_lastMove;
  private JTextArea t_display;
  private JTextField t_input;
  private JButton b_send;
  private DefaultListModel<String> historyListModel;
  private JList<String> historyList;
  private JLabel l_preview;
  private JButton b_live;
  private JButton b_fork;
  private JButton b_ready;
  private JButton b_start;
  private JButton b_sit;
  private JButton b_resign;
  private JButton b_leaveRoom;
  private JButton b_exit;

  private ServerConnection connection;
  private MissionDialog missionDialog;
  private boolean connected = false;
  private boolean loggedIn = false;
  private String myName;
  private RoomState roomState;          // 지금 들어가 있는 방의 최신 상태 (방 밖이면 null)
  private PieceColor myColor;           // 선수일 때의 색, 관전 중이면 null
  private MoveRecord[] history = new MoveRecord[0];
  private boolean updatingHistory = false;

  public ChessClient(int x, int y, int width, int height) {
    super("Chenss Client");
    this.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
    this.addWindowListener(new WindowAdapter() {
      @Override
      public void windowClosing(WindowEvent e) {
        exitProgram();
      }
    });
    this.setBounds(x, y, width, height);

    buildGUI();
    showLobby();

    this.setVisible(true);
  }

  private void buildGUI() {
    cardLayout = new CardLayout();
    cardPanel = new JPanel(cardLayout);
    cardPanel.add(createLoginPanel(), LOGIN_CARD);
    cardPanel.add(createLobbyPanel(), LOBBY_CARD);
    cardPanel.add(createRoomPanel(), ROOM_CARD);

    add(createConnectPanel(), BorderLayout.NORTH);
    add(cardPanel, BorderLayout.CENTER);
    add(createControlPanel(), BorderLayout.SOUTH);
  }

  // ---------- 화면 만들기: 접속, 로그인, 대기방 ----------

  private JPanel createConnectPanel() {
    JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT));

    t_host = new JTextField("localhost", 12);
    t_port = new JTextField("54321", 5);

    b_connect = new JButton("접속하기");
    b_connect.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        connectToServer();
      }
    });

    b_disconnect = new JButton("접속끊기");
    b_disconnect.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        if (confirmForfeit("접속을 끊으시면 게임에서 지게 됩니다.")) {
          disconnectFromServer();
          showLobbyMessage("접속을 끊었습니다.");
        }
      }
    });

    panel.add(new JLabel("서버 주소 :"));
    panel.add(t_host);
    panel.add(new JLabel("포트 :"));
    panel.add(t_port);
    panel.add(b_connect);
    panel.add(b_disconnect);
    return panel;
  }

  // 로그인 화면: 이름을 입력한다. 같은 이름이 접속 중이면 서버가 거절한다
  private JPanel createLoginPanel() {
    JPanel panel = new JPanel(new GridLayout(0, 1, 0, 8));
    panel.setPreferredSize(new Dimension(320, 190));

    t_name = new JTextField(10);
    t_name.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        login();
      }
    });

    b_login = new JButton("로그인");
    b_login.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        login();
      }
    });

    l_loginMessage = new JLabel(" ", SwingConstants.CENTER);
    panel.add(new JLabel("이름 (1~10자)", SwingConstants.CENTER));
    panel.add(t_name);
    panel.add(b_login);
    panel.add(l_loginMessage);

    // 창이 커져도 입력칸이 늘어나지 않도록 가운데에 고정 크기로 놓는다
    JPanel centered = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 60));
    centered.add(panel);
    return centered;
  }

  // 대기방(로비): 방 목록을 보고 입장하거나 새로 만든다
  private JPanel createLobbyPanel() {
    JPanel panel = new JPanel(new BorderLayout());
    panel.setBorder(BorderFactory.createTitledBorder("게임 대기방"));

    roomListModel = new DefaultListModel<RoomInfo>();
    roomList = new JList<RoomInfo>(roomListModel);
    roomList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    roomList.addMouseListener(new MouseAdapter() {
      @Override
      public void mouseClicked(MouseEvent e) {
        if (e.getClickCount() == 2) {
          joinSelectedRoom();
        }
      }
    });
    panel.add(new JScrollPane(roomList), BorderLayout.CENTER);

    JPanel bottom = new JPanel(new BorderLayout());
    l_lobbyMessage = new JLabel(" ");
    bottom.add(l_lobbyMessage, BorderLayout.NORTH);
    bottom.add(createLobbyButtonPanel(), BorderLayout.CENTER);
    panel.add(bottom, BorderLayout.SOUTH);
    return panel;
  }

  private JPanel createLobbyButtonPanel() {
    JPanel panel = new JPanel(new GridLayout(1, 0));

    b_createRoom = new JButton("방 만들기");
    b_createRoom.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        connection.send(ChessMessage.createRoom());
      }
    });

    b_joinRoom = new JButton("입장");
    b_joinRoom.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        joinSelectedRoom();
      }
    });

    panel.add(b_createRoom);
    panel.add(b_joinRoom);
    return panel;
  }

  // ---------- 화면 만들기: 방 ----------

  // 방 화면: 체스판 + 방 정보/채팅/수 기록 + 방 버튼
  private JPanel createRoomPanel() {
    JPanel panel = new JPanel(new BorderLayout());
    panel.add(createBoardPanel(), BorderLayout.CENTER);
    panel.add(createSidePanel(), BorderLayout.EAST);
    panel.add(createRoomButtonPanel(), BorderLayout.SOUTH);
    return panel;
  }

  private JPanel createBoardPanel() {
    boardPanel = new BoardPanel();
    boardPanel.setMoveListener(new BoardPanel.MoveListener() {
      @Override
      public void onMoveRequested(Move move) {
        connection.send(ChessMessage.move(move));
      }
    });
    return boardPanel;
  }

  private JPanel createSidePanel() {
    JPanel panel = new JPanel(new BorderLayout());
    panel.setPreferredSize(new Dimension(250, 0));
    panel.add(createRoomInfoPanel(), BorderLayout.NORTH);

    JTabbedPane tabs = new JTabbedPane();
    tabs.addTab("채팅", createChatPanel());
    tabs.addTab("수 기록", createHistoryPanel());
    panel.add(tabs, BorderLayout.CENTER);
    return panel;
  }

  private JPanel createRoomInfoPanel() {
    JPanel panel = new JPanel(new GridLayout(0, 1));
    panel.setBorder(BorderFactory.createTitledBorder("ROOM INFO"));

    l_roomName = new JLabel();
    l_host = new JLabel();
    l_white = new JLabel();
    l_black = new JLabel();
    l_spectators = new JLabel();
    l_turn = new JLabel();
    l_lastMove = new JLabel();

    panel.add(l_roomName);
    panel.add(l_host);
    panel.add(l_white);
    panel.add(l_black);
    panel.add(l_spectators);
    panel.add(l_turn);
    panel.add(l_lastMove);
    return panel;
  }

  private JPanel createChatPanel() {
    JPanel panel = new JPanel(new BorderLayout());

    t_display = new JTextArea();
    t_display.setEditable(false);
    t_display.setLineWrap(true);
    panel.add(new JScrollPane(t_display), BorderLayout.CENTER);
    panel.add(createInputPanel(), BorderLayout.SOUTH);
    return panel;
  }

  private JPanel createInputPanel() {
    JPanel panel = new JPanel(new BorderLayout());

    t_input = new JTextField();
    t_input.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        sendChat();
      }
    });

    b_send = new JButton("보내기");
    b_send.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        sendChat();
      }
    });

    panel.add(t_input, BorderLayout.CENTER);
    panel.add(b_send, BorderLayout.EAST);
    return panel;
  }

  // 수 기록: 수를 고르면 그 시점의 판을 내 화면에서만 미리 보고, 관전자는 거기서 새 방을 만들 수 있다
  private JPanel createHistoryPanel() {
    JPanel panel = new JPanel(new BorderLayout());

    historyListModel = new DefaultListModel<String>();
    historyList = new JList<String>(historyListModel);
    historyList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    historyList.addListSelectionListener(new javax.swing.event.ListSelectionListener() {
      @Override
      public void valueChanged(javax.swing.event.ListSelectionEvent e) {
        if (!e.getValueIsAdjusting() && !updatingHistory) {
          showSelectedHistory();
        }
      }
    });
    panel.add(new JScrollPane(historyList), BorderLayout.CENTER);

    JPanel bottom = new JPanel(new GridLayout(0, 1));
    l_preview = new JLabel(" ");

    b_live = new JButton("실시간 판으로 돌아가기");
    b_live.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        historyList.clearSelection();
      }
    });

    b_fork = new JButton("이 시점에서 새 방 만들기");
    b_fork.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        forkFromSelectedMove();
      }
    });

    bottom.add(l_preview);
    bottom.add(b_live);
    bottom.add(b_fork);
    panel.add(bottom, BorderLayout.SOUTH);
    return panel;
  }

  private JPanel createRoomButtonPanel() {
    JPanel panel = new JPanel(new GridLayout(1, 0));

    b_ready = new JButton("준비");
    b_ready.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        connection.send(ChessMessage.ready());
      }
    });

    b_start = new JButton("게임 시작");
    b_start.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        connection.send(ChessMessage.startGame());
      }
    });

    b_sit = new JButton("참여하기");
    b_sit.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        connection.send(ChessMessage.sit());
      }
    });

    b_resign = new JButton("항복");
    b_resign.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        int answer = JOptionPane.showConfirmDialog(ChessClient.this, "항복하시겠습니까?", "항복",
            JOptionPane.YES_NO_OPTION);
        if (answer == JOptionPane.YES_OPTION) {
          connection.send(ChessMessage.resign());
        }
      }
    });

    b_leaveRoom = new JButton("방 나가기");
    b_leaveRoom.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        if (confirmForfeit("방을 나가시면 게임에서 지게 됩니다.")) {
          connection.send(ChessMessage.leaveRoom());
        }
      }
    });

    panel.add(b_ready);
    panel.add(b_start);
    panel.add(b_sit);
    panel.add(b_resign);
    panel.add(b_leaveRoom);
    return panel;
  }

  private JPanel createControlPanel() {
    JPanel panel = new JPanel(new GridLayout(1, 0));

    b_exit = new JButton("종료");
    b_exit.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        exitProgram();
      }
    });

    panel.add(b_exit);
    return panel;
  }

  // ---------- 서버 접속 ----------

  private void connectToServer() {
    int port;
    try {
      port = Integer.parseInt(t_port.getText().trim());
    } catch (NumberFormatException e) {
      showLobbyMessage("포트 번호가 올바르지 않습니다.");
      return;
    }

    connection = new ServerConnection(new ServerConnection.MessageListener() {
      @Override
      public void onMessage(final ChessMessage message) {
        // 수신 스레드에서 호출되므로 화면 갱신은 화면 스레드로 넘긴다
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            handleMessage(message);
          }
        });
      }

      @Override
      public void onDisconnected() {
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            disconnectFromServer();
            showLobbyMessage("서버와의 연결이 끊어졌습니다.");
          }
        });
      }
    });

    try {
      connection.connect(t_host.getText().trim(), port);
    } catch (IOException e) {
      connection = null;
      showLobbyMessage("서버에 접속할 수 없습니다. (" + e.getMessage() + ")");
      return;
    }
    connected = true;
    showLobby();
    showLobbyMessage("서버에 접속했습니다. 이름을 입력하고 로그인하세요.");
    t_name.requestFocusInWindow();
  }

  private void disconnectFromServer() {
    if (connection != null) {
      connection.disconnect();
      connection = null;
    }
    connected = false;
    loggedIn = false;
    myName = null;
    roomListModel.clear();
    showLobby();
  }

  // 게임 중인 선수이면 "지게 된다"고 확인받는다. 아니면 바로 진행
  private boolean confirmForfeit(String message) {
    if (!boardPanel.isPlaying()) {
      return true;
    }
    int answer = JOptionPane.showConfirmDialog(this, message + "\n계속하시겠습니까?", "확인",
        JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
    return answer == JOptionPane.YES_OPTION;
  }

  private void exitProgram() {
    if (confirmForfeit("프로그램을 종료하시면 게임에서 지게 됩니다.")) {
      System.exit(0);
    }
  }

  // ---------- 서버 메시지 처리 ----------

  private void handleMessage(ChessMessage message) {
    switch (message.getType()) {
      case LOGIN_OK:
        loggedIn = true;
        myName = message.getText();
        showLobby();
        showLobbyMessage(myName + "님, 방을 만들거나 입장하세요.");
        break;
      case ERROR:
        handleError(message);
        break;
      case ROOM_LIST:
        roomListModel.clear();
        for (RoomInfo room : message.getRooms()) {
          roomListModel.addElement(room);
        }
        break;
      case ROOM_STATE:
        applyRoomState(message.getState());
        break;
      case LOBBY:
        showLobby();
        break;
      case GAME_OVER:
        closeMissionDialog();
        boardPanel.setLocked(false);
        showGameOver(message.getColor(), message.getReason());
        break;
      case MISSION_START:
        startMission(message);
        break;
      case MISSION_RESULT:
        closeMissionDialog();
        boardPanel.setLocked(false);
        JOptionPane.showMessageDialog(this, message.getText(),
            message.getColor() == null ? "미션 종료" : (message.getColor() == myColor ? "미션 승리" : "미션 패배"),
            JOptionPane.INFORMATION_MESSAGE);
        break;
      case CHAT:
        printDisplay(message.getText());
        break;
      case SYSTEM:
        if (roomState != null) {
          printDisplay("SYSTEM : " + message.getText());
        } else {
          showLobbyMessage(message.getText());
        }
        break;
      default:
        break;
    }
  }

  // 서버가 요청을 거절했을 때: 어디에서 보여 줄지만 정한다
  private void handleError(ChessMessage message) {
    if (message.getError() == ErrorCode.WRONG_ANSWER) {
      if (missionDialog != null) {
        missionDialog.showWrong();
      }
    } else if (roomState != null) {
      printDisplay("SYSTEM : " + message.getText());
    } else {
      showLobbyMessage(message.getText());
      if (!loggedIn) {
        t_name.selectAll();
        t_name.requestFocusInWindow();
      }
    }
  }

  // 서버가 보내 준 방 상태를 화면 전체에 반영한다 (판은 수 기록을 처음부터 재생해 만든다)
  private void applyRoomState(RoomState state) {
    boolean entering = roomState == null;
    roomState = state;
    myColor = state.colorOf(myName);
    history = state.getHistory();

    if (entering) {
      t_display.setText("");
      cardLayout.show(cardPanel, ROOM_CARD);
    }

    Board board = Board.replay(history, history.length);
    board.setTurn(state.getTurn());
    boardPanel.showBoard(board, myColor, state.isPlaying() && myColor != null);

    updateHistoryList();
    updateRoomInfo();
    updateButtons();
  }

  private void updateRoomInfo() {
    RoomState s = roomState;
    l_roomName.setText(s.getName() + (s.isPlaying() ? "  (게임 중)" : "  (대기 중)"));
    l_host.setText("방장 : " + s.getHostName());
    l_white.setText("WHITE : " + seatText(s, s.getWhiteName(), s.isWhiteReady()));
    l_black.setText("BLACK : " + seatText(s, s.getBlackName(), s.isBlackReady()));
    l_spectators.setText("관전 : " + (s.getSpectators().length == 0 ? "없음" : String.join(", ", s.getSpectators())));
    if (s.isPlaying()) {
      l_turn.setText("현재 턴 : " + s.getTurn() + " (" + (s.getTurn() == PieceColor.WHITE ? s.getWhiteName() : s.getBlackName()) + ")");
    } else {
      l_turn.setText("현재 턴 : -");
    }
    l_lastMove.setText("최근 이동 : " + (history.length == 0 ? "-" : history[history.length - 1].getMove()));
  }

  // 자리에 앉은 사람 이름과 상태(방장 / 준비완료 / 준비전)
  private String seatText(RoomState s, String name, boolean ready) {
    if (name == null) {
      return "(빈 자리)";
    }
    if (s.isPlaying()) {
      return name;
    }
    return name + (name.equals(s.getHostName()) ? " [방장]" : ready ? " [준비완료]" : " [준비전]");
  }

  // 수 기록 목록을 새로 채우되, 고른 줄이 있으면 그대로 유지한다
  private void updateHistoryList() {
    int keep = historyList.getSelectedIndex();
    updatingHistory = true;
    historyListModel.clear();
    for (int i = 0; i < history.length; i++) {
      historyListModel.addElement(history[i].toText(i + 1));
    }
    if (keep >= 0 && keep < history.length) {
      historyList.setSelectedIndex(keep);
    } else {
      historyList.clearSelection();
      if (history.length > 0) {
        historyList.ensureIndexIsVisible(history.length - 1);
      }
    }
    updatingHistory = false;
    showSelectedHistory();
  }

  // 고른 수 시점의 판을 미리 보여 준다. 고른 줄이 없으면 실시간 판으로 돌아간다
  private void showSelectedHistory() {
    int index = historyList.getSelectedIndex();
    if (index < 0 || index >= history.length) {
      boardPanel.clearPreview();
      l_preview.setText(" ");
    } else {
      Board preview = Board.replay(history, index + 1);
      preview.setTurn(history[index].getNextTurn());
      boardPanel.showPreview(preview);
      l_preview.setText((index + 1) + "수 시점을 미리 보는 중입니다.");
    }
    updateButtons();
  }

  // 관전 중에 고른 수 시점에서 새 방을 만든다
  private void forkFromSelectedMove() {
    int index = historyList.getSelectedIndex();
    if (index < 0) {
      return;
    }
    int answer = JOptionPane.showConfirmDialog(this,
        (index + 1) + "수 시점의 판으로 새 방을 만들고 이 방을 나갑니다.\n계속하시겠습니까?", "새 방 만들기",
        JOptionPane.YES_NO_OPTION);
    if (answer == JOptionPane.YES_OPTION) {
      connection.send(ChessMessage.forkRoom(index + 1));
    }
  }

  // 찬스 미션 창을 띄우고 체스판을 잠근다
  private void startMission(ChessMessage message) {
    closeMissionDialog();
    boardPanel.setLocked(true);
    missionDialog = new MissionDialog(this, message.getMission(), new MissionDialog.AnswerListener() {
      @Override
      public void onAnswer(String answer) {
        connection.send(ChessMessage.missionAnswer(answer));
      }
    });
  }

  private void closeMissionDialog() {
    if (missionDialog != null) {
      missionDialog.close();
      missionDialog = null;
    }
  }

  // 대기방(로그인 전이면 로그인 화면)으로 돌아간다
  private void showLobby() {
    closeMissionDialog();
    roomState = null;
    myColor = null;
    history = new MoveRecord[0];
    boardPanel.setLocked(false);
    boardPanel.clearPreview();
    boardPanel.showBoard(new Board(), null, false);
    updatingHistory = true;
    historyListModel.clear();
    updatingHistory = false;
    l_preview.setText(" ");
    updateButtons();
    cardLayout.show(cardPanel, loggedIn ? LOBBY_CARD : LOGIN_CARD);
  }

  private void showGameOver(PieceColor winner, GameEndReason reason) {
    String reasonText;
    switch (reason) {
      case RESIGN:
        reasonText = "항복";
        break;
      case LEAVE:
        reasonText = "상대가 나감";
        break;
      default:
        reasonText = "킹을 잡음";
        break;
    }

    String title;
    String text;
    if (myColor == null) {
      // 관전 중
      String winnerName = roomState == null ? "" : (winner == PieceColor.WHITE ? roomState.getWhiteName() : roomState.getBlackName());
      title = "게임 종료";
      text = winner + " (" + winnerName + ") 승리! - " + reasonText;
    } else {
      boolean won = winner == myColor;
      title = won ? "승리" : "패배";
      switch (reason) {
        case RESIGN:
          text = won ? "상대가 항복했습니다. 승리했습니다!" : "항복하여 패배했습니다.";
          break;
        case LEAVE:
          text = won ? "상대가 나가서 승리했습니다!" : "패배했습니다.";
          break;
        default:
          text = won ? "킹을 잡아 승리했습니다!" : "킹을 잡혀 패배했습니다.";
          break;
      }
    }
    JOptionPane.showMessageDialog(this, text, title, JOptionPane.INFORMATION_MESSAGE);
  }

  // ---------- 동작 ----------

  private void login() {
    if (!connected || loggedIn) {
      return;
    }
    connection.send(ChessMessage.login(t_name.getText()));
  }

  // 선택한 방에 선수로 참여할지 관전할지 고르고 입장한다
  private void joinSelectedRoom() {
    if (!loggedIn || roomState != null) {
      return;
    }
    RoomInfo room = roomList.getSelectedValue();
    if (room == null) {
      showLobbyMessage("입장할 방을 선택하세요.");
      return;
    }
    Object[] options = room.hasOpenSeat() ? new Object[] {"참여", "관전", "취소"} : new Object[] {"관전", "취소"};
    int choice = JOptionPane.showOptionDialog(this, "'" + room + "'\n어떻게 입장하시겠습니까?", "방 입장",
        JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
    if (choice < 0 || "취소".equals(options[choice])) {
      return;
    }
    Role role = "참여".equals(options[choice]) ? Role.PLAYER : Role.SPECTATOR;
    connection.send(ChessMessage.joinRoom(room.getId(), role));
  }

  private void sendChat() {
    String message = t_input.getText().trim();
    if (message.isEmpty() || roomState == null) {
      return;
    }
    connection.send(ChessMessage.chat(message));
    t_input.setText("");
  }

  // 현재 연결/방/게임 상태에 맞게 버튼을 켜고 끈다
  private void updateButtons() {
    t_host.setEnabled(!connected);
    t_port.setEnabled(!connected);
    b_connect.setEnabled(!connected);
    b_disconnect.setEnabled(connected);
    t_name.setEnabled(connected && !loggedIn);
    b_login.setEnabled(connected && !loggedIn);
    b_createRoom.setEnabled(loggedIn && roomState == null);
    b_joinRoom.setEnabled(loggedIn && roomState == null);

    boolean inRoom = roomState != null;
    boolean isPlayer = inRoom && myColor != null;
    boolean playing = inRoom && roomState.isPlaying();
    boolean isHost = inRoom && myName != null && myName.equals(roomState.getHostName());
    boolean bothSeated = inRoom && roomState.getWhiteName() != null && roomState.getBlackName() != null;
    boolean guestReady = inRoom && (myColor == PieceColor.WHITE ? roomState.isBlackReady() : roomState.isWhiteReady());
    boolean myReady = inRoom && (myColor == PieceColor.WHITE ? roomState.isWhiteReady() : roomState.isBlackReady());

    b_ready.setText(myReady ? "준비 취소" : "준비");
    b_ready.setEnabled(isPlayer && !isHost && !playing);
    b_start.setEnabled(isPlayer && isHost && !playing && bothSeated && guestReady);
    b_sit.setEnabled(inRoom && !isPlayer && !playing && (roomState.getWhiteName() == null || roomState.getBlackName() == null));
    b_resign.setEnabled(isPlayer && playing);
    b_leaveRoom.setEnabled(inRoom);
    b_live.setEnabled(historyList.getSelectedIndex() >= 0);
    b_fork.setEnabled(inRoom && !isPlayer && historyList.getSelectedIndex() >= 0);
  }

  private void showLobbyMessage(String text) {
    (loggedIn ? l_lobbyMessage : l_loginMessage).setText(text);
  }

  private void printDisplay(String text) {
    t_display.append(text + "\n");
    t_display.setCaretPosition(t_display.getDocument().getLength());
  }

  // 인자: [x] [y] [너비] [높이]. 한 PC에서 여러 개 띄울 때 겹치지 않게 위치와 크기를 줄 수 있다
  public static void main(String[] args) {
    int x = args.length > 0 ? Integer.parseInt(args[0]) : 100;
    int y = args.length > 1 ? Integer.parseInt(args[1]) : 50;
    int width = args.length > 2 ? Integer.parseInt(args[2]) : 760;
    int height = args.length > 3 ? Integer.parseInt(args[3]) : 640;
    new ChessClient(x, y, width, height);
  }
}
