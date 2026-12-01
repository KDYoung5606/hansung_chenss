// 2271323 김동영
package chenss.client;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.PieceType;
import chenss.common.RewardType;
import chenss.common.RoomInfo;
import chenss.common.Side;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

// 3단계: 로그인 → 대기방에서 방 만들기/입장 → 방 안에서 채팅하는 클라이언트
public class ChessClient extends JFrame {

    private static final String LOG_CARD = "LOG";
    private static final String LOBBY_CARD = "LOBBY";
    private static final String ROOM_CARD = "ROOM";
    private static final String BOARD_CARD = "BOARD"; // 게임 화면 안: 체스판
    private static final String EVENT_CARD = "EVENT"; // 게임 화면 안: 이벤트 미션
    private static final int EVENT_INTRO_MILLIS = 2000; // "이벤트 발생!"을 보여 주는 시간 (서버가 미션 시간에 더해서 기다린다)

    private CardLayout cardLayout;
    private JPanel centerPanel;
    private JTextArea t_display;
    private DefaultListModel<RoomInfo> roomListModel;
    private JList<RoomInfo> roomList;
    private JLabel l_lobbyMessage;
    private JButton b_createRoom;
    private JButton b_joinRoom;
    private JLabel l_room;
    private JLabel l_members;
    private JTextArea t_chat;
    private JTextField t_input;
    private JButton b_send;
    private JButton b_leaveRoom;
    private BoardPanel boardPanel;
    private EventPanel eventPanel;
    private CardLayout gameCards;
    private JPanel gamePanelCards;
    private JLabel l_game;
    private JDialog noticeDialog; // 지금 떠 있는 안내창 (새 안내가 오면 이전 것은 닫는다)
    private JButton b_ready;
    private JButton b_startGame;
    private JButton b_resign;
    private JButton b_connect;
    private JButton b_disconnect;
    private JButton b_exit;
    private JLabel d_id;
    private JLabel d_serverId;
    private JLabel d_port;
    private JTextField t_id;
    private JTextField t_serverId;
    private JTextField t_port;

    private String serverAddress;
    private int serverPort;
    private volatile Thread receiveThread = null;
    private boolean loggedIn = false;
    private boolean inRoom = false;
    private String myName;
    private RoomInfo currentRoom;
    private boolean spectating = false;       // 선수가 아니라 관전자로 들어와 있음
    private int turnSecondsLeft = 0;          // 이번 차례의 남은 시간 (서버가 알려 준 값에서 1초마다 줄인다)
    private Timer turnTimer;
    private boolean countingDown = false;
    private boolean eventActive = false;      // 이벤트 미션이 진행 중
    private boolean rewardWaiting = false;    // 상대가 보상을 고르는 중
    private RewardType pendingReward = null;  // 내가 고를 보상 (없으면 null)
    private boolean playing = false;
    private Side mySide;
    private Side turn;
    private String currentCard = LOG_CARD;

    private Socket socket;
    private ObjectOutputStream out;
    private ObjectInputStream in;

    public ChessClient(String serverAddress, int serverPort) {
        super("Chenss Client");
        this.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        this.setSize(480, 400);
        this.serverAddress = serverAddress;
        this.serverPort = serverPort;

        buildGUI();

        this.setVisible(true);
    }

    private void buildGUI() {
        add(createCenterPanel(), BorderLayout.CENTER);
        JPanel bottomPanel = new JPanel(new BorderLayout());
        bottomPanel.add(createInfoPanel(), BorderLayout.CENTER);
        bottomPanel.add(createControlPanel(), BorderLayout.SOUTH);
        add(bottomPanel, BorderLayout.SOUTH);
    }

    // 가운데 화면: 로그인 전 표시창 / 대기방 / 방 안. 상태에 따라 하나만 보인다
    private JPanel createCenterPanel() {
        cardLayout = new CardLayout();
        centerPanel = new JPanel(cardLayout);
        centerPanel.add(createDisplayPanel(), LOG_CARD);
        centerPanel.add(createLobbyPanel(), LOBBY_CARD);
        centerPanel.add(createRoomPanel(), ROOM_CARD);
        return centerPanel;
    }

