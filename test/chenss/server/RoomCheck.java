// 2271323 김동영
package chenss.server;

import chenss.common.Move;
import chenss.common.PieceColor;

// 방 규칙(찬스 칸, 미션 발동, 4수 쿨다운, 한 번 더 이동, 분기)과 계산 미션 판정 확인용. "OK"가 나오면 통과
public class RoomCheck {

  private static void check(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }

  private static GameRoom startedRoom(int id) {
    GameRoom room = new GameRoom(id, "방 " + id);
    room.startGame();
    return room;
  }

  public static void main(String[] args) {
    // 계산 미션: "a + b = ?" 의 합만 정답
    CalcMission calc = new CalcMission(20);
    String[] parts = calc.getInfo().getPrompt().split(" ");
    int sum = Integer.parseInt(parts[0]) + Integer.parseInt(parts[2]);
    check(parts[0].length() == 3 && parts[2].length() == 3, "세 자리 + 세 자리");
    check(calc.isCorrect(" " + sum + " "), "정답(공백 무시)");
    check(!calc.isCorrect("" + (sum + 1)), "오답");
    check(!calc.isCorrect("abc"), "숫자가 아닌 답은 오답");

    // 게임이 시작되기 전에는 둘 수 없다
    GameRoom waiting = new GameRoom(1, "방 1");
    check(!waiting.tryMove(PieceColor.WHITE, new Move(6, 4, 4, 4)), "시작 전에는 이동 불가");

    // 시작 점수(39점)에서는 찬스 칸이 생기지 않는다
    GameRoom plain = startedRoom(2);
    check(plain.tryMove(PieceColor.WHITE, new Move(6, 4, 4, 4)), "e2-e4");
    check(!plain.hasHiddenSquare(), "점수가 25점 초과면 찬스 칸 없음");

    // 찬스 칸에 도착하면 미션이 시작되고, 미션 중에는 이동할 수 없다
    GameRoom room = startedRoom(3);
    GameRoom.chanceScoreLimit = 100; // 쿨다운 확인을 위해 조건을 항상 만족시킨다
    room.setHiddenSquare(4, 4);
    check(room.tryMove(PieceColor.WHITE, new Move(6, 4, 4, 4)), "찬스 칸(e4)으로 이동");
    check(room.getMission() != null, "미션 시작");
    check(!room.hasHiddenSquare(), "발동한 찬스 칸은 사라짐");
    check(!room.tryMove(PieceColor.BLACK, new Move(1, 3, 3, 3)), "미션 중에는 이동 불가");
    room.endMission();

    // 미션 후 4수 동안은 새 찬스 칸이 생기지 않고, 4번째 수에서 다시 생긴다
    check(room.tryMove(PieceColor.BLACK, new Move(1, 3, 3, 3)), "d7-d5");
    check(!room.hasHiddenSquare(), "쿨다운 1수 후");
    check(room.tryMove(PieceColor.WHITE, new Move(7, 1, 5, 2)), "Nb1-c3");
    check(!room.hasHiddenSquare(), "쿨다운 2수 후");
    check(room.tryMove(PieceColor.BLACK, new Move(0, 1, 2, 2)), "Nb8-c6");
    check(!room.hasHiddenSquare(), "쿨다운 3수 후");
    check(room.tryMove(PieceColor.WHITE, new Move(7, 6, 5, 5)), "Ng1-f3");
    check(room.hasHiddenSquare(), "쿨다운 4수 후 새 찬스 칸");
    GameRoom.chanceScoreLimit = 25;

    // 한 번 더 이동: 효과를 받은 편은 이동 후에도 차례를 유지하고, 한 번 쓰면 사라진다
    GameRoom extra = startedRoom(4);
    extra.grantExtraMove(PieceColor.WHITE);
    check(extra.tryMove(PieceColor.WHITE, new Move(6, 4, 4, 4)), "e2-e4");
    check(extra.getTurn() == PieceColor.WHITE, "효과로 WHITE가 차례를 유지");
    check(extra.tryMove(PieceColor.WHITE, new Move(6, 3, 4, 3)), "d2-d4 (추가 이동)");
    check(extra.getTurn() == PieceColor.BLACK, "효과는 한 번만 적용");

    // 분기: 앞 N수를 가져와 그 판에서 시작하고, 한 번 시작한 뒤에는 처음부터 다시 시작한다.
    // 한 번 더 이동이 섞인 기록(WHITE, WHITE)도 그대로 재생된다
    check(extra.canForkAt(2) && !extra.canForkAt(0) && !extra.canForkAt(3), "분기 가능한 수 범위는 1 ~ 기록 수");
    GameRoom fork = GameRoom.forkOf(extra, 9, 2);
    check(fork.getMoveCount() == 2 && fork.getTurn() == PieceColor.BLACK, "2수까지 가져온 판, 차례는 BLACK");
    fork.startGame();
    check(fork.getMoveCount() == 2, "분기한 방의 첫 게임은 가져온 판에서 시작");
    check(fork.tryMove(PieceColor.BLACK, new Move(1, 4, 3, 4)), "분기한 판에서 이어서 두기");
    fork.finishGame();
    fork.startGame();
    check(fork.getMoveCount() == 0 && fork.getTurn() == PieceColor.WHITE, "두 번째 게임은 처음부터");

    System.out.println("OK");
  }
}
