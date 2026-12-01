// 2271323 김동영
package chenss.server;

import chenss.common.ChessMessage;
import chenss.common.ErrorCode;
import chenss.common.MessageType;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;

// 로그인(이름 중복 확인) 확인용. 서버 창이 뜨므로 화면이 있는 환경에서 실행. 마지막에 "OK"가 나오면 통과
public class LoginCheck {

    // 테스트용 클라이언트: 객체 스트림으로 로그인 요청을 보내고 서버의 응답 하나를 읽는다
    private static class Client {
        final Socket socket;
        final ObjectOutputStream out;
        final ObjectInputStream in;

        Client(int port) throws Exception {
            socket = new Socket("localhost", port);
            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            in = new ObjectInputStream(socket.getInputStream());
            socket.setSoTimeout(2000);
        }

        ChessMessage login(String name) throws Exception {
            out.writeObject(ChessMessage.login(name));
            out.flush();
            return (ChessMessage) in.readObject();
        }

        void close() throws Exception {
            socket.close();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        int port = 54399;
        ChessServer server = new ChessServer(port);
        server.runServer();
        Thread.sleep(500);

        Client a = new Client(port);
        ChessMessage ok = a.login("alice");
        check(ok != null && ok.getType() == MessageType.LOGIN_OK && "alice".equals(ok.getText()), "처음 쓰는 이름은 로그인 성공");

        // 같은 이름(대소문자만 다름)은 거절되고, 접속은 유지된다
        Client b = new Client(port);
        ChessMessage taken = b.login("ALICE");
        check(taken != null && taken.getType() == MessageType.ERROR && taken.getError() == ErrorCode.NAME_TAKEN,
                "이미 접속 중인 이름은 NAME_TAKEN");

        // 이름 규칙: 공백만, 11자는 거절
        ChessMessage blank = b.login("   ");
        check(blank != null && blank.getError() == ErrorCode.NAME_INVALID, "공백만 있는 이름은 NAME_INVALID");
        ChessMessage tooLong = b.login("12345678901");
        check(tooLong != null && tooLong.getError() == ErrorCode.NAME_INVALID, "11자 이름은 NAME_INVALID");

        // 다른 이름으로 다시 입력하면 같은 연결에서 성공한다
        ChessMessage retry = b.login("bob");
        check(retry != null && retry.getType() == MessageType.LOGIN_OK, "다른 이름으로 재입력하면 성공");

        // 접속을 끊으면 이름이 풀려서 다시 쓸 수 있다
        a.close();
        Thread.sleep(300);
        Client c = new Client(port);
        ChessMessage again = c.login("alice");
        check(again != null && again.getType() == MessageType.LOGIN_OK, "접속을 끊은 이름은 다시 사용 가능");

        System.out.println("OK");
        System.exit(0);
    }
}
