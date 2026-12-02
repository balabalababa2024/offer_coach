package interview.guide.modules.resume;

import interview.guide.common.annotation.RateLimit;
import interview.guide.common.auth.SecurityUtils;
import interview.guide.common.result.Result;
import interview.guide.modules.resume.model.ResumeDetailDTO;
import interview.guide.modules.resume.model.ResumeListItemDTO;
import interview.guide.modules.resume.service.ResumeDeleteService;
import interview.guide.modules.resume.service.ResumeHistoryService;
import interview.guide.modules.resume.service.ResumeRewriteService;
import interview.guide.modules.resume.service.ResumeUploadService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 简历控制器
 * Resume Controller for upload and analysis
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "简历管理", description = "简历上传、分析、导出与删除")
public class ResumeController {

    private final ResumeUploadService uploadService;
    private final ResumeDeleteService deleteService;
    private final ResumeHistoryService historyService;
    private final ResumeRewriteService rewriteService;

    /**
     * 上传简历并获取分析结果
     *
     * @param file 简历文件（支持PDF、DOCX、DOC、TXT、MD等）
     * @return 简历分析结果，包含评分和建议
     */
    @PostMapping(value = "/api/resumes/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RateLimit(dimension = RateLimit.Dimension.GLOBAL, count = 5)
    @RateLimit(dimension = RateLimit.Dimension.IP, count = 5)
    public Result<Map<String, Object>> uploadAndAnalyze(@RequestParam("file") MultipartFile file) {
        Long userId = SecurityUtils.currentUserId();
        Map<String, Object> result = uploadService.uploadAndAnalyze(userId, file);
        boolean isDuplicate = (Boolean) result.get("duplicate");
        if (isDuplicate) {
            return Result.success("检测到相同简历，已返回历史分析结果", result);
        }
        return Result.success(result);
    }

    /**
     * 获取所有简历列表
     */
    @GetMapping("/api/resumes")
    public Result<List<ResumeListItemDTO>> getAllResumes() {
        Long userId = SecurityUtils.currentUserId();
        List<ResumeListItemDTO> resumes = historyService.getAllResumes(userId);
        return Result.success(resumes);
    }

    /**
     * 获取简历详情（包含分析历史）
     */
    @GetMapping("/api/resumes/{id}/detail")
    public Result<ResumeDetailDTO> getResumeDetail(@PathVariable Long id) {
        Long userId = SecurityUtils.currentUserId();
        ResumeDetailDTO detail = historyService.getResumeDetail(userId, id);
        return Result.success(detail);
    }

    /**
     * 导出简历分析报告为PDF
     */
    @GetMapping("/api/resumes/{id}/export")
    public ResponseEntity<byte[]> exportAnalysisPdf(@PathVariable Long id) {
        try {
            Long userId = SecurityUtils.currentUserId();
            var result = historyService.exportAnalysisPdf(userId, id);
            String filename = URLEncoder.encode(result.filename(), StandardCharsets.UTF_8);

            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                .contentType(MediaType.APPLICATION_PDF)
                .body(result.pdfBytes());
        } catch (Exception e) {
            log.error("导出PDF失败: resumeId={}", id, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 删除简历
     *
     * @param id 简历ID
     * @return 删除结果
     */
    @DeleteMapping("/api/resumes/{id}")
    public Result<Void> deleteResume(@PathVariable Long id) {
        Long userId = SecurityUtils.currentUserId();
        deleteService.deleteResume(userId, id);
        return Result.success(null);
    }

    /**
     * 重新分析简历（手动重试）
     * 用于分析失败后的重试
     *
     * @param id 简历ID
     * @return 结果
     */
    @PostMapping("/api/resumes/{id}/reanalyze")
    @RateLimit(dimension = RateLimit.Dimension.GLOBAL, count = 2)
    @RateLimit(dimension = RateLimit.Dimension.IP, count = 2)
    public Result<Void> reanalyze(@PathVariable Long id) {
        Long userId = SecurityUtils.currentUserId();
        uploadService.reanalyze(userId, id);
        return Result.success(null);
    }

    /**
     * 健康检查接口
     */
    @GetMapping("/api/resumes/health")
    public Result<Map<String, String>> health() {
        return Result.success(Map.of(
            "status", "UP",
            "service", "AI Interview Platform - Resume Service"
        ));
    }

    /**
     * 获取简历改写支持的模式列表
     */
    @GetMapping("/api/resumes/rewrite-modes")
    public Result<Map<String, String>> getRewriteModes() {
        return Result.success(rewriteService.getAvailableModes());
    }

    /**
     * 简历改写（直接传简历文本）
     */
    @PostMapping("/api/resumes/rewrite")
    @RateLimit(dimension = RateLimit.Dimension.GLOBAL, count = 5)
    @RateLimit(dimension = RateLimit.Dimension.IP, count = 5)
    public Result<ResumeRewriteService.ResumeRewriteResponse> rewrite(
            @RequestBody ResumeRewriteService.RewriteRequest request) {
        ResumeRewriteService.ResumeRewriteResponse response = rewriteService.rewrite(request);
        return Result.success(response);
    }

    /**
     * 简历改写（基于已上传的简历 ID）
     */
    @PostMapping("/api/resumes/{id}/rewrite")
    @RateLimit(dimension = RateLimit.Dimension.GLOBAL, count = 5)
    @RateLimit(dimension = RateLimit.Dimension.IP, count = 5)
    public Result<ResumeRewriteService.ResumeRewriteResponse> rewriteExisting(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> params) {
        Long userId = SecurityUtils.currentUserId();
        ResumeDetailDTO detail = historyService.getResumeDetail(userId, id);
        String resumeText = detail.resumeText();

        String mode = params != null && params.get("mode") != null ? params.get("mode").toString() : null;
        String jdText = params != null && params.get("jdText") != null ? params.get("jdText").toString() : null;

        ResumeRewriteService.RewriteRequest request = new ResumeRewriteService.RewriteRequest(
            resumeText, mode, jdText, null
        );
        ResumeRewriteService.ResumeRewriteResponse response = rewriteService.rewrite(request);
        return Result.success(response);
    }

}
