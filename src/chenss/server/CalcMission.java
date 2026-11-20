// 2271323 김동영
package chenss.server;

import chenss.common.MissionInfo;
import chenss.common.MissionType;
import java.util.Random;

// 빠른 계산: 세 자리 수 + 세 자리 수
public class CalcMission implements Mission {
  private static final Random RANDOM = new Random();

  private final int answer;
  private final MissionInfo info;

  public CalcMission(int seconds) {
    int a = 100 + RANDOM.nextInt(900);
    int b = 100 + RANDOM.nextInt(900);
    answer = a + b;
    info = new MissionInfo(MissionType.CALC, a + " + " + b + " = ?", seconds);
  }

  @Override
  public MissionInfo getInfo() {
    return info;
  }

  @Override
  public boolean isCorrect(String text) {
    try {
      return Integer.parseInt(text.trim()) == answer;
    } catch (NumberFormatException e) {
      return false;
    }
  }
}
