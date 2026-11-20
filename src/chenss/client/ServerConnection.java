// 2271323 김동영
package chenss.client;

import chenss.common.ChessMessage;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;

// 서버와의 통신 담당. 화면은 모르고, 받은 메시지를 MessageListener로 넘긴다
// 콜백은 수신 스레드에서 호출되므로 화면을 바꿀 때는 호출하는 쪽에서 invokeLater를 써야 한다
public class ServerConnection {

  public interface MessageListener {
    void onMessage(ChessMessage message);

    void onDisconnected();
  }

  private MessageListener listener;
  private Socket socket;
  private ObjectOutputStream out;
  private ObjectInputStream in;
  private Thread receiveThread;

  public ServerConnection(MessageListener listener) {
    this.listener = listener;
  }

  public void connect(String host, int port) throws IOException {
    socket = new Socket(host, port);
    // 서버와 같은 순서(출력 스트림 생성 후 flush -> 입력 스트림 생성)
    out = new ObjectOutputStream(socket.getOutputStream());
    out.flush();
    in = new ObjectInputStream(socket.getInputStream());
    in.setObjectInputFilter(ChessMessage.INPUT_FILTER);

    receiveThread = new Thread(new Runnable() {
      @Override
      public void run() {
        receiveMessages();
      }
    });
    receiveThread.start();
  }

  private void receiveMessages() {
    try {
      ChessMessage message;
      while ((message = (ChessMessage) in.readObject()) != null) {
        listener.onMessage(message);
      }
    } catch (IOException | ClassNotFoundException e) {
      // 아래에서 처리
    }
    // 사용자가 직접 끊은 경우(receiveThread == null)에는 알리지 않는다
    if (receiveThread == Thread.currentThread()) {
      listener.onDisconnected();
    }
  }

  public synchronized void send(ChessMessage message) {
    try {
      out.writeObject(message);
      out.flush();
    } catch (IOException e) {
      System.err.println("<클라이언트 전송 오류 > : " + e.getMessage());
    }
  }

  public void disconnect() {
    try {
      receiveThread = null;
      socket.close();
    } catch (IOException e) {
      System.err.println("<클라이언트 닫기 오류 > : " + e.getMessage());
    }
  }
}
