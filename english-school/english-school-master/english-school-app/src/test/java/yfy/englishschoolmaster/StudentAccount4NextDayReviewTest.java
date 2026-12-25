package yfy.englishschoolmaster;

import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import yfy.englishschoolmaster.constant.UserConstant;
import yfy.englishschoolmaster.model.entity.StudentDailyReview;
import yfy.englishschoolmaster.model.entity.StudentWordProgress;
import yfy.englishschoolmaster.model.entity.UserAccount;
import yfy.englishschoolmaster.model.vo.StudentReviewPlanRunResultVO;
import yfy.englishschoolmaster.service.StudentReviewService;
import yfy.englishschoolmaster.service.StudentWordProgressService;
import yfy.englishschoolmaster.service.UserAccountService;

import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * 验证学生 4 今天学完、状态为 LEARNING 的单词，第二天会进入复习计划。
 * <p>
 * 预期：
 * 1）next_review_date 为明天、status 为 LEARNING 的词进入 student_daily_review；
 * 2）复习项为 PENDING，原因为 DAY1_FOLLOWUP；
 * 3）生成后进度仍是 LEARNING；
 * 4）当天被标成 MASTERED、复习次数还是 0 的词不会进入计划。
 */
@SpringBootTest
@ActiveProfiles("dev")
class StudentAccount4NextDayReviewTest {

    private static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final Long STUDENT_ID = 4L;

    @Resource
    private UserAccountService userAccountService;

    @Resource
    private StudentWordProgressService studentWordProgressService;

    @Resource
    private StudentReviewService studentReviewService;

    @BeforeEach
    void setUp() {
        UserAccount account = userAccountService.getById(STUDENT_ID);
        Assertions.assertNotNull(account, "需要存在测试学生账号 id=4");
        Assertions.assertEquals(UserConstant.STUDENT_ROLE, account.getRole(), "账号 4 需要是学生角色");
    }

    @Test
    void testLearningWordsEnterReviewNextDay() {
        LocalDate tomorrow = LocalDate.now(ZONE_SHANGHAI).plusDays(1);
        Date tomorrowSql = Date.valueOf(tomorrow);

        List<StudentWordProgress> learningDue = studentWordProgressService.list(QueryWrapper.create()
                .eq(StudentWordProgress::getStudentId, STUDENT_ID)
                .eq(StudentWordProgress::getStatus, "LEARNING")
                .eq(StudentWordProgress::getNextReviewDate, tomorrowSql));
        Assertions.assertFalse(learningDue.isEmpty(), "学生 4 明天应至少有一个 LEARNING 待复习词");

        List<StudentWordProgress> prematureMastered = studentWordProgressService.list(QueryWrapper.create()
                .eq(StudentWordProgress::getStudentId, STUDENT_ID)
                .eq(StudentWordProgress::getStatus, "MASTERED")
                .eq(StudentWordProgress::getNextReviewDate, tomorrowSql)
                .eq(StudentWordProgress::getReviewCount, 0));

        studentReviewService.remove(QueryWrapper.create()
                .eq(StudentDailyReview::getStudentId, STUDENT_ID)
                .eq(StudentDailyReview::getReviewDate, tomorrowSql));

        StudentReviewPlanRunResultVO planResult = studentReviewService.generateReviewPlanForDate(tomorrow);
        Assertions.assertNotNull(planResult);
        Assertions.assertTrue(planResult.getDay1FollowupCount() >= learningDue.size(),
                "次日必复数量应覆盖全部 LEARNING 到期词，实际=" + planResult.getDay1FollowupCount());

        for (StudentWordProgress progress : learningDue) {
            Long wordId = progress.getWordId();
            StudentDailyReview review = studentReviewService.getOne(QueryWrapper.create()
                    .eq(StudentDailyReview::getStudentId, STUDENT_ID)
                    .eq(StudentDailyReview::getWordId, wordId)
                    .eq(StudentDailyReview::getReviewDate, tomorrowSql));
            StudentWordProgress afterPlan = loadProgress(wordId);

            System.out.println("次日复习: wordId=" + wordId
                    + ", review=" + (review == null ? "未进入" : review.getStatus() + "/" + review.getReason())
                    + ", status=" + afterPlan.getStatus()
                    + ", nextReviewDate=" + afterPlan.getNextReviewDate());

            Assertions.assertNotNull(review, "单词 " + wordId + " 第二天应进入复习");
            Assertions.assertEquals("PENDING", review.getStatus());
            Assertions.assertEquals("DAY1_FOLLOWUP", review.getReason());
            Assertions.assertEquals("LEARNING", afterPlan.getStatus());
        }

        for (StudentWordProgress progress : prematureMastered) {
            StudentDailyReview review = studentReviewService.getOne(QueryWrapper.create()
                    .eq(StudentDailyReview::getStudentId, STUDENT_ID)
                    .eq(StudentDailyReview::getWordId, progress.getWordId())
                    .eq(StudentDailyReview::getReviewDate, tomorrowSql));
            System.out.println("误标 MASTERED 未进入复习: wordId=" + progress.getWordId()
                    + ", review=" + (review == null ? "未进入" : review.getStatus() + "/" + review.getReason()));
            Assertions.assertNull(review,
                    "单词 " + progress.getWordId() + " 仍是 MASTERED 且复习次数为 0，当前复习任务会跳过它");
        }

        System.out.println("预期：LEARNING 词在 " + tomorrow + " 进入 PENDING/DAY1_FOLLOWUP；"
                + "实际 learningCount=" + learningDue.size()
                + ", day1FollowupCount=" + planResult.getDay1FollowupCount()
                + ", upsert=" + planResult.getTotalUpsertCount());
    }

    private StudentWordProgress loadProgress(Long wordId) {
        StudentWordProgress progress = studentWordProgressService.getOne(QueryWrapper.create()
                .eq(StudentWordProgress::getStudentId, STUDENT_ID)
                .eq(StudentWordProgress::getWordId, wordId));
        Assertions.assertNotNull(progress, "学生 4 缺少单词进度: " + wordId);
        return progress;
    }
}
