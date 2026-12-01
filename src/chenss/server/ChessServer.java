// 2271323 김동영
package chenss.server;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.MessageType;
import chenss.common.Piece;
import chenss.common.PieceType;
import chenss.common.RoomInfo;
import chenss.common.Side;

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
import java.util.Vector;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

// 3단계: 로그인 이름 중복 확인 + 방 만들기/입장/나가기, 방 목록, 방 안 채팅을 처리하는 서버
public class ChessServer extends JFrame {

    private static final int MAX_NAME_LENGTH = 10; // 이름의 최대 길이
    private static final int COUNTDOWN_SECONDS = 3; // 게임 시작 전 카운트다운 초
    private static final int MAX_CHAT_LENGTH = 200; // 한번의 챗팅 안에 몇개의 글자를 쓸 수 있는지에 대한 정보

    private JTextArea t_display;
    private JButton b_connect;
    private JButton b_disconnect;
    private JButton b_exit;
    private ServerSocket serverSocket;
    private int port;
    private Thread serverThread = null;
    private Vector<ClientHandler> users = new Vector<ClientHandler>(); // 서버에 접속한 클라이언트를 한번에 관리하기 위한 벡터 객체

    private Map<Integer, Room> rooms = new LinkedHashMap<Integer, Room>(); // 만들어진 방을 한번에 관리하기 위한 hashmap 객체
    private int nextRoomId = 1; // 임의의 roomid, 방이 만들어질 떄마다 1씩 증가하는 방식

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

