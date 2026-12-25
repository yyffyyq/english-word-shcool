package yfy.englishschoolmaster.model.dto.StudentStudy;

import lombok.Data;

/**
 * 今日新词学完请求：
 * 学生完成选择、拼写和例句后提交，进度保持 LEARNING 并安排次日复习。
 */
@Data
public class StudentWordCompleteRequest {

    /**
     * 单词ID
     */
    private Long wordId;
}
