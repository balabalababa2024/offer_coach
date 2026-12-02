package interview.guide.modules.voiceinterview.model;

/**
 * 摄像头监考事件类型。
 */
public enum ProctorEventType {
    /** 连续一段时间未检测到人脸 */
    NO_FACE,
    /** 画面中出现多张人脸 */
    MULTI_FACE,
    /** 画面过暗或镜头被遮挡 */
    CAMERA_COVERED,
    /** 定时抓拍（不参与扣分） */
    PERIODIC
}
