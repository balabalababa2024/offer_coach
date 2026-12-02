package interview.guide.modules.resume.service;

import interview.guide.common.exception.BusinessException;
import interview.guide.common.exception.ErrorCode;
import interview.guide.infrastructure.file.FileStorageService;
import interview.guide.modules.resume.model.ResumeEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 简历删除服务
 * 处理简历删除的业务逻辑
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeDeleteService {
    
    private final ResumePersistenceService persistenceService;
    private final FileStorageService storageService;
    
    /**
     * 删除简历
     * 
     * @param userId 当前用户
     * @param id 简历ID
     * @throws interview.guide.common.exception.BusinessException 如果简历不存在
     */
    public void deleteResume(Long userId, Long id) {
        log.info("收到删除简历请求: userId={}, id={}", userId, id);
        
        // 获取简历信息（用于删除存储文件，归属校验在 persistenceService.findById 中完成）
        ResumeEntity resume = persistenceService.findById(userId, id)
            .orElseThrow(() -> new BusinessException(
                ErrorCode.RESUME_NOT_FOUND));
        
        // 1. 删除存储的文件（FileStorageService 已内置存在性检查）
        try {
            storageService.deleteResume(resume.getStorageKey());
        } catch (Exception e) {
            log.warn("删除存储文件失败，继续删除数据库记录: {}", e.getMessage());
        }
        
        // 2. 删除数据库记录（包括分析记录）
        persistenceService.deleteResume(userId, id);
        
        log.info("简历删除完成: userId={}, id={}", userId, id);
    }
}
