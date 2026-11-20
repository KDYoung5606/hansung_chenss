// 2271323 김동영
package chenss.common;

// 서버가 요청을 거절할 때 ERROR 메시지에 담는 이유
public enum ErrorCode {
  NAME_TAKEN,          // 이미 접속 중인 이름
  NAME_INVALID,        // 이름 규칙(1~10자, 공백만 불가)을 어김
  NOT_LOGGED_IN,       // 로그인 전에 다른 요청을 보냄
  ROOM_UNAVAILABLE,    // 없는 방, 또는 이미 방에 들어가 있음
  SEAT_UNAVAILABLE,    // 선수 자리가 없거나, 게임 중인 방에는 선수로 참여할 수 없음
  NOT_ALLOWED,         // 권한/상태가 맞지 않는 요청 (방장만, 선수만, 준비 안 됨 등)
  INVALID_MOVE,        // 내 차례가 아니거나 둘 수 없는 이동
  MISSION_IN_PROGRESS, // 미션 중에는 이동할 수 없음
  WRONG_ANSWER         // 미션 오답
}
