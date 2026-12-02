package interview.guide.modules.voiceinterview.controller;

import interview.guide.common.auth.SecurityUtils;
import interview.guide.common.result.Result;
import interview.guide.modules.voiceinterview.dto.WrongQuestionDTO;
import interview.guide.modules.voiceinterview.service.WrongQuestionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 错题清单接口。
 */
@RestController
@RequestMapping("/api/voice-interview/wrong-questions")
@RequiredArgsConstructor
@Tag(name = "错题清单", description = "自动聚合低分题 + 手动标记，支持按次数/日期排序")
public class WrongQuestionController {

    private final WrongQuestionService wrongQuestionService;

    @GetMapping
    public Result<List<WrongQuestionDTO>> list(
        @RequestParam(defaultValue = "count") String sort
    ) {
        return Result.success(
            wrongQuestionService.list(SecurityUtils.currentUserExternalId(), sort));
    }

    @PostMapping
    public Result<Void> mark(@RequestBody MarkWrongQuestionRequest request) {
        wrongQuestionService.mark(
            SecurityUtils.currentUserExternalId(),
            request.sessionId(),
            request.questionIndex(),
            request.question(),
            request.category()
        );
        return Result.success(null);
    }

    @DeleteMapping("/{sessionId}/{questionIndex}")
    public Result<Void> unmark(@PathVariable Long sessionId,
                               @PathVariable Integer questionIndex) {
        wrongQuestionService.unmark(
            SecurityUtils.currentUserExternalId(), sessionId, questionIndex);
        return Result.success(null);
    }

    public record MarkWrongQuestionRequest(
        Long sessionId,
        Integer questionIndex,
        String question,
        String category
    ) {}
}
