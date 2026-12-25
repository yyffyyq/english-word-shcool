package yfy.englishschoolmaster.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.spring.service.impl.ServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import yfy.englishschoolmaster.constant.RedisTypeConstant;
import yfy.englishschoolmaster.constant.UserConstant;
import yfy.englishschoolmaster.exception.ErrorCode;
import yfy.englishschoolmaster.exception.ThrowUtils;
import yfy.englishschoolmaster.mapper.ClassInfoMapper;
import yfy.englishschoolmaster.mapper.ClassStudentMapper;
import yfy.englishschoolmaster.mapper.StudentDailyReviewMapper;
import yfy.englishschoolmaster.model.dto.StudentReview.StudentReviewChoiceAnswerRequest;
import yfy.englishschoolmaster.model.dto.StudentReview.StudentReviewSpellAnswerRequest;
import yfy.englishschoolmaster.model.entity.AnswerRecord;
import yfy.englishschoolmaster.model.entity.ClassInfo;
import yfy.englishschoolmaster.model.entity.ClassStudent;
import yfy.englishschoolmaster.model.entity.ClassWordTask;
import yfy.englishschoolmaster.model.entity.StudentDailyReview;
import yfy.englishschoolmaster.model.entity.StudentWordProgress;
import yfy.englishschoolmaster.model.entity.Word;
import yfy.englishschoolmaster.model.entity.WordOption;
import yfy.englishschoolmaster.model.vo.StudentAnswerResultVO;
import yfy.englishschoolmaster.model.vo.StudentReviewCacheVO;
import yfy.englishschoolmaster.model.vo.StudentReviewPlanRunResultVO;
import yfy.englishschoolmaster.model.vo.StudentReviewWordVO;
import yfy.englishschoolmaster.model.vo.StudentStudyOptionVO;
import yfy.englishschoolmaster.model.vo.UserAccountVO;
import yfy.englishschoolmaster.service.AnswerRecordService;
import yfy.englishschoolmaster.service.ClassWordTaskService;
import yfy.englishschoolmaster.service.RedisService;
import yfy.englishschoolmaster.service.StudentReviewService;
import yfy.englishschoolmaster.service.StudentWordProgressService;
import yfy.englishschoolmaster.service.WordOptionService;
import yfy.englishschoolmaster.service.WordService;

import java.sql.Date;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 学生复习服务实现：
 * 待复习池按昨天新学、复习答错、学习时间从早到晚取出，数量不超过每日复习上限。
 *
 * @author <a href="https://github.com/yyffyyq">代码制造者yfy</a>
 */
