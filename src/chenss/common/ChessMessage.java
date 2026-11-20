// 2271323 김동영
package chenss.common;

import java.io.ObjectInputFilter;
import java.io.Serializable;

// 객체 스트림으로 주고받는 메시지. 종류(type)에 해당하는 필드만 채우고, 나머지는 null이다
public class ChessMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    // 받은 객체를 만들기 전에 클래스를 검사하는 허용 목록. 상대가 임의 클래스를 보내도 거부된다
    public static final ObjectInputFilter INPUT_FILTER = ObjectInputFilter.Config.createFilter(
            "chenss.common.*;java.lang.Enum;java.lang.String;maxdepth=10;!*");

    private final MessageType type;
    private final String text;
    private final ErrorCode error;

    private ChessMessage(MessageType type, String text, ErrorCode error) {
        this.type = type;
        this.text = text;
        this.error = error;
    }

    public static ChessMessage login(String name) {
        return new ChessMessage(MessageType.LOGIN, name, null);
    }

    public static ChessMessage loginOk(String name) {
        return new ChessMessage(MessageType.LOGIN_OK, name, null);
    }

    public static ChessMessage error(ErrorCode error, String text) {
        return new ChessMessage(MessageType.ERROR, text, error);
    }

    public MessageType getType() {
        return type;
    }

    public String getText() {
        return text;
    }

    public ErrorCode getError() {
        return error;
    }
}
