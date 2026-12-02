package interview.guide.modules.voiceinterview.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 语音面试摄像头/行为分相关配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.proctoring")
public class VoiceProctoringProperties {

    /** 是否启用摄像头抓拍与行为分 */
    private boolean enabled = true;

    /** 连续多少秒未检测到人脸判定为离开画面 */
    private int absenceSeconds = 3;

    /** 两次离开事件之间的冷却时间（秒） */
    private int cooldownSeconds = 10;

    /** 定时抓拍间隔（秒） */
    private int snapshotIntervalSeconds = 10;

    /** 抓拍文件保留天数 */
    private int retentionDays = 7;

    /** 每次离开画面扣分 */
    private int penaltyPerAbsence = 5;

    /** 离开画面最多扣分 */
    private int maxAbsencePenalty = 20;

    /** 遮挡镜头扣分 */
    private int cameraCoveredPenalty = 10;

    /** 行为分在综合分中的权重（0-1） */
    private double behaviorWeight = 0.1;
}
