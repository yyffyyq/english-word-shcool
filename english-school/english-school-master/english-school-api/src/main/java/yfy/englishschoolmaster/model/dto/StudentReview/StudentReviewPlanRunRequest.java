package yfy.englishschoolmaster.model.dto.StudentReview;

import lombok.Data;

import java.time.LocalDate;

/**
 * 管理员手动触发生成复习计划请求：
 * 按昨天新学、复习答错、曲线到期的顺序生成当天复习清单
 *       生成当日复习明细写入 student_daily_review 表
 */
@Data
public class StudentReviewPlanRunRequest {

    /**
     * 复习日；为空默认今天
     */
    private LocalDate reviewDate;
}
