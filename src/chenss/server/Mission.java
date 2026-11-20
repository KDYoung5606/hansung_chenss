// 2271323 김동영
package chenss.server;

import chenss.common.MissionInfo;

// 서버가 출제하고 판정하는 찬스 미션. 정답은 서버만 안다
public interface Mission {
  MissionInfo getInfo();

  boolean isCorrect(String answer);
}