    // 서버를 시작하면 스레드로 startServer() 메서드를 실행한다.
    public void runServer() {
        serverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                startServer();
            }
        });
        serverThread.start();
    }

    // 서버 연결을 종료하면 serverThread 객체를 null로 바꾼 다음에 서버소켓을 닫아준다. 또한 현재 서버에 접속한 클라이언트들의 접속을 모두
    // 닫아준다. -> 안전한 종료를 위해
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

    // startServer() 메서드는 이제 서버 소켓을 하나 만든다. 그리고 반복문을 통해서 serverSocket.accept()를 실행한다. 클라이언트가 접속을 요청하면
    // 그 다음 줄로 넘어가게 된다. clientHandler 객체는 스레드 객체이다. 그리고 만들어진 스레드 객체를 vector로 한번에 관리할 수 있도록
    // add 해준다. 그 다음에 해당 스레드를 시작한다.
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

    // 이름 규칙에 어긋나거나 같은 이름이 이미 있으면 에러 코드를 보내 로그인을 거절한다. 연결은 끊지 않아 같은 연결에서 다시 입력할 수 있다.
    private synchronized void handleLogin(ClientHandler handler, String text) {
        if (handler.name != null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.NAME_INVALID, "이미 로그인했습니다."));
            return;
        }
        String name = text == null ? "" : text.trim(); // text가 null이면 빈 문자열, 아니라면 앞뒤 공백을 지운다.
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) { // 이름이 비워져잇으면 에러코드를 반환, 최대길이를 넘어가면 에러반환
            handler.sendMessage(ChessMessage.error(ErrorCode.NAME_INVALID, "이름은 1~" + MAX_NAME_LENGTH + "자로 입력하세요."));
            return;
        }
        for (ClientHandler user : users) { // 접속 중인 모든 유저(users)를 하나씩 확인한다.
            if (user != handler && name.equalsIgnoreCase(user.name)) { // 자기 자신이 아닌 다른 접속자가 대소문자 구분 없이 같은 이름을 쓰고 있다면 에러코드 반환
                handler.sendMessage(ChessMessage.error(ErrorCode.NAME_TAKEN, "해당 이름은 현재 사용중입니다. 다른 이름을 사용하세요."));
                return;
            }
        }

        // 모두 통과하면 이름을 저장하고 로그인 성공(LOGIN_OK)과 현재 방 목록을 보낸다
        handler.name = name;
        printDisplay(name + " 로그인. 현재 접속자 수 " + users.size());
        handler.sendMessage(ChessMessage.loginOk(name));
        handler.sendMessage(ChessMessage.roomList(roomInfos()));
    }

    // 현재 만들어져 있는 모든 방의 정보를 배열로 만든다
    private RoomInfo[] roomInfos() {
        RoomInfo[] infos = new RoomInfo[rooms.size()];
        int i = 0;
        for (Room room : rooms.values()) {
            infos[i++] = room.toInfo();
        }
        return infos;
    }

    // 로그인했고 방에 들어가지 않은(대기방에 있는) 접속자 모두에게 현재 방 목록을 보낸다 / 접속자 전체를 담은 users를 돌면서 이 조건에 맞는 사람에게만 보낸다
    private void broadcastRoomList() {
        ChessMessage message = ChessMessage.roomList(roomInfos());
        for (ClientHandler user : users) {
            if (user.name != null && user.room == null) {
                user.sendMessage(message);
            }
        }
    }

    // 새 방을 만들고 만든 사람을 방장으로 들어가게 한다, 여러 명이 동시에 방을 만들어도 방 번호와 방 목록이 어긋나지 않도록 synchronized로 한 번에 하나씩 처리한다.
    private synchronized void handleCreateRoom(ClientHandler handler) {
        if (handler.room != null) { // room이 null이 아니라면 즉, 이미 방에 들어가 있는 클라이언트가 방 만들기를 요청하면.
            // 에러코드 반환
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "이미 방에 들어가 있습니다."));
            return;
        }
        Room room = new Room(nextRoomId, handler); // 새로운 room 객체를 만들고, 해당 방에 방장을 handler 즉 방을 만든 클라이언트로 한다.
        nextRoomId++; // 다음 방에 id를 위해서 1 증가
        rooms.put(room.getId(), room); // 방에 대한 정보를 한번에 처리하기 위한 hashmap 객체에 만들어진 방을 추가.
        handler.room = room; // 해당 사용자가 접속한 방에 대한 정보를 저장.
        printDisplay(room.getName() + " 생성 (방장 " + handler.name + ")");
        handler.sendMessage(ChessMessage.roomState(room.toInfo()));
        broadcastRoomList(); // 방이 만들어지면 대기방에 있는 접속자들에게 바뀐 방 목록을 보낸다.
    }

    // 목록에서 고른 방에 들어간다. 방 안 모두에게 입장을 알리고 방 정보를 다시 보낸다, 여러 명이 동시에 입장해도 방 참가자 목록이 어긋나지 않도록
    // 해당 메서드는 synchronized로 선언했다.
    private synchronized void handleJoinRoom(ClientHandler handler, int roomId) {
        Room room = rooms.get(roomId);
        if (handler.room != null) { // 만약에 접속하는 클라이언트가 room이 null이 아니라면 이미 다른 방에 들어가 있따는 의미이므로
            // 오류코드 반환
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "이미 방에 들어가 있습니다."));
            return;
        }
        if (room == null) { // 방이 null이라면, 들어갈 수 있는 방이 없다는 의미이므로 에러코드 반환
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "입장할 수 없는 방입니다."));
            return;
        }
        room.add(handler);
        handler.room = room;
        printDisplay(room.getName() + " : " + handler.name + " 입장");
        room.broadcast(ChessMessage.system(handler.name + "님이 입장했습니다."));
        room.broadcast(ChessMessage.roomState(room.toInfo()));
        broadcastRoomList(); // 인원이 바뀐 방 목록을 대기방에 있는 접속자들에게 보내기 (방 안 사람들은 위에서 이미 받았다)
    }

    // 같은 방 사람들에게 "이름 : 내용"으로 전달한다
    private synchronized void handleChat(ClientHandler handler, String text) {
        if (handler.room == null) { // 만약에 해당 클라이언트가 접속한 방이 없다면 채팅에 참여 할 수 없다는 의미의 에러코드 반환
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "방에 들어간 뒤 채팅할 수 있습니다."));
            return;
        }
        if (text == null || text.trim().isEmpty()) { // 공백이거나, 비어있느면 return
            return;
        }
        String trimmed = text.trim();
        if (trimmed.length() > MAX_CHAT_LENGTH) { // 최대길이 (200) 보다 크면 200까지만 자른다.
            trimmed = trimmed.substring(0, MAX_CHAT_LENGTH);
        }
        printDisplay(handler.room.getName() + " : " + handler.name + " : " + trimmed);
        handler.room.broadcast(ChessMessage.chat(handler.name + " : " + trimmed));
    }

    // 방을 나가 대기방으로 돌려보낸다. 나간 사람도 대기방 목록을 받는다
    private synchronized void handleLeaveRoom(ClientHandler handler) {
        // 카운트다운 중이거나 게임 중인 선수는 나갈 수 없다. 게임이 끝나야(항복 포함) 나갈 수 있다
        if (handler.room != null && handler.room.isBusy() && handler.room.sideOf(handler) != null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.GAME_IN_PROGRESS, "게임 중에는 나갈 수 없습니다. 항복하거나 게임이 끝난 뒤 나가세요."));
            return;
        }
        if (!leaveRoom(handler)) { // 현재 나간 유저는 반드시 방에 접속해야한다 즉 room이 null이 아니여야 한다. 만약에 null이라며 에러코드 반환
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "방에 들어가 있지 않습니다."));
            return;
        }
        handler.sendMessage(ChessMessage.lobby()); // 나간 사람에게 대기방으로 돌아가라고 알림
        broadcastRoomList();
    }

    // 방에서 빠진다. 아무도 남지 않은 방은 없앤다. 방에 있었으면 true
    private boolean leaveRoom(ClientHandler handler) {
        Room room = handler.room;
        if (room == null) {
            return false;
        }
        // 게임 중인 선수가 나가면 남은 사람의 승리로 게임을 끝낸다
        Side leaving = room.sideOf(handler);
        boolean endsGame = room.isPlaying() && leaving != null;
        boolean cancelsCountdown = room.isCountingDown() && leaving != null;
        room.remove(handler); // 방에서 해당 사용자를 제거
        handler.room = null; // 해당 사용자의 room을 null로 함
        if (room.isEmpty()) { // 방에 아무도 없다면 방을 삭제
            room.endGame(); // 카운트다운 스레드가 남은 방에서 게임을 시작하지 않도록 상태를 닫는다
            rooms.remove(room.getId());
            printDisplay(room.getName() + " 삭제");
        } else { // 방에 사람이 남아있다면 남은 사람에게 퇴장 안내와 바뀐 방 정보를 보낸다.
            room.broadcast(ChessMessage.system(handler.name + "님이 나갔습니다."));
            room.broadcast(ChessMessage.roomState(room.toInfo()));
            if (endsGame) {
                finishGame(room, leaving.opposite(), "상대가 나감");
            } else if (cancelsCountdown) {
                room.cancelCountdown();
                printDisplay(room.getName() + " : 상대가 나가 시작 취소");
                room.broadcast(ChessMessage.countdown(0));
                room.broadcast(ChessMessage.roomState(room.toInfo()));
            }
        }
        return true;
    }

    // 게임을 끝내고 방 안 모두에게 이긴 편과 이유를 알린다. 준비 상태가 풀렸으므로 방 정보도 다시 보낸다
    private void finishGame(Room room, Side winner, String reason) {
        room.endGame();
        printDisplay(room.getName() + " : 게임 종료 (" + winner.getLabel() + " 승리, " + reason + ")");
        room.broadcast(ChessMessage.gameOver(room.getBoard(), winner, reason));
        room.broadcast(ChessMessage.roomState(room.toInfo()));
    }

    // 방장이 아닌 사람이 준비를 켜고 끈다. 바뀐 상태는 방 정보(ROOM_STATE)에 담아 방 안 모두에게 보낸다
    private synchronized void handleReady(ClientHandler handler) {
        Room room = handler.room;
        if (room == null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "방에 들어간 뒤 준비할 수 있습니다."));
            return;
        }
        if (room.isBusy()) {
            handler.sendMessage(ChessMessage.error(ErrorCode.GAME_IN_PROGRESS, "카운트다운이나 게임 중에는 준비를 바꿀 수 없습니다."));
            return;
        }
        if (!room.toggleReady(handler)) {
            handler.sendMessage(ChessMessage.error(ErrorCode.CANNOT_START, "방장은 준비할 수 없습니다."));
            return;
        }
        room.broadcast(ChessMessage.roomState(room.toInfo()));
    }

    // 방장이 시작을 요청한다. 상대가 준비한 경우에만 카운트다운을 시작하고, 끝나면 게임이 시작된다
    private synchronized void handleStartGame(ClientHandler handler) {
        Room room = handler.room;
        if (room == null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "방에 들어간 뒤 시작할 수 있습니다."));
            return;
        }
        if (!room.canStart(handler)) {
            handler.sendMessage(ChessMessage.error(ErrorCode.CANNOT_START, "방장이 두 명이 모이고 상대가 준비한 뒤에만 시작할 수 있습니다."));
            return;
        }
        room.startCountdown();
        printDisplay(room.getName() + " : 카운트다운 시작 (백 " + room.getWhite().name + ", 흑 " + room.getBlack().name + ")");
        runCountdown(room);
    }

    // 1초마다 남은 초를 보내고, 끝나면 게임을 시작한다. 기다리는 동안 서버가 멈추지 않게 별도 스레드로 센다
    private void runCountdown(final Room room) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (int seconds = COUNTDOWN_SECONDS; seconds >= 1; seconds--) {
                    if (!sendCountdown(room, seconds)) {
                        return;
                    }
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                beginGame(room);
            }
        }).start();
    }

    // 아직 카운트다운 중일 때만 보낸다. 선수가 나가서 취소됐으면 false
    private synchronized boolean sendCountdown(Room room, int seconds) {
        if (!room.isCountingDown()) {
            return false;
        }
        room.broadcast(ChessMessage.countdown(seconds));
        return true;
    }

    // 카운트다운이 끝나면 각자 자기 편과 시작 판을 받는다
    private synchronized void beginGame(Room room) {
        if (!room.isCountingDown()) {
            return;
        }
        room.startGame();
        printDisplay(room.getName() + " : 게임 시작");
        room.getWhite().sendMessage(ChessMessage.gameStart(room.getBoard(), Side.WHITE));
        room.getBlack().sendMessage(ChessMessage.gameStart(room.getBoard(), Side.BLACK));
    }

    // 항복: 항복한 쪽이 지고 상대가 이긴다
    private synchronized void handleResign(ClientHandler handler) {
        Room room = handler.room;
        if (room == null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "방에 들어가 있지 않습니다."));
            return;
        }
        Side side = room.sideOf(handler);
        if (!room.isPlaying() || side == null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.GAME_NOT_STARTED, "게임 중이 아닙니다."));
            return;
        }
        finishGame(room, side.opposite(), "항복");
    }

    // 기물 이동 요청. 게임 중이고 내 차례이고 갈 수 있는 칸이면 판을 바꾸고 방 안 모두에게 바뀐 판과 다음 차례를 보낸다
    private synchronized void handleMove(ClientHandler handler, int from, int to) {
        Room room = handler.room;
        if (room == null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.ROOM_UNAVAILABLE, "방에 들어가 있지 않습니다."));
            return;
        }
        ErrorCode problem = room.checkMove(handler, from, to);
        if (problem != null) {
            String text = problem == ErrorCode.GAME_NOT_STARTED ? "게임 중이 아닙니다."
                    : problem == ErrorCode.NOT_YOUR_TURN ? "내 차례가 아닙니다." : "갈 수 없는 칸입니다.";
            handler.sendMessage(ChessMessage.error(problem, text));
            return;
        }
        Side mover = room.getTurn();
        Piece captured = room.applyMove(from, to);
        room.broadcast(ChessMessage.move(from, to, room.getBoard(), room.getTurn()));
        // 킹을 잡으면 게임이 끝난다 (체크, 체크메이트 판정은 아직 없다)
        if (captured != null && captured.getType() == PieceType.KING) {
            finishGame(room, mover, "킹 포획");
        }
    }

    // 연결이 끊어지면 users에서 해당 사용자를 제거하고, 방에 있었다면 방에서도 내보낸다. users와 방 정보를 함께 바꾸므로 synchronized로 선언
    private synchronized void handleDisconnect(ClientHandler handler) {
        users.remove(handler);
        if (leaveRoom(handler)) {
            broadcastRoomList();
        }
        printDisplay((handler.name == null ? "접속자" : handler.name) + " 퇴장. 현재 접속자 수 " + users.size());
    }

    // 로그인 이름(name)과 들어가 있는 방(room)은 ChessServer의 synchronized 메서드 안에서만 바꾼다
    class ClientHandler extends Thread {
        private Socket clientSocket;
        private ObjectOutputStream out;
        String name;
        Room room;

        public ClientHandler(Socket clientSocket) {
            this.clientSocket = clientSocket;
        }

        // 전달받은 객체에서 message의 코드를 보고 판단한다. 
        private void receiveMessages(Socket cs) {
            try {
                // 양쪽이 출력 스트림을 먼저 만들어 flush해야 서로 기다리다 멈추지 않는다
                out = new ObjectOutputStream(cs.getOutputStream());
                out.flush();
                ObjectInputStream in = new ObjectInputStream(cs.getInputStream());

                printDisplay("새 접속자. 현재 접속자 수 " + users.size());

                ChessMessage message;
                while ((message = (ChessMessage) in.readObject()) != null) {
                    if (message.getType() == MessageType.LOGIN) {
                        handleLogin(this, message.getText());
                    } else if (name == null) {
                        sendMessage(ChessMessage.error(ErrorCode.NOT_LOGGED_IN, "먼저 로그인하세요."));
                    } else if (message.getType() == MessageType.CREATE_ROOM) {
                        handleCreateRoom(this);
                    } else if (message.getType() == MessageType.JOIN_ROOM) {
                        handleJoinRoom(this, message.getRoomId());
                    } else if (message.getType() == MessageType.LEAVE_ROOM) {
                        handleLeaveRoom(this);
                    } else if (message.getType() == MessageType.CHAT) {
                        handleChat(this, message.getText());
                    } else if (message.getType() == MessageType.READY) {
                        handleReady(this);
                    } else if (message.getType() == MessageType.START_GAME) {
                        handleStartGame(this);
                    } else if (message.getType() == MessageType.RESIGN) {
                        handleResign(this);
                    } else if (message.getType() == MessageType.MOVE) {
                        handleMove(this, message.getFrom(), message.getTo());
                    }
                }
            } catch (IOException | ClassNotFoundException e) {

            }
        }

        // 다른 접속자의 스레드에서도 보내게 될 것이므로 한 번에 하나씩만 쓴다
        public synchronized void sendMessage(ChessMessage msg) {
            try {
                if (out != null) {
                    out.writeObject(msg);
                    // 같은 판 객체를 바꿔서 다시 보내도 새 내용이 가도록 이미 보낸 객체 기록을 비운다
                    out.reset();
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
