// 2271323 김동영
package chenss.common;

public enum MessageType {
  // 클라이언트 -> 서버
  LOGIN,           // 로그인 (text = 이름)
  CREATE_ROOM,     // 방 만들기 (만든 사람이 선수로 입장, 방장)
  JOIN_ROOM,       // 방 입장 (roomId, role = 선수/관전)
  SIT,             // 관전자가 빈 선수 자리에 앉기
  READY,           // 준비 / 준비 취소 (방장이 아닌 선수)
  START_GAME,      // 게임 시작 (방장)
  LEAVE_ROOM,      // 방 나가기
  RESIGN,          // 항복
  MOVE,            // 이동 요청 (move)
  MISSION_ANSWER,  // 미션 답 제출 (text)
  FORK_ROOM,       // 관전자가 특정 수 시점(moveCount)에서 새 방 만들기
  CHAT,            // 채팅 (text)

  // 서버 -> 클라이언트
  LOGIN_OK,        // 로그인 성공 (text = 이름)
  ERROR,           // 요청 실패 (error = 이유, text = 안내 문구)
  ROOM_LIST,       // 대기방 목록 (rooms)
  ROOM_STATE,      // 방 전체 상태 (state): 입장, 퇴장, 준비, 이동 등 방이 바뀔 때마다 방 안 전원에게
  LOBBY,           // 대기방으로 돌아감 (방 나가기 완료)
  GAME_OVER,       // 게임 종료 (color = 승자, reason)
  MISSION_START,   // 찬스 미션 시작 (mission)
  MISSION_RESULT,  // 찬스 미션 결과 (color = 승자 또는 null, text)
  SYSTEM,          // 안내 문구 (text)
  // CHAT은 서버가 방 전원에게 "이름 : 내용"으로 다시 보낼 때도 쓴다
}
