package interview.guide.modules.voiceinterview.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("语音监考行为分计算")
class VoiceProctorScoreCalculatorTest {

    @Test
    @DisplayName("没有离开画面事件时行为分为 100")
    void noEventsKeepsFullScore() {
        assertThat(VoiceProctorScoreCalculator.behaviorScore(0, 0, 5, 20, 10))
            .isEqualTo(100);
    }

    @Test
    @DisplayName("每次离开画面扣 5 分")
    void absencePenalty() {
        assertThat(VoiceProctorScoreCalculator.behaviorScore(2, 0, 5, 20, 10))
            .isEqualTo(90);
    }

    @Test
    @DisplayName("离开画面扣分封顶")
    void absencePenaltyIsCapped() {
        assertThat(VoiceProctorScoreCalculator.behaviorScore(10, 0, 5, 20, 10))
            .isEqualTo(80);
    }

    @Test
    @DisplayName("遮挡镜头扣 10 分")
    void coveredPenalty() {
        assertThat(VoiceProctorScoreCalculator.behaviorScore(0, 1, 5, 20, 10))
            .isEqualTo(90);
    }

    @Test
    @DisplayName("行为分最低为 0")
    void scoreNeverNegative() {
        assertThat(VoiceProctorScoreCalculator.behaviorScore(10, 10, 5, 20, 10))
            .isEqualTo(0);
    }

    @Test
    @DisplayName("没有监考数据时综合分等于技术分")
    void finalScoreWithoutProctoring() {
        assertThat(VoiceProctorScoreCalculator.finalScore(82, 100, false, 0.1))
            .isEqualTo(82);
    }

    @Test
    @DisplayName("有监考数据时按 90/10 加权")
    void finalScoreWithProctoring() {
        assertThat(VoiceProctorScoreCalculator.finalScore(82, 90, true, 0.1))
            .isEqualTo(83);
    }
}
