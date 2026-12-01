// 2271323 김동영
package chenss.common;

// 서버가 요청을 거절할 때 ERROR 메시지에 담는 이유
public enum ErrorCode {
    NAME_TAKEN,        // 이미 접속 중인 이름
    NAME_INVALID,      // 이름 규칙(1~10자, 공백만 불가)을 어김
    NOT_LOGGED_IN,     // 로그인 전에 다른 요청을 보냄
    ROOM_UNAVAILABLE,  // 이미 방에 들어가 있거나, 방에 들어가 있지 않은데 나가려 함
    CANNOT_START,      // 방장이 아니거나, 두 명이 아니거나, 상대가 준비하지 않았거나, 이미 시작해서 시작할 수 없음
    GAME_IN_PROGRESS,  // 카운트다운이나 게임 중이라 나가기, 준비 변경을 할 수 없음
    GAME_NOT_STARTED,  // 게임 중이 아닌데 이동을 요청함
    NOT_YOUR_TURN,     // 내 차례가 아닌데 이동을 요청함
    INVALID_MOVE       // 갈 수 없는 칸으로 이동을 요청함
}
