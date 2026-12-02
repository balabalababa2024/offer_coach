package interview.guide.common.transcription;

/**
 * 音频转写抽象。默认 mock；配置 app.transcription.provider=whisper 时调用本地 Whisper 服务。
 */
public interface TranscriptionService {

    String transcribe(byte[] audio, String filename) throws Exception;
}
