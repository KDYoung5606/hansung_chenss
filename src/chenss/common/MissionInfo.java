// 2271323 김동영
package chenss.common;

import java.io.Serializable;

// 서버가 양쪽 클라이언트에게 보여 줄 미션 내용. 정답은 포함하지 않는다
public class MissionInfo implements Serializable {
  private static final long serialVersionUID = 1L;

  private final MissionType type;
  private final String prompt;
  private final int seconds;

  public MissionInfo(MissionType type, String prompt, int seconds) {
    this.type = type;
    this.prompt = prompt;
    this.seconds = seconds;
  }

  public MissionType getType() {
    return type;
  }

  public String getPrompt() {
    return prompt;
  }

  public int getSeconds() {
    return seconds;
  }
}