@Service
public class StudentReviewServiceImpl extends ServiceImpl<StudentDailyReviewMapper, StudentDailyReview>
        implements StudentReviewService {

    private static final Logger log = LoggerFactory.getLogger(StudentReviewServiceImpl.class);

    private static final ZoneId ZONE_SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final Duration REVIEW_CACHE_TTL = Duration.ofHours(3);

    private static final String REASON_HIGH_WRONG = "HIGH_WRONG";
    private static final String REASON_DAY1 = "DAY1_FOLLOWUP";
    private static final String REASON_WRONG = "WRONG_RETRY";
    private static final String REASON_CURVE = "CURVE";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_DONE = "DONE";
    private static final String STATUS_LEARNING = "LEARNING";
    private static final String STATUS_MASTERED = "MASTERED";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_IN_CLASS = "IN_CLASS";
    private static final String ANSWER_TYPE_REVIEW = "REVIEW";
    private static final String QUESTION_CHOICE = "CHOICE";
    private static final String QUESTION_SPELL = "SPELL";
    private static final int DEFAULT_DAILY_NEW_COUNT = 10;
    private static final int REVIEW_LIMIT_FACTOR = 6;
    /** 连续答对 6 次后记为已掌握。前 5 次成功后的间隔是 2、4、7、15、30 天 */
    private static final int MASTERED_SUCCESS_COUNT = 6;
    private static final int[] EBBINGHAUS_AFTER_SUCCESS = {2, 4, 7, 15, 30};

    private final StudentWordProgressService studentWordProgressService;
    private final WordService wordService;
    private final WordOptionService wordOptionService;
    private final AnswerRecordService answerRecordService;
    private final RedisService redisService;
    private final ClassWordTaskService classWordTaskService;
    private final ClassInfoMapper classInfoMapper;
    private final ClassStudentMapper classStudentMapper;

    public StudentReviewServiceImpl(StudentWordProgressService studentWordProgressService,
                                    WordService wordService,
                                    WordOptionService wordOptionService,
                                    AnswerRecordService answerRecordService,
                                    RedisService redisService,
                                    ClassWordTaskService classWordTaskService,
                                    ClassInfoMapper classInfoMapper,
                                    ClassStudentMapper classStudentMapper) {
        this.studentWordProgressService = studentWordProgressService;
        this.wordService = wordService;
        this.wordOptionService = wordOptionService;
        this.answerRecordService = answerRecordService;
        this.redisService = redisService;
        this.classWordTaskService = classWordTaskService;
        this.classInfoMapper = classInfoMapper;
        this.classStudentMapper = classStudentMapper;
    }

    /**
     * 从待复习池生成当天清单。
     * 未选中的单词不写清单，也不改下次复习日期。
     */
    @Override
    public StudentReviewPlanRunResultVO generateReviewPlanForDate(LocalDate reviewDate) {
        ThrowUtils.throwIf(reviewDate == null, ErrorCode.PARAMS_ERROR, "复习日期不能为空");
        Date reviewSqlDate = Date.valueOf(reviewDate);
        LocalDate yesterday = reviewDate.minusDays(1);

        StudentReviewPlanRunResultVO result = new StudentReviewPlanRunResultVO();
        result.setReviewDate(reviewDate);
        result.setHighWrongCount(0);
        result.setDay1FollowupCount(0);
        result.setEbbinghausCount(0);
        result.setTotalUpsertCount(0);

        Map<String, StudentWordProgress> pool = new LinkedHashMap<>();
        collectDueProgress(pool, reviewSqlDate);
        collectYesterdayLearned(pool, yesterday);
        if (pool.isEmpty()) {
            log.info("复习计划生成完成, date={}, pool=0", reviewDate);
            return result;
        }

        Map<Long, List<StudentWordProgress>> byStudent = new HashMap<>();
        for (StudentWordProgress progress : pool.values()) {
            if (progress.getStudentId() == null || progress.getWordId() == null || progress.getClassId() == null) {
                continue;
            }
            byStudent.computeIfAbsent(progress.getStudentId(), key -> new ArrayList<>()).add(progress);
        }

        Map<Long, Integer> limitCache = new HashMap<>();
        Map<String, Boolean> inClassCache = new HashMap<>();
        int day1Count = 0;
        int wrongCount = 0;
        int curveCount = 0;
        int upsert = 0;
        LocalDateTime now = LocalDateTime.now();

        for (Map.Entry<Long, List<StudentWordProgress>> entry : byStudent.entrySet()) {
            Long studentId = entry.getKey();
            List<StudentWordProgress> studentPool = entry.getValue();
            studentPool.sort(reviewOrder(reviewDate));

            Map<Long, List<StudentWordProgress>> byClass = new LinkedHashMap<>();
            for (StudentWordProgress progress : studentPool) {
                byClass.computeIfAbsent(progress.getClassId(), key -> new ArrayList<>()).add(progress);
            }
            for (Map.Entry<Long, List<StudentWordProgress>> classEntry : byClass.entrySet()) {
                Long classId = classEntry.getKey();
                if (!isStudentInClass(studentId, classId, inClassCache)) {
                    continue;
                }
                int limit = resolveReviewLimit(classId, reviewDate, limitCache);
                if (limit <= 0) {
                    continue;
                }
                List<StudentWordProgress> selected = classEntry.getValue();
                if (selected.size() > limit) {
                    selected = selected.subList(0, limit);
                }
                int sortOrder = 1;
                for (StudentWordProgress progress : selected) {
                    String reason = resolveSchedule(progress, reviewDate);
                    if (REASON_DAY1.equals(reason)) {
                        day1Count++;
                    } else if (REASON_WRONG.equals(reason)) {
                        wrongCount++;
                    } else {
                        curveCount++;
                    }
                    if (upsertReviewItem(progress, reason, sortOrder, reviewSqlDate, now)) {
                        upsert++;
                    }
                    sortOrder++;
                }
            }
        }

        result.setDay1FollowupCount(day1Count);
        result.setHighWrongCount(wrongCount);
        result.setEbbinghausCount(curveCount);
        result.setTotalUpsertCount(upsert);
        log.info("复习计划生成完成, date={}, day1={}, wrongRetry={}, curve={}, upsert={}",
                reviewDate, day1Count, wrongCount, curveCount, upsert);
        return result;
    }

    /** 实现管理员手动触发生成 */
    @Override
    public StudentReviewPlanRunResultVO runPlanByAdmin(LocalDate reviewDate, UserAccountVO loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR, "未登录");
        ThrowUtils.throwIf(!UserConstant.ADMIN_ROLE.equalsIgnoreCase(loginUser.getRole()),
                ErrorCode.NO_AUTH_ERROR, "仅管理员可手动生成复习计划");
        LocalDate date = reviewDate == null ? LocalDate.now(ZONE_SHANGHAI) : reviewDate;
        return generateReviewPlanForDate(date);
    }

    /** 实现今日复习缓存重建 */
    @Override
    public StudentReviewCacheVO refreshReviewCache(Long studentId) {
        ThrowUtils.throwIf(studentId == null || studentId <= 0, ErrorCode.PARAMS_ERROR, "学生ID不合法");
        StudentReviewCacheVO cache = buildReviewFromDb(studentId);
        redisService.write(cache, REVIEW_CACHE_TTL, RedisTypeConstant.STUDENT_REVIEW_LIST, String.valueOf(studentId));
        return cache;
    }

    /** 实现今日复习获取：Redis 优先，未命中回源 DB */
    @Override
    public StudentReviewCacheVO getTodayReview(UserAccountVO loginUser) {
        checkStudent(loginUser);
        Long studentId = loginUser.getId();
        StudentReviewCacheVO cache = redisService.read(
                String.valueOf(studentId),
                RedisTypeConstant.STUDENT_REVIEW_LIST,
                StudentReviewCacheVO.class
        );
        if (cache != null) {
            return cache;
        }
        return refreshReviewCache(studentId);
    }

    /** 实现复习四选一判题 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public StudentAnswerResultVO answerChoice(StudentReviewChoiceAnswerRequest request, UserAccountVO loginUser) {
        checkStudent(loginUser);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "作答请求为空");
        ThrowUtils.throwIf(request.getWordId() == null || request.getWordId() <= 0, ErrorCode.PARAMS_ERROR, "单词ID不合法");
        ThrowUtils.throwIf(request.getOptionId() == null || request.getOptionId() <= 0, ErrorCode.PARAMS_ERROR, "选项ID不合法");

        StudentDailyReview review = requirePendingReview(loginUser.getId(), request.getWordId());
        WordOption option = wordOptionService.getById(request.getOptionId());
        ThrowUtils.throwIf(option == null, ErrorCode.NOT_FOUND_ERROR, "选项不存在");
        ThrowUtils.throwIf(!Objects.equals(option.getWordId(), request.getWordId()),
                ErrorCode.PARAMS_ERROR, "选项不属于该单词");

        Word word = wordService.getById(request.getWordId());
        ThrowUtils.throwIf(word == null, ErrorCode.NOT_FOUND_ERROR, "单词不存在");

        boolean correct = option.getIsCorrect() != null && option.getIsCorrect() == 1;
        String correctAnswer = word.getCorrectMeaning();

        saveAnswerRecord(loginUser.getId(), review.getClassId(), request.getWordId(),
                QUESTION_CHOICE, option.getOptionText(), correctAnswer, correct);

        String status = applyReviewResult(loginUser.getId(), review, correct);
        refreshReviewCache(loginUser.getId());
        return buildAnswerResult(request.getWordId(), correct, correctAnswer, status);
    }

    /** 实现复习拼写判题 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public StudentAnswerResultVO answerSpell(StudentReviewSpellAnswerRequest request, UserAccountVO loginUser) {
        checkStudent(loginUser);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "作答请求为空");
        ThrowUtils.throwIf(request.getWordId() == null || request.getWordId() <= 0, ErrorCode.PARAMS_ERROR, "单词ID不合法");
        ThrowUtils.throwIf(StrUtil.isBlank(request.getSpelledText()), ErrorCode.PARAMS_ERROR, "拼写内容不能为空");

        StudentDailyReview review = requirePendingReview(loginUser.getId(), request.getWordId());
        Word word = wordService.getById(request.getWordId());
        ThrowUtils.throwIf(word == null, ErrorCode.NOT_FOUND_ERROR, "单词不存在");

        String spelled = request.getSpelledText().trim();
        String correctAnswer = StrUtil.blankToDefault(word.getWordText(), "").trim();
        boolean correct = correctAnswer.equalsIgnoreCase(spelled);

        saveAnswerRecord(loginUser.getId(), review.getClassId(), request.getWordId(),
                QUESTION_SPELL, spelled, correctAnswer, correct);

        String status = applyReviewResult(loginUser.getId(), review, correct);
        refreshReviewCache(loginUser.getId());
        return buildAnswerResult(request.getWordId(), correct, correctAnswer, status);
    }

    /** 幂等写入复习项。已完成的不改回待复习；未完成的更新原因和顺序 */
    private boolean upsertReviewItem(StudentWordProgress progress, String reason, int sortOrder,
                                     Date reviewSqlDate, LocalDateTime now) {
        StudentDailyReview exist = this.getOne(QueryWrapper.create()
                .eq(StudentDailyReview::getStudentId, progress.getStudentId())
                .eq(StudentDailyReview::getWordId, progress.getWordId())
                .eq(StudentDailyReview::getReviewDate, reviewSqlDate));
        if (exist != null) {
            if (STATUS_DONE.equalsIgnoreCase(exist.getStatus())) {
                return false;
            }
            boolean changed = false;
            if (reasonPriority(reason) >= reasonPriority(exist.getReason())
                    && !Objects.equals(exist.getReason(), reason)) {
                exist.setReason(reason);
                changed = true;
            }
            if (!Objects.equals(exist.getSortOrder(), sortOrder)) {
                exist.setSortOrder(sortOrder);
                changed = true;
            }
            if (!changed) {
                return false;
            }
            exist.setUpdatedAt(now);
            return this.updateById(exist);
        }
        StudentDailyReview item = StudentDailyReview.builder()
                .studentId(progress.getStudentId())
                .classId(progress.getClassId())
                .wordId(progress.getWordId())
                .reviewDate(reviewSqlDate)
                .reason(reason)
                .sortOrder(sortOrder)
                .status(STATUS_PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();
        return this.save(item);
    }

    /** 到期且未掌握的进度进入待复习池 */
    private void collectDueProgress(Map<String, StudentWordProgress> pool, Date reviewSqlDate) {
        List<StudentWordProgress> dueList = studentWordProgressService.list(QueryWrapper.create()
                .eq(StudentWordProgress::getStatus, STATUS_LEARNING)
                .isNotNull(StudentWordProgress::getNextReviewDate)
                .le(StudentWordProgress::getNextReviewDate, reviewSqlDate));
        putPool(pool, dueList);
    }

    /** 昨天第一次学过、还没掌握的单词，即使下次复习日期为空也进入池子 */
    private void collectYesterdayLearned(Map<String, StudentWordProgress> pool, LocalDate yesterday) {
        List<StudentWordProgress> day1Progress = studentWordProgressService.list(QueryWrapper.create()
                .eq(StudentWordProgress::getStatus, STATUS_LEARNING)
                .ge(StudentWordProgress::getCreatedAt, yesterday.atStartOfDay())
                .lt(StudentWordProgress::getCreatedAt, yesterday.plusDays(1).atStartOfDay()));
        putPool(pool, day1Progress);
    }

    private void putPool(Map<String, StudentWordProgress> pool, List<StudentWordProgress> progressList) {
        if (CollUtil.isEmpty(progressList)) {
            return;
        }
        for (StudentWordProgress progress : progressList) {
            if (progress.getStudentId() == null || progress.getWordId() == null) {
                continue;
            }
            pool.putIfAbsent(buildKey(progress.getStudentId(), progress.getWordId()), progress);
        }
    }

    private Comparator<StudentWordProgress> reviewOrder(LocalDate reviewDate) {
        return Comparator
                .comparingInt((StudentWordProgress progress) -> scheduleRank(resolveSchedule(progress, reviewDate)))
                .thenComparing(progress -> progress.getCreatedAt() == null ? LocalDateTime.MAX : progress.getCreatedAt())
                .thenComparing(progress -> progress.getId() == null ? Long.MAX_VALUE : progress.getId());
    }

    /**
     * 有明确复习原因时按原因分档。
     * 旧数据没有原因时：昨天新建的算新学，间隔已重置的算答错重来，其余算曲线到期。
     */
    private String resolveSchedule(StudentWordProgress progress, LocalDate reviewDate) {
        String schedule = StrUtil.blankToDefault(progress.getReviewSchedule(), "").trim().toUpperCase();
        if (REASON_DAY1.equals(schedule) || REASON_WRONG.equals(schedule) || REASON_CURVE.equals(schedule)) {
            return schedule;
        }
        if (REASON_HIGH_WRONG.equals(schedule)) {
            return REASON_WRONG;
        }
        LocalDate createdDate = progress.getCreatedAt() == null ? null : progress.getCreatedAt().toLocalDate();
        if (createdDate != null && createdDate.equals(reviewDate.minusDays(1))) {
            return REASON_DAY1;
        }
        boolean reset = (progress.getReviewCount() == null || progress.getReviewCount() == 0)
                && (progress.getIntervalDays() == null || progress.getIntervalDays() <= 1);
        if (reset) {
            return REASON_WRONG;
        }
        return REASON_CURVE;
    }

    private int scheduleRank(String reason) {
        if (REASON_DAY1.equals(reason)) {
            return 0;
        }
        if (REASON_WRONG.equals(reason)) {
            return 1;
        }
        return 2;
    }

    /** 班级停用或当天没有生效任务时返回 0，不生成复习清单 */
    private int resolveReviewLimit(Long classId, LocalDate reviewDate, Map<Long, Integer> cache) {
        if (classId == null) {
            return 0;
        }
        Integer cached = cache.get(classId);
        if (cached != null) {
            return cached;
        }
        int limit = 0;
        ClassInfo classInfo = classInfoMapper.selectOneById(classId);
        if (classInfo != null && STATUS_ACTIVE.equalsIgnoreCase(classInfo.getStatus())) {
            List<ClassWordTask> tasks = classWordTaskService.list(QueryWrapper.create()
                    .eq(ClassWordTask::getClassId, classId)
                    .eq(ClassWordTask::getStatus, STATUS_ACTIVE));
            if (CollUtil.isNotEmpty(tasks)) {
                for (ClassWordTask task : tasks) {
                    if (!isTaskEffectiveOn(task, reviewDate)) {
                        continue;
                    }
                    limit = Math.max(limit, reviewLimitOf(task));
                }
            }
        }
        cache.put(classId, limit);
        return limit;
    }

    private int reviewLimitOf(ClassWordTask task) {
        int dailyNewCount = task.getDailyNewCount() == null || task.getDailyNewCount() <= 0
                ? DEFAULT_DAILY_NEW_COUNT : task.getDailyNewCount();
        int limit = task.getDailyReviewLimit() == null || task.getDailyReviewLimit() <= 0
                ? dailyNewCount * REVIEW_LIMIT_FACTOR : task.getDailyReviewLimit();
        return Math.max(limit, dailyNewCount);
    }

    private boolean isTaskEffectiveOn(ClassWordTask task, LocalDate reviewDate) {
        if (task.getStartDate() != null && task.getStartDate().toLocalDate().isAfter(reviewDate)) {
            return false;
        }
        return task.getEndDate() == null || !task.getEndDate().toLocalDate().isBefore(reviewDate);
    }

    private boolean isStudentInClass(Long studentId, Long classId, Map<String, Boolean> cache) {
        String key = studentId + "_" + classId;
        Boolean cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        ClassStudent relation = classStudentMapper.selectOneByQuery(QueryWrapper.create()
                .eq(ClassStudent::getStudentId, studentId)
                .eq(ClassStudent::getClassId, classId)
                .eq(ClassStudent::getStatus, STATUS_IN_CLASS));
        boolean inClass = relation != null;
        cache.put(key, inClass);
        return inClass;
    }

    /** 从 DB 组装今日 PENDING 状态的复习词表 */
    private StudentReviewCacheVO buildReviewFromDb(Long studentId) {
        StudentReviewCacheVO cache = new StudentReviewCacheVO();
        cache.setStudentId(studentId);
        cache.setWordCount(0);
        cache.setWords(new ArrayList<>());

        LocalDate today = LocalDate.now(ZONE_SHANGHAI);
        Date todaySql = Date.valueOf(today);
        List<StudentDailyReview> reviews = this.list(QueryWrapper.create()
                .eq(StudentDailyReview::getStudentId, studentId)
                .eq(StudentDailyReview::getReviewDate, todaySql)
                .eq(StudentDailyReview::getStatus, STATUS_PENDING)
                .orderBy(StudentDailyReview::getSortOrder, true)
                .orderBy(StudentDailyReview::getId, true));
        if (CollUtil.isEmpty(reviews)) {
            return cache;
        }

        cache.setClassId(reviews.get(0).getClassId());
        List<Long> wordIds = new ArrayList<>();
        for (StudentDailyReview review : reviews) {
            if (review.getWordId() != null && !wordIds.contains(review.getWordId())) {
                wordIds.add(review.getWordId());
            }
        }
        Map<Long, String> reasonMap = new HashMap<>();
        for (StudentDailyReview review : reviews) {
            reasonMap.put(review.getWordId(), review.getReason());
        }

        List<Word> words = wordService.listByIds(wordIds);
        Map<Long, Word> wordMap = new HashMap<>();
        for (Word word : words) {
            wordMap.put(word.getId(), word);
        }

        List<StudentWordProgress> progressList = studentWordProgressService.list(QueryWrapper.create()
                .eq(StudentWordProgress::getStudentId, studentId)
                .in(StudentWordProgress::getWordId, wordIds));
        Map<Long, StudentWordProgress> progressMap = new HashMap<>();
        for (StudentWordProgress progress : progressList) {
            progressMap.put(progress.getWordId(), progress);
        }

        List<StudentReviewWordVO> wordVOs = new ArrayList<>();
        for (Long wordId : wordIds) {
            Word word = wordMap.get(wordId);
            if (word == null) {
                continue;
            }
            StudentReviewWordVO vo = new StudentReviewWordVO();
            vo.setWordId(word.getId());
            vo.setWordText(word.getWordText());
            vo.setPhonetic(word.getPhonetic());
            vo.setCorrectMeaning(word.getCorrectMeaning());
            vo.setExampleSentence(word.getExampleSentence());
            vo.setExampleTranslation(word.getExampleTranslation());
            vo.setReason(reasonMap.get(wordId));
            StudentWordProgress progress = progressMap.get(wordId);
            vo.setProgressStatus(progress == null ? STATUS_LEARNING : progress.getStatus());

            List<WordOption> options = wordOptionService.listByWordId(wordId);
            List<StudentStudyOptionVO> optionVOs = new ArrayList<>();
            if (CollUtil.isNotEmpty(options)) {
                for (WordOption option : options) {
                    StudentStudyOptionVO optionVO = new StudentStudyOptionVO();
                    optionVO.setId(option.getId());
                    optionVO.setOptionText(option.getOptionText());
                    optionVO.setSortOrder(option.getSortOrder());
                    optionVOs.add(optionVO);
                }
                Collections.shuffle(optionVOs);
            }
            vo.setOptions(optionVOs);
            wordVOs.add(vo);
        }
        cache.setWords(wordVOs);
        cache.setWordCount(wordVOs.size());
        return cache;
    }

    private StudentDailyReview requirePendingReview(Long studentId, Long wordId) {
        LocalDate today = LocalDate.now(ZONE_SHANGHAI);
        StudentDailyReview review = this.getOne(QueryWrapper.create()
                .eq(StudentDailyReview::getStudentId, studentId)
                .eq(StudentDailyReview::getWordId, wordId)
                .eq(StudentDailyReview::getReviewDate, Date.valueOf(today))
                .eq(StudentDailyReview::getStatus, STATUS_PENDING));
        ThrowUtils.throwIf(review == null, ErrorCode.OPERATION_ERROR, "该单词不在今日待复习列表中");
        return review;
    }

    /**
     * 当天这条复习记为已完成。
     * 答对按 2、4、7、15、30 天推进，第 6 次答对记为已掌握；答错则明天按答错重来。
     */
    private String applyReviewResult(Long studentId, StudentDailyReview review, boolean correct) {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now(ZONE_SHANGHAI);

        review.setStatus(STATUS_DONE);
        review.setUpdatedAt(now);
        this.updateById(review);

        StudentWordProgress progress = studentWordProgressService.getOne(QueryWrapper.create()
                .eq(StudentWordProgress::getStudentId, studentId)
                .eq(StudentWordProgress::getWordId, review.getWordId()));
        ThrowUtils.throwIf(progress == null, ErrorCode.NOT_FOUND_ERROR, "学习进度不存在");

        progress.setLastStudiedAt(now);
        progress.setUpdatedAt(now);

        if (correct) {
            progress.setCorrectCount((progress.getCorrectCount() == null ? 0 : progress.getCorrectCount()) + 1);
            int nextCount = (progress.getReviewCount() == null ? 0 : progress.getReviewCount()) + 1;
            progress.setReviewCount(nextCount);
            if (nextCount >= MASTERED_SUCCESS_COUNT) {
                markMastered(progress, now);
                return STATUS_MASTERED;
            }
            int interval = EBBINGHAUS_AFTER_SUCCESS[nextCount - 1];
            progress.setStatus(STATUS_LEARNING);
            progress.setIntervalDays(interval);
            progress.setNextReviewDate(Date.valueOf(today.plusDays(interval)));
            progress.setReviewSchedule(REASON_CURVE);
        } else {
            progress.setWrongCount((progress.getWrongCount() == null ? 0 : progress.getWrongCount()) + 1);
            progress.setIsWrongWord(1);
            progress.setStatus(STATUS_LEARNING);
            progress.setReviewCount(0);
            progress.setIntervalDays(1);
            progress.setNextReviewDate(Date.valueOf(today.plusDays(1)));
            progress.setReviewSchedule(REASON_WRONG);
        }
        boolean updated = studentWordProgressService.updateById(progress);
        ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "更新复习进度失败");
        return progress.getStatus();
    }

    /** 掌握后清掉下次复习日期，避免继续留在待复习池 */
    private void markMastered(StudentWordProgress progress, LocalDateTime now) {
        boolean updated = studentWordProgressService.updateChain()
                .set(StudentWordProgress::getStatus, STATUS_MASTERED)
                .set(StudentWordProgress::getReviewCount, progress.getReviewCount())
                .set(StudentWordProgress::getCorrectCount, progress.getCorrectCount())
                .set(StudentWordProgress::getWrongCount, progress.getWrongCount())
                .set(StudentWordProgress::getIntervalDays, 0)
                .set(StudentWordProgress::getLastStudiedAt, now)
                .set(StudentWordProgress::getUpdatedAt, now)
                .setRaw(StudentWordProgress::getNextReviewDate, "NULL")
                .setRaw(StudentWordProgress::getReviewSchedule, "NULL")
                .eq(StudentWordProgress::getId, progress.getId())
                .update();
        ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "更新复习进度失败");
    }

    private void saveAnswerRecord(Long studentId, Long classId, Long wordId,
                                  String questionType, String selected, String correctAnswer, boolean correct) {
        AnswerRecord record = AnswerRecord.builder()
                .studentId(studentId)
                .classId(classId)
                .wordId(wordId)
                .answerType(ANSWER_TYPE_REVIEW)
                .questionType(questionType)
                .selectedAnswer(selected)
                .correctAnswer(correctAnswer)
                .isCorrect(correct ? 1 : 0)
                .answeredAt(LocalDateTime.now())
                .build();
        boolean saved = answerRecordService.save(record);
        ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "保存答题记录失败");
    }

    private StudentAnswerResultVO buildAnswerResult(Long wordId, boolean correct, String correctAnswer, String status) {
        StudentAnswerResultVO result = new StudentAnswerResultVO();
        result.setWordId(wordId);
        result.setCorrect(correct);
        result.setCorrectAnswer(correctAnswer);
        result.setProgressStatus(status);
        return result;
    }

    /** 复习原因优先级：昨天新学 > 答错重来 > 曲线到期 */
    private int reasonPriority(String reason) {
        if (REASON_DAY1.equals(reason)) {
            return 3;
        }
        if (REASON_WRONG.equals(reason) || REASON_HIGH_WRONG.equals(reason)) {
            return 2;
        }
        if (REASON_CURVE.equals(reason)) {
            return 1;
        }
        return 0;
    }

    private String buildKey(Long studentId, Long wordId) {
        return studentId + "_" + wordId;
    }

    private void checkStudent(UserAccountVO loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR, "未登录");
        ThrowUtils.throwIf(!UserConstant.STUDENT_ROLE.equalsIgnoreCase(loginUser.getRole()),
                ErrorCode.NO_AUTH_ERROR, "仅学生可访问复习接口");
    }

}
