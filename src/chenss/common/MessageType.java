// 2271323 김동영
package chenss.common;

public enum MessageType {
    // 클라이언트 -> 서버
    LOGIN,        // 로그인
    CREATE_ROOM,  // 방 만들기
    JOIN_ROOM,    // 방 입장
    LEAVE_ROOM,   // 방 나가기
    READY,        // 준비 / 준비 취소 (방장이 아닌 사람)
    START_GAME,   // 게임 시작 = 카운트다운 시작 (방장, 상대가 준비 상태일 때만)
    RESIGN,       // 항복

    // 서버 -> 클라이언트
    LOGIN_OK,     // 로그인 성공
    ERROR,        // 요청 실패 -> error코드같은 경우에는 이유와 해당 문제에 대한 안내문을 넣어준다.
    ROOM_LIST,    // 대기방 목록
    ROOM_STATE,   // 들어간 방의 정보 -> 입장, 퇴장 등 방이 바뀔 때마다 방 안 모두에게 알려준다.
    LOBBY,        // 로비 (대기방이동)
    SYSTEM,       // 안내 문구 -> 현재 사용자에 대한 입장, 퇴장 알림을 위한 코드
    COUNTDOWN,    // 시작 카운트다운 -> 남은 초(seconds): 3, 2, 1
    GAME_START,   // 게임 시작 -> 시작 판과 받는 사람의 편(side)
    GAME_OVER,    // 게임 종료 -> 이긴 편(side), 마지막 판, 종료 이유(text)

    // 양방향
    CHAT,         // 채팅. 서버는 "이름 : 내용" 형태로 방 안 모두에게 다시 보낸다
    MOVE          // 기물 이동. 클라이언트는 from, to만, 서버는 방 안 모두에게 바뀐 판과 다음 차례(side)까지 보낸다
}
