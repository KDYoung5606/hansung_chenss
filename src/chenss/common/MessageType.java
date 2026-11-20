// 2271323 김동영
package chenss.common;

public enum MessageType {
    LOGIN,     // 클라이언트 -> 서버: 로그인 (text = 이름)
    LOGIN_OK,  // 서버 -> 클라이언트: 로그인 성공 (text = 이름)
    ERROR      // 서버 -> 클라이언트: 요청 실패 (error = 이유, text = 안내 문구)
}
