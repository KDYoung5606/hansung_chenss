// 2271323 김동영
package chenss.client;

import chenss.common.ChessMessage;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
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
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

// 1단계: 서버에 접속하고 이름(아이디)으로 로그인하는 클라이언트
public class ChessClient extends JFrame {

    private JTextArea t_display;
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
        add(createDisplayPanel(), BorderLayout.CENTER);
        JPanel bottomPanel = new JPanel(new BorderLayout());
        bottomPanel.add(createInfoPanel(), BorderLayout.CENTER);
        bottomPanel.add(createControlPanel(), BorderLayout.SOUTH);
        add(bottomPanel, BorderLayout.SOUTH);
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
            in.setObjectInputFilter(ChessMessage.INPUT_FILTER);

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
            loggedIn = false;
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
                loggedIn = false;
                printDisplay("서버와의 연결이 종료됐습니다.");
                updateButtons();
            }
        });
    }

    private void handleMessage(ChessMessage message) {
        switch (message.getType()) {
            case LOGIN_OK:
                loggedIn = true;
                printDisplay(message.getText() + "님, 로그인했습니다.");
                updateButtons();
                break;
            case ERROR:
                // 로그인 실패: 안내 문구를 보여 주고 같은 연결에서 이름을 다시 입력받는다
                printDisplay(message.getText());
                t_id.selectAll();
                t_id.requestFocusInWindow();
                break;
            default:
                break;
        }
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