    // 대기방: 방 목록을 보고 방을 만든다
    private JPanel createLobbyPanel() {
        JPanel panel = new JPanel(new BorderLayout());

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

        l_lobbyMessage = new JLabel(" ");
        b_createRoom = new JButton("방 만들기");
        b_createRoom.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendMessage(ChessMessage.createRoom());
            }
        });

        b_joinRoom = new JButton("입장");
        b_joinRoom.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                joinSelectedRoom();
            }
        });

        JPanel buttons = new JPanel(new GridLayout(1, 2));
        buttons.add(b_joinRoom);
        buttons.add(b_createRoom);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(l_lobbyMessage, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.EAST);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    // 방 안: 방 정보와 참가자, 왼쪽에 체스판, 오른쪽에 채팅창
    private JPanel createRoomPanel() {
        JPanel panel = new JPanel(new BorderLayout());

        l_room = new JLabel();
        l_members = new JLabel();
        JPanel infoPanel = new JPanel(new GridLayout(2, 1));
        infoPanel.add(l_room);
        infoPanel.add(l_members);
        panel.add(infoPanel, BorderLayout.NORTH);

        t_chat = new JTextArea();
        t_chat.setEditable(false);
        t_chat.setLineWrap(true);
        JScrollPane chatScroll = new JScrollPane(t_chat);
        chatScroll.setPreferredSize(new Dimension(240, 400));

        JPanel middle = new JPanel(new BorderLayout());
        middle.add(createGamePanel(), BorderLayout.CENTER);
        middle.add(chatScroll, BorderLayout.EAST);
        panel.add(middle, BorderLayout.CENTER);

        panel.add(createChatInputPanel(), BorderLayout.SOUTH);
        return panel;
    }

    // 게임 화면: 위에 상태 표시줄과 게임 시작 버튼, 아래에 체스판
    private JPanel createGamePanel() {
        boardPanel = new BoardPanel(new BoardPanel.MoveListener() {
            @Override
            public void onMove(int from, int to) {
                sendMessage(ChessMessage.move(from, to));
            }
        });

        eventPanel = new EventPanel(new EventPanel.AnswerListener() {
            @Override
            public void onAnswer(String text) {
                sendMessage(ChessMessage.answer(text));
            }
        });
        gameCards = new CardLayout();
        gamePanelCards = new JPanel(gameCards);
        gamePanelCards.add(boardPanel, BOARD_CARD);
        gamePanelCards.add(eventPanel, EVENT_CARD);

        l_game = new JLabel(" ");

        // 방장이 아닌 사람: 준비 / 준비 취소
        b_ready = new JButton("준비");
        b_ready.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendMessage(ChessMessage.ready());
            }
        });

        // 방장: 상대가 준비하면 켜진다. 누르면 3, 2, 1 카운트다운 뒤에 게임이 시작된다
        b_startGame = new JButton("게임 시작");
        b_startGame.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendMessage(ChessMessage.startGame());
            }
        });

        b_resign = new JButton("항복");
        b_resign.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                confirmResign();
            }
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        buttons.add(b_ready);
        buttons.add(b_startGame);
        buttons.add(b_resign);

        JPanel bar = new JPanel(new BorderLayout());
        bar.add(l_game, BorderLayout.CENTER);
        bar.add(buttons, BorderLayout.EAST);

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(bar, BorderLayout.NORTH);
        panel.add(gamePanelCards, BorderLayout.CENTER);
        return panel;
    }

    // 채팅 입력줄 + 방 나가기 버튼
    private JPanel createChatInputPanel() {
        t_input = new JTextField(30);
        b_send = new JButton("보내기");
        b_leaveRoom = new JButton("방 나가기");

        t_input.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendChat();
            }
        });

        b_send.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendChat();
            }
        });

        b_leaveRoom.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendMessage(ChessMessage.leaveRoom());
            }
        });

        JPanel inputPanel = new JPanel(new BorderLayout());
        inputPanel.add(t_input, BorderLayout.CENTER);
        inputPanel.add(b_send, BorderLayout.EAST);

        JPanel panel = new JPanel(new BorderLayout());
        panel.add(inputPanel, BorderLayout.NORTH);
        panel.add(b_leaveRoom, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createDisplayPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        t_display = new JTextArea();
        t_display.setEditable(false);
        panel.add(new JScrollPane(t_display), BorderLayout.CENTER);
        return panel;
    }

    private JPanel createInfoPanel() {
        // id / serverId / port
        d_id = new JLabel("아이디:");
        d_serverId = new JLabel("서버주소:");
        d_port = new JLabel("포트번호:");

        t_id = new JTextField(defaultId(), 7);
        t_serverId = new JTextField(serverAddress, 12);
        t_port = new JTextField(String.valueOf(serverPort), 5);

        // 접속 전에는 접속하기, 접속한 뒤에는 로그인(이름 다시 보내기)을 엔터로도 할 수 있다
        t_id.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                connectOrLogin();
            }
        });

        JPanel panel = new JPanel(new FlowLayout());
        panel.add(d_id);
        panel.add(t_id);
        panel.add(d_serverId);
        panel.add(t_serverId);
        panel.add(d_port);
        panel.add(t_port);

        return panel;
    }

    private JPanel createControlPanel() {
        b_connect = new JButton("접속하기");
        b_disconnect = new JButton("접속 끊기");
        b_exit = new JButton("종료하기");

        b_disconnect.setEnabled(false);

        b_connect.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                connectOrLogin();
            }
        });

        b_disconnect.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                disconnect();
                updateButtons();
            }
        });

        b_exit.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                System.exit(0);
            }
        });

        JPanel panel = new JPanel(new GridLayout(1, 3));
        panel.add(b_connect);
        panel.add(b_disconnect);
        panel.add(b_exit);

        return panel;
    }

    // 컴퓨터 주소의 마지막 숫자로 만든 기본 아이디 (예: guest21)
    private String defaultId() {
        try {
            String[] part = InetAddress.getLocalHost().getHostAddress().split("\\.");
            return "guest" + part[part.length - 1];
        } catch (UnknownHostException e) {
            System.err.println("주소 반환 오류 : " + e.getMessage());
            return "guest";
        }
    }

    // 접속하지 않았으면 서버에 접속하고 아이디를 보내고, 접속은 했는데 로그인이 안 됐으면 아이디만 다시 보낸다
    private void connectOrLogin() {
        if (!isConnected()) {
            connectToServer();
        } else if (!loggedIn) {
            sendUserID();
        }
        updateButtons();
    }

    private boolean isConnected() {
        return receiveThread != null;
    }

    private boolean connectToServer() {
        try {
            serverAddress = t_serverId.getText().trim();
            serverPort = Integer.parseInt(t_port.getText().trim());

            socket = new Socket();
            socket.connect(new InetSocketAddress(serverAddress, serverPort), 3000);
            // 서버와 같은 순서(출력 스트림 생성 후 flush -> 입력 스트림 생성)
            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            in = new ObjectInputStream(socket.getInputStream());

            receiveThread = new Thread(new Runnable() {
                @Override
                public void run() {
                    while (receiveThread == Thread.currentThread()) {
                        receiveMessage();
                    }
                }
            });
            receiveThread.start();
            printDisplay("서버에 접속했습니다.");

            sendUserID();
            return true;
        } catch (SocketTimeoutException e) {
            printDisplay("접속 시간이 초과되었습니다. 서버 주소와 포트를 확인하세요.");
            return false;
        } catch (IOException e) {
            System.err.println("<클라이언트 접속 오류 > : " + e.getMessage());
            printDisplay("서버랑 연결되지 않습니다. 서버가 실행중인지 확인하세요");
            return false;
        } catch (IllegalArgumentException e) {
            printDisplay("포트번호를 확인해주세요");
            return false;
        }
    }

    private void disconnect() {
        try {
            receiveThread = null;
            resetState();
            socket.close();
            printDisplay("접속을 끊었습니다.");
        } catch (IOException e) {
            System.err.println("<클라이언트 닫기 오류 > : " + e.getMessage());
        }
    }

    // 로그인 요청: 서버가 이름이 이미 쓰이고 있는지 확인한다
    private void sendUserID() {
        try {
            out.writeObject(ChessMessage.login(t_id.getText().trim()));
            out.flush();
        } catch (IOException e) {
            System.err.println("<클라이언트 아이디 전송 오류 > : " + e.getMessage());
        }
    }

    // 로그인 이후의 요청(방 만들기, 방 나가기 등)을 서버로 보낸다
    private void sendMessage(ChessMessage message) {
        try {
            out.writeObject(message);
            out.flush();
        } catch (IOException e) {
            System.err.println("<클라이언트 전송 오류 > : " + e.getMessage());
        }
    }

    private void printDisplay(String text) {
        t_display.append(text + "\n");
        t_display.setCaretPosition(t_display.getDocument().getLength());
    }

    // 수신 스레드에서 한 개씩 읽는다. 화면을 바꾸는 일은 화면 스레드로 넘긴다
    private void receiveMessage() {
        try {
            final ChessMessage message = (ChessMessage) in.readObject();
            if (message == null) {
                connectionLost();
                return;
            }
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    handleMessage(message);
                }
            });
        } catch (IOException | ClassNotFoundException e) {
            connectionLost();
        }
    }

    // 서버가 연결을 끊은 경우. 사용자가 직접 끊은 경우(receiveThread == null)에는 알리지 않는다
    private void connectionLost() {
        if (receiveThread != Thread.currentThread()) {
            return;
        }
        receiveThread = null;
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                resetState();
                printDisplay("서버와의 연결이 종료됐습니다.");
                updateButtons();
            }
        });
    }

    private void handleMessage(ChessMessage message) {
        switch (message.getType()) {
            case LOGIN_OK:
                loggedIn = true;
                myName = message.getText();
                printDisplay(message.getText() + "님, 로그인했습니다.");
                l_lobbyMessage.setText(message.getText() + "님, 방을 만들어 보세요.");
                showScreen();
                updateButtons();
                break;
            case ERROR:
                if (message.getError() == ErrorCode.WRONG_ANSWER) {
                    eventPanel.showWrong();
                } else if (loggedIn && inRoom) {
                    // 방 안에서의 실패(게임 시작, 이동 등)는 잠깐 보였다 사라지는 안내창으로 알린다
                    showNotice(message.getText(), 2000);
                } else if (loggedIn) {
                    // 로그인 이후의 실패는 대기방 아래 안내줄에 보여 준다
                    l_lobbyMessage.setText(message.getText());
                } else {
                    // 로그인 실패: 안내 문구를 보여 주고 같은 연결에서 이름을 다시 입력받는다
                    printDisplay(message.getText());
                    t_id.selectAll();
                    t_id.requestFocusInWindow();
                }
                break;
            case ROOM_LIST:
                roomListModel.clear();
                for (RoomInfo room : message.getRooms()) {
                    roomListModel.addElement(room);
                }
                break;
            case ROOM_STATE:
                if (!inRoom) {
                    // 방에 처음 들어온 경우: 채팅창을 비우고 방 화면으로 바꾼다
                    t_chat.setText("");
                    inRoom = true;
                    showScreen();
                    t_input.requestFocusInWindow();
                }
                showRoom(message.getRoom());
                break;
            case CHAT:
                printChat(message.getText());
                break;
            case SYSTEM:
                printChat("[안내] " + message.getText());
                break;
            case LOBBY:
                inRoom = false;
                resetGame();
                showScreen();
                break;
            case COUNTDOWN:
                if (message.getSeconds() == 0) {
                    // 카운트다운 중에 상대가 나가서 시작이 취소됨
                    countingDown = false;
                    boardPanel.setOverlay(null);
                    showNotice("상대가 나가 게임 시작이 취소되었습니다.", 2000);
                } else {
                    countingDown = true;
                    boardPanel.setOverlay(String.valueOf(message.getSeconds()));
                }
                showGameStatus();
                break;
            case GAME_START:
                countingDown = false;
                playing = true;
                mySide = message.getSide();
                turn = Side.WHITE;
                boardPanel.update(message.getBoard(), mySide, turn == mySide);
                showStartOverlay();
                showNotice("게임을 시작합니다. 당신은 " + mySide.getLabel() + "입니다.", 2000);
                startTurnClock(message.getSeconds());
                showGameStatus();
                break;
            case SPECTATE:
                // 관전자: 지금의 판과 차례를 받아 읽기 전용으로 보여 준다 (이후의 이동은 다른 사람과 같은 메시지로 따라온다)
                countingDown = false;
                playing = true;
                mySide = null;
                turn = message.getSide();
                boardPanel.setOverlay(null);
                boardPanel.update(message.getBoard(), null, false, -1);
                startTurnClock(message.getSeconds());
                showGameStatus();
                break;
            case MOVE:
                turn = message.getSide();
                startTurnClock(message.getSeconds());
                // 보상이 적용되었거나 이동이 있었으니 보상 선택은 끝났다
                boardPanel.setPickListener(null);
                pendingReward = null;
                rewardWaiting = false;
                boardPanel.update(message.getBoard(), mySide, playing && turn == mySide, message.getSquare());
                if (message.getFrom() == -1 && message.getText() != null) {
                    showNotice(message.getText(), 2500);
                }
                showGameStatus();
                break;
            case EVENT_START:
                // 이벤트가 시작되면 이동을 막고 "이벤트 발생!"을 잠깐 보여 준 뒤 미션 화면으로 바꾼다
                eventActive = true;
                stopTurnClock();
                boardPanel.setMyTurn(false);
                boardPanel.setOverlay("이벤트 발생!");
                final String question = message.getText();
                final int missionSeconds = message.getSeconds();
                Timer intro = new Timer(EVENT_INTRO_MILLIS, new ActionListener() {
                    @Override
                    public void actionPerformed(ActionEvent e) {
                        if (eventActive) {
                            boardPanel.setOverlay(null);
                            eventPanel.start(question, missionSeconds);
                            eventPanel.setReadOnly(spectating); // 관전자는 문제만 볼 수 있다
                            gameCards.show(gamePanelCards, EVENT_CARD);
                        }
                    }
                });
                intro.setRepeats(false);
                intro.start();
                showGameStatus();
                break;
            case EVENT_RESULT:
                eventActive = false;
                eventPanel.stop();
                gameCards.show(gamePanelCards, BOARD_CARD);
                if (message.getReward() == null) {
                    // 승자가 없거나 보상이 취소됨: 원래 차례로 이동을 다시 시작한다
                    pendingReward = null;
                    rewardWaiting = false;
                    boardPanel.setPickListener(null);
                    boardPanel.setMyTurn(playing && turn == mySide);
                    startTurnClock(message.getSeconds());
                    showNotice(message.getText(), 2000);
                } else if (spectating) {
                    rewardWaiting = true;
                    showNotice(message.getText(), 3000);
                } else if (message.getSide() == mySide) {
                    startRewardPick(message.getReward());
                    showNotice("미션 성공! 보상: " + rewardDescription(message.getReward()), 3000);
                } else {
                    rewardWaiting = true;
                    showNotice("상대방이 이겼습니다.", 2000);
                }
                showGameStatus();
                break;
            case GAME_OVER:
                playing = false;
                countingDown = false;
                endEventUi();
                stopTurnClock();
                boardPanel.update(message.getBoard(), mySide, false);
                boolean win = message.getSide() == mySide;
                String result = spectating
                        ? message.getSide().getLabel() + " 승리 (" + message.getText() + ")"
                        : resultText(win, message.getText());
                showGameStatus();
                showNotice(result, 3000);
                break;
            default:
                break;
        }
    }

    // 방 안 화면의 방 이름, 방장, 참가자 표시를 갱신한다
    private void showRoom(RoomInfo room) {
        currentRoom = room;
        spectating = myName != null && java.util.Arrays.asList(room.getSpectatorNames()).contains(myName);
        l_room.setText(room.getName() + " (방장: " + room.getHostName() + ")" + (spectating ? "   [관전 중]" : ""));
        String members = "선수 " + room.getMemberCount() + "명: " + String.join(", ", room.getMemberNames());
        if (room.getSpectatorCount() > 0) {
            members += "   /   관전 " + room.getSpectatorCount() + "명: " + String.join(", ", room.getSpectatorNames());
        }
        l_members.setText(members);
        showGameStatus();
    }

    // 서버가 알려 준 차례 제한 시간(초)을 1초마다 줄여서 화면에 보여 준다. 0이면 표시하지 않는다
    private void startTurnClock(int seconds) {
        stopTurnClock();
        if (seconds <= 0) {
            return;
        }
        turnSecondsLeft = seconds;
        turnTimer = new Timer(1000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (turnSecondsLeft > 0) {
                    turnSecondsLeft--;
                    showGameStatus();
                }
            }
        });
        turnTimer.start();
    }

    private void stopTurnClock() {
        if (turnTimer != null) {
            turnTimer.stop();
            turnTimer = null;
        }
        turnSecondsLeft = 0;
    }

    // 방 화면의 안내 글줄과 버튼을 한 번에 갱신한다
    // 방장: 게임 시작(상대가 준비했을 때만 켜짐) / 상대: 준비 토글 / 둘 다: 항복(게임 중에만), 방 나가기(카운트다운과 게임 중에는 잠김)
    private void showGameStatus() {
        boolean busy = !spectating && (countingDown || playing); // 관전자는 게임 중에도 나갈 수 있다
        boolean host = currentRoom != null && myName != null && myName.equals(currentRoom.getHostName());
        String clock = turnSecondsLeft > 0 ? " / 남은 시간 " + turnSecondsLeft + "초" : "";
        boolean twoPlayers = currentRoom != null && currentRoom.getMemberCount() == 2;
        boolean guestReady = currentRoom != null && currentRoom.isGuestReady();

        if (spectating) {
            if (eventActive) {
                l_game.setText("관전 중 / 선수들이 미션 중입니다");
            } else if (rewardWaiting) {
                l_game.setText("관전 중 / 선수가 보상을 고르는 중");
            } else if (playing) {
                l_game.setText("관전 중 / 차례: " + turn.getLabel() + clock);
            } else if (countingDown) {
                l_game.setText("관전 중 / 곧 게임이 시작됩니다...");
            } else {
                l_game.setText("관전 중 / 게임이 시작되기를 기다리는 중");
            }
        } else if (pendingReward != null) {
            l_game.setText(pendingReward == RewardType.TRANSFORM
                    ? "보상! 변신시킬 내 기물을 고르세요 (킹 제외)" : "보상! 2번 이동할 내 기물을 고르세요 (킹 제외)");
        } else if (eventActive) {
            l_game.setText("이벤트 미션 진행 중!");
        } else if (rewardWaiting) {
            l_game.setText("상대가 보상을 고르는 중...");
        } else if (playing) {
            l_game.setText("나: " + mySide.getLabel() + " / 차례: " + turn.getLabel() + (turn == mySide ? " (내 차례)" : "") + clock);
        } else if (countingDown) {
            l_game.setText("곧 게임이 시작됩니다...");
        } else if (!twoPlayers) {
            l_game.setText("상대가 들어오기를 기다리는 중");
        } else if (host) {
            l_game.setText(guestReady ? "상대가 준비했습니다. 게임을 시작하세요." : "상대가 준비하기를 기다리는 중");
        } else {
            l_game.setText(guestReady ? "준비 완료. 방장이 시작하기를 기다리는 중" : "준비 버튼을 눌러 주세요.");
        }

        b_startGame.setVisible(host && !spectating);
        b_startGame.setEnabled(host && !busy && twoPlayers && guestReady);
        b_ready.setVisible(!host && !spectating);
        b_ready.setText(guestReady ? "준비 취소" : "준비");
        b_ready.setEnabled(!host && !busy && twoPlayers);
        b_resign.setVisible(!spectating);
        b_resign.setEnabled(playing && !spectating);
        b_leaveRoom.setEnabled(!busy);

        // 미션 중에는 관전자가 정답을 알려 주지 못하도록 채팅 입력을 막는다 (서버도 막는다)
        boolean chatBlocked = spectating && eventActive;
        t_input.setEnabled(!chatBlocked);
        b_send.setEnabled(!chatBlocked);
    }

    // 항복 전에 한 번 더 확인한다. "예"를 눌렀을 때만 서버에 보낸다
    private void confirmResign() {
        Object[] options = {"예", "아니오"};
        int answer = JOptionPane.showOptionDialog(this, "정말로 항복하시겠습니까?", "항복", JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options, options[1]);
        if (answer == 0) {
            sendMessage(ChessMessage.resign());
        }
    }

    // 게임이 끝났을 때 이긴 쪽과 진 쪽에게 보여 줄 문구
    private String resultText(boolean win, String reason) {
        if ("항복".equals(reason)) {
            return win ? "승리했습니다! 상대가 항복했습니다." : "패배했습니다. 항복했습니다.";
        }
        if ("킹 포획".equals(reason)) {
            return win ? "승리했습니다! 상대의 킹을 잡았습니다." : "패배했습니다. 킹을 잡혔습니다.";
        }
        return win ? "승리했습니다! 상대가 나갔습니다." : "패배했습니다.";
    }

    // 이벤트 보상을 고르는 단계: 내 기물(킹 제외)을 누르면 서버로 보낸다. 변신이면 바뀔 기물도 고른다
    private void startRewardPick(final RewardType reward) {
        pendingReward = reward;
        boardPanel.setPickListener(new BoardPanel.PickListener() {
            @Override
            public void onPick(int square) {
                if (reward == RewardType.TRANSFORM) {
                    PieceType[] types = {PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT};
                    String[] labels = new String[types.length];
                    for (int i = 0; i < types.length; i++) {
                        labels[i] = types[i].getLabel();
                    }
                    int answer = JOptionPane.showOptionDialog(ChessClient.this, "어떤 기물로 바꿀까요?", "기물 변신",
                            JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
                    if (answer >= 0) {
                        sendMessage(ChessMessage.rewardPick(square, types[answer]));
                    }
                } else {
                    sendMessage(ChessMessage.rewardPick(square, null));
                }
            }
        });
    }

    // 이벤트 화면과 보상 선택 상태를 모두 끝낸다 (게임이 끝났거나 방을 나갈 때)
    private void endEventUi() {
        eventActive = false;
        rewardWaiting = false;
        pendingReward = null;
        eventPanel.stop();
        gameCards.show(gamePanelCards, BOARD_CARD);
        boardPanel.setPickListener(null);
        boardPanel.setOverlay(null);
    }

    // 게임이 시작되면 "게임 스타트!"를 1초 동안 판 위에 보여 준다
    private void showStartOverlay() {
        flashOverlay("게임 스타트!", 1000);
    }

    private String rewardDescription(RewardType reward) {
        return reward == RewardType.TRANSFORM
                ? "기물 변신 (내 기물 하나를 다른 기물로 바꾸고, 내가 2번 이동할 때까지 유지)"
                : "선택한 기물을 연속으로 2번 이동";
    }

    // 게임 안내(이벤트 결과, 보상, 오류 등)를 잠깐 보였다가 저절로 사라지는 안내창으로 보여 준다. 채팅창은 대화에만 쓴다
    private void showNotice(String text, int millis) {
        if (noticeDialog != null) {
            noticeDialog.dispose();
        }
        final JDialog dialog = new JDialog(this, "알림", false);
        String safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); // 이름에 html 문자가 있어도 글자 그대로 보이게
        JLabel label = new JLabel("<html><div style='text-align:center; width:260px'>" + safe + "</div></html>", SwingConstants.CENTER);
        label.setFont(new Font("Malgun Gothic", Font.BOLD, 15));
        label.setBorder(BorderFactory.createEmptyBorder(20, 30, 20, 30));
        dialog.add(label);
        dialog.setFocusableWindowState(false); // 답을 입력하는 중에 포커스를 빼앗지 않는다
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
        noticeDialog = dialog;
        Timer timer = new Timer(millis, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialog.dispose();
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    // 판 위에 큰 글자를 잠깐 보여 준다
    private void flashOverlay(String text, int millis) {
        boardPanel.setOverlay(text);
        Timer timer = new Timer(millis, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                boardPanel.setOverlay(null);
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    // 방을 나가거나 연결이 끊겼을 때: 게임 상태를 처음으로 돌린다
    private void resetGame() {
        endEventUi();
        stopTurnClock();
        spectating = false;
        countingDown = false;
        playing = false;
        mySide = null;
        turn = null;
        currentRoom = null;
        boardPanel.reset();
        showGameStatus();
    }

    // 목록에서 고른 방에 입장을 요청한다
    private void joinSelectedRoom() {
        RoomInfo room = roomList.getSelectedValue();
        if (room == null) {
            l_lobbyMessage.setText("입장할 방을 선택하세요.");
            return;
        }
        sendMessage(ChessMessage.joinRoom(room.getId()));
    }

    private void sendChat() {
        String text = t_input.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        sendMessage(ChessMessage.chat(text));
        t_input.setText("");
    }

    private void printChat(String text) {
        t_chat.append(text + "\n");
        t_chat.setCaretPosition(t_chat.getDocument().getLength());
    }

    // 상태에 맞는 화면을 가운데에 보여 준다: 로그인 전 = 표시창, 로그인 후 = 대기방, 방에 들어가면 = 방 안
    private void showScreen() {
        String card = !loggedIn ? LOG_CARD : (!inRoom ? LOBBY_CARD : ROOM_CARD);
        cardLayout.show(centerPanel, card);
        if (!card.equals(currentCard)) {
            // 체스판이 있는 방 화면에서만 창을 크게 한다
            currentCard = card;
            this.setSize(ROOM_CARD.equals(card) ? new Dimension(760, 680) : new Dimension(480, 400));
        }
    }

    // 접속이 끊어졌을 때: 로그인/방 상태를 처음으로 돌리고 표시창 화면으로 돌아간다
    private void resetState() {
        loggedIn = false;
        inRoom = false;
        myName = null;
        resetGame();
        roomListModel.clear();
        showScreen();
    }

    // 연결/로그인 상태에 맞게 입력칸과 버튼을 켜고 끈다
    private void updateButtons() {
        boolean connected = isConnected();
        b_connect.setText(connected ? "로그인" : "접속하기");
        b_connect.setEnabled(!connected || !loggedIn);
        b_disconnect.setEnabled(connected);
        b_exit.setEnabled(!connected);
        t_id.setEnabled(!loggedIn);
        t_serverId.setEnabled(!connected);
        t_port.setEnabled(!connected);
    }

    // 인자: [x] [y]. 한 PC에서 여러 개 띄울 때 겹치지 않게 창 위치를 줄 수 있다
    public static void main(String[] args) {
        String serverAddress = "localhost";
        int serverPort = 54321;
        ChessClient chessClient = new ChessClient(serverAddress, serverPort);
        if (args.length >= 2) {
            chessClient.setLocation(Integer.parseInt(args[0]), Integer.parseInt(args[1]));
        }
    }
}
