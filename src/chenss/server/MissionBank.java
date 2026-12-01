package chenss.server;

import chenss.common.MissionType;
import chenss.common.RewardType;

import java.util.Random;

// 이벤트 미션의 문제와 정답, 보상을 정한다. 정답은 서버만 안다
// 발표용으로 첫 이벤트는 덧셈 + 기물 변신, 두 번째는 단어 입력 + 2번 이동으로 정해져 있고, 세 번째부터는 모두 랜덤이다
public class MissionBank {

    public static class Mission {
        private final MissionType type;
        private final String question;
        private final String answers; // 정답이 여러 개면 | 로 구분

        Mission(MissionType type, String question, String answers) {
            this.type = type;
            this.question = question;
            this.answers = answers;
        }

        public MissionType getType() {
            return type;
        }

        public String getQuestion() {
            return question;
        }

        // 앞뒤 공백은 무시하고 대소문자는 구분하지 않는다
        public boolean isCorrect(String input) {
            if (input == null) {
                return false;
            }
            String trimmed = input.trim();
            for (String answer : answers.split("\\|")) {
                if (answer.equalsIgnoreCase(trimmed)) {
                    return true;
                }
            }
            return false;
        }
    }

    // 빨리 쓸 단어들 (네트워크 프로그래밍 용어)
    private static final String[] WORDS = {
        "소켓", "프로토콜", "직렬화", "스레드", "바이트스트림", "클라이언트", "동기화", "포트번호",
        "Socket", "Protocol", "Thread", "ServerSocket", "ObjectOutputStream", "synchronized", "localhost", "handshake"
    };

    // 설명을 보고 맞힐 용어들: {설명, 정답(여러 개면 | 로 구분)}
    private static final String[][] QUIZ = {
        {"웹 문서를 주고받을 때 쓰는 프로토콜 이름은? (영어)", "HTTP"},
        {"연결 지향적이고 신뢰성 있는 전송 계층 프로토콜은? (영어)", "TCP"},
        {"자바에서 클라이언트와 서버 사이의 연결 양 끝을 나타내는 클래스는? (영어)", "Socket"},
        {"자바에서 서버가 클라이언트의 접속을 기다릴 때 쓰는 클래스는? (영어)", "ServerSocket"},
        {"객체를 바이트로 바꿔 전송할 수 있게 하는 것을 무엇이라 하는가?", "직렬화|serialization"},
        {"한 프로그램 안에서 동시에 실행되는 작업 흐름은?", "스레드|thread"},
        {"컴퓨터 안에서 프로그램을 구별하는 번호는?", "포트|포트번호|port"},
        {"통신할 때 주고받는 규칙과 약속을 뜻하는 말은?", "프로토콜|protocol"}
    };

    private final Random random;

    public MissionBank(Random random) {
        this.random = random;
    }

    // eventNumber번째 이벤트의 미션 (1번째는 덧셈, 2번째는 단어 입력, 이후는 랜덤)
    public Mission createMission(int eventNumber) {
        MissionType type = eventNumber == 1 ? MissionType.ADDITION
                : eventNumber == 2 ? MissionType.TYPING
                : MissionType.values()[random.nextInt(MissionType.values().length)];
        switch (type) {
            case ADDITION:
                int a = 100 + random.nextInt(900);
                int b = 100 + random.nextInt(900);
                return new Mission(type, a + " + " + b + " = ?", String.valueOf(a + b));
            case TYPING:
                String word = WORDS[random.nextInt(WORDS.length)];
                return new Mission(type, "다음 단어를 그대로 입력하세요: " + word, word);
            default:
                String[] quiz = QUIZ[random.nextInt(QUIZ.length)];
                return new Mission(type, quiz[0], quiz[1]);
        }
    }

    // eventNumber번째 이벤트의 보상 (1번째는 변신, 2번째는 2번 이동, 이후는 랜덤)
    public RewardType createReward(int eventNumber) {
        if (eventNumber == 1) {
            return RewardType.TRANSFORM;
        }
        if (eventNumber == 2) {
            return RewardType.DOUBLE_MOVE;
        }
        return RewardType.values()[random.nextInt(RewardType.values().length)];
    }
}
