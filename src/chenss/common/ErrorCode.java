// 2271323 김동영
package chenss.common;

// 서버가 요청을 거절할 때 ERROR 메시지에 담는 이유
public enum ErrorCode {
    NAME_TAKEN,    // 이미 접속 중인 이름
    NAME_INVALID   // 이름 규칙(1~10자, 공백만 불가)을 어김
}
