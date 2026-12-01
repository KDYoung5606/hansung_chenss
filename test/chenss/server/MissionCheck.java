package chenss.server;

import chenss.common.MissionType;
import chenss.common.RewardType;

import java.util.Random;

// 이벤트 미션(문제, 정답, 보상) 확인용. 화면이 필요 없다. 마지막에 "OK"가 나오면 통과
public class MissionCheck {

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        MissionBank bank = new MissionBank(new Random(1));

        // 발표 순서: 첫 이벤트는 덧셈과 변신, 두 번째는 단어 입력과 2번 이동
        MissionBank.Mission first = bank.createMission(1);
        check(first.getType() == MissionType.ADDITION, "첫 이벤트는 덧셈");
        check(bank.createReward(1) == RewardType.TRANSFORM, "첫 보상은 변신");
        MissionBank.Mission second = bank.createMission(2);
        check(second.getType() == MissionType.TYPING, "두 번째 이벤트는 단어 입력");
        check(bank.createReward(2) == RewardType.DOUBLE_MOVE, "두 번째 보상은 2번 이동");

        // 덧셈: "a + b = ?" 문제의 정답은 a + b
        String[] parts = first.getQuestion().split(" ");
        int a = Integer.parseInt(parts[0]);
        int b = Integer.parseInt(parts[2]);
        check(a >= 100 && a <= 999 && b >= 100 && b <= 999, "3자리 수");
        check(first.isCorrect(String.valueOf(a + b)), "정답");
        check(first.isCorrect("  " + (a + b) + " "), "앞뒤 공백은 무시");
        check(!first.isCorrect(String.valueOf(a + b + 1)), "오답");
        check(!first.isCorrect(null) && !first.isCorrect(""), "빈 답은 오답");

        // 단어 입력: 제시한 단어를 그대로 쓰면 정답, 영어는 대소문자를 구분하지 않는다
        String word = second.getQuestion().substring(second.getQuestion().indexOf(": ") + 2);
        check(second.isCorrect(word), "제시한 단어는 정답");
        check(second.isCorrect(word.toUpperCase()) && second.isCorrect(word.toLowerCase()), "대소문자 무시");
        check(!second.isCorrect(word + "x"), "다르면 오답");

        // 세 번째부터는 랜덤: 모든 종류와 보상이 나온다. 용어 퀴즈의 정답이 여러 개일 때 하나만 맞아도 된다
        boolean[] seenMission = new boolean[MissionType.values().length];
        boolean[] seenReward = new boolean[RewardType.values().length];
        for (int i = 0; i < 200; i++) {
            MissionBank.Mission m = bank.createMission(3);
            seenMission[m.getType().ordinal()] = true;
            seenReward[bank.createReward(3).ordinal()] = true;
            check(m.getQuestion() != null && !m.getQuestion().isEmpty(), "문제가 비어 있지 않음");
        }
        for (boolean seen : seenMission) {
            check(seen, "모든 미션 종류가 나옴");
        }
        for (boolean seen : seenReward) {
            check(seen, "모든 보상이 나옴");
        }

        System.out.println("OK");
    }
}
