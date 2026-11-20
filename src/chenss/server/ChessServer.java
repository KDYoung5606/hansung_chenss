// 2271323 김동영
package chenss.server;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.MessageType;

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
import java.util.Vector;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

// 1단계: 접속한 사용자의 로그인 이름이 이미 쓰이고 있는지만 판단하는 서버
public class ChessServer extends JFrame {

    private static final int MAX_NAME_LENGTH = 10;

    private JTextArea t_display;
    private JButton b_connect;
    private JButton b_disconnect;
    private JButton b_exit;
    private ServerSocket serverSocket;
    private int port;
    private Thread serverThread = null;
    private Vector<ClientHandler> users = new Vector<ClientHandler>();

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

    // 이름 규칙(1~10자, 공백만 불가)을 확인하고, 이미 접속 중인 이름이면 막는다.
    // 두 사람이 동시에 같은 이름으로 로그인해도 한 명만 통과하도록 synchronized로 한 번에 하나씩 처리한다
    private synchronized void handleLogin(ClientHandler handler, String text) {
        if (handler.name != null) {
            handler.sendMessage(ChessMessage.error(ErrorCode.NAME_INVALID, "이미 로그인했습니다."));
            return;
        }
        String name = text == null ? "" : text.trim();
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            handler.sendMessage(ChessMessage.error(ErrorCode.NAME_INVALID, "이름은 1~" + MAX_NAME_LENGTH + "자로 입력하세요."));
            return;
        }
        for (ClientHandler user : users) {
            if (user != handler && name.equalsIgnoreCase(user.name)) {
                handler.sendMessage(ChessMessage.error(ErrorCode.NAME_TAKEN, "해당 이름은 현재 사용중입니다. 다른 이름을 사용하세요."));
                return;
            }
        }
        handler.name = name;
        printDisplay(name + " 로그인. 현재 접속자 수 " + users.size());
        handler.sendMessage(ChessMessage.loginOk(name));
    }

    // 접속이 끊어진 경우: 접속자 목록에서 제거 (이름도 함께 풀려서 다시 쓸 수 있다)
    private synchronized void handleDisconnect(ClientHandler handler) {
        users.remove(handler);
        printDisplay((handler.name == null ? "접속자" : handler.name) + " 퇴장. 현재 접속자 수 " + users.size());
    }

    // 로그인 이름(name)은 ChessServer의 synchronized 메서드 안에서만 바꾼다
    class ClientHandler extends Thread {
        private Socket clientSocket;
        private ObjectOutputStream out;
        String name;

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
                    }
                }
            } catch (IOException | ClassNotFoundException e) {
                // 접속이 끊어진 경우 run()에서 정리
            }
        }

        // 다른 접속자의 스레드에서도 보내게 될 것이므로 한 번에 하나씩만 쓴다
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
