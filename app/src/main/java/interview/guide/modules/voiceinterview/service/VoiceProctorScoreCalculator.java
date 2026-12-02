package interview.guide.modules.voiceinterview.service;

/**
 * 行为分计算规则（纯函数，便于单测）。
 */
public final class VoiceProctorScoreCalculator {

    private VoiceProctorScoreCalculator() {
    }

    public static int behaviorScore(long absenceCount, long coveredCount,
                                    int penaltyPerAbsence, int maxAbsencePenalty,
                                    int coveredPenalty) {
        long absencePenalty = Math.min(
            Math.max(0, maxAbsencePenalty),
            Math.max(0, absenceCount) * Math.max(0, penaltyPerAbsence)
        );
        long coveredPenaltyTotal = Math.max(0, coveredCount) * Math.max(0, coveredPenalty);
        long score = 100 - absencePenalty - coveredPenaltyTotal;
        return (int) Math.max(0, Math.min(100, score));
    }

    public static int finalScore(int technicalScore, int behaviorScore,
                                 boolean proctoringApplied, double behaviorWeight) {
        if (!proctoringApplied) {
            return technicalScore;
        }
        double weight = Math.max(0, Math.min(1, behaviorWeight));
        return (int) Math.round(technicalScore * (1 - weight) + behaviorScore * weight);
    }
}
