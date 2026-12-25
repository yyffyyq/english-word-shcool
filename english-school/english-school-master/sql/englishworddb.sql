-- englishworddb 建库脚本
-- 按当前代码使用的表结构整理，供空库初始化。
-- 已有库执行时，CREATE TABLE IF NOT EXISTS 不会改已存在的表。

CREATE DATABASE IF NOT EXISTS englishworddb
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE englishworddb;

-- 用户与教师审批
CREATE TABLE IF NOT EXISTS user_account (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID，系统内部唯一标识',
  openid VARCHAR(64) NULL COMMENT '微信小程序 openid，教师和学生微信登录使用',
  username VARCHAR(50) NULL COMMENT '管理员账号登录名，普通小程序用户可为空',
  password_hash VARCHAR(255) NULL COMMENT '管理员密码加密值，小程序用户可为空',
  role VARCHAR(20) NOT NULL COMMENT '用户角色：ADMIN 管理员，TEACHER 教师，STUDENT 学生',
  real_name VARCHAR(50) NOT NULL COMMENT '真实姓名，用于教师、学生资料展示',
  school_name VARCHAR(100) NULL COMMENT '所属学校名称',
  student_no VARCHAR(50) NULL COMMENT '学生学号，学生可选填写',
  avatar_url VARCHAR(500) NULL COMMENT '微信头像地址或用户头像地址',
  status VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT '账号状态：NORMAL 正常，DISABLED 禁用',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_user_openid (openid),
  UNIQUE KEY uk_user_username (username),
  KEY idx_user_role (role),
  KEY idx_user_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户账号表，统一存管理员、教师、学生基础信息';

CREATE TABLE IF NOT EXISTS teacher_approval (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批记录ID',
  openid VARCHAR(64) NOT NULL COMMENT '微信小程序 openid，审批通过前用于标识申请人',
  real_name VARCHAR(50) NOT NULL COMMENT '教师真实姓名',
  school_name VARCHAR(100) NULL COMMENT '所属学校名称',
  teacher_id BIGINT NULL COMMENT '审批通过后关联 user_account.id',
  status VARCHAR(20) NOT NULL COMMENT '审批状态：PENDING 待审批，APPROVED 已通过，REJECTED 已拒绝',
  reject_reason VARCHAR(255) NULL COMMENT '拒绝原因，只有审批拒绝时填写',
  approved_by BIGINT NULL COMMENT '审批管理员ID，关联 user_account.id',
  approved_at DATETIME NULL COMMENT '审批时间',
  created_at DATETIME NOT NULL COMMENT '提交审批时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  KEY idx_teacher_approval_openid (openid),
  KEY idx_teacher_approval_teacher (teacher_id),
  KEY idx_teacher_approval_status (status),
  CONSTRAINT fk_teacher_approval_teacher
    FOREIGN KEY (teacher_id) REFERENCES user_account (id),
  CONSTRAINT fk_teacher_approval_admin
    FOREIGN KEY (approved_by) REFERENCES user_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教师注册审批表';

-- 班级
CREATE TABLE IF NOT EXISTS class_info (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '班级ID',
  teacher_id BIGINT NOT NULL COMMENT '创建班级的教师ID，关联 user_account.id',
  class_name VARCHAR(100) NOT NULL COMMENT '班级名称，例如 三年级一班',
  grade VARCHAR(50) NULL COMMENT '年级名称，用于学生按年级筛选班级',
  school_name VARCHAR(100) NULL COMMENT '学校名称，用于班级筛选',
  invite_code CHAR(6) NOT NULL COMMENT '6位班级邀请码，用于学生快速加入',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '班级状态：ACTIVE 正常，DISABLED 停用',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_class_invite_code (invite_code),
  KEY idx_class_teacher (teacher_id),
  KEY idx_class_school_grade (school_name, grade),
  CONSTRAINT fk_class_teacher
    FOREIGN KEY (teacher_id) REFERENCES user_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='班级信息表';

CREATE TABLE IF NOT EXISTS class_student (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '班级学生关系ID',
  class_id BIGINT NOT NULL COMMENT '班级ID，关联 class_info.id',
  student_id BIGINT NOT NULL COMMENT '学生ID，关联 user_account.id',
  joined_at DATETIME NOT NULL COMMENT '加入班级时间',
  status VARCHAR(20) NOT NULL DEFAULT 'IN_CLASS' COMMENT '关系状态：IN_CLASS 在班，EXITED 已退出',
  exited_at DATETIME NULL COMMENT '退出班级时间',
  active_student_id BIGINT GENERATED ALWAYS AS (
    CASE WHEN status = 'IN_CLASS' THEN student_id ELSE NULL END
  ) STORED COMMENT '有效在班学生ID，用于限制一个学生只能加入一个当前班级',
  UNIQUE KEY uk_class_student_active_student (active_student_id),
  KEY idx_class_student_class (class_id),
  KEY idx_class_student_student (student_id),
  CONSTRAINT fk_class_student_class
    FOREIGN KEY (class_id) REFERENCES class_info (id),
  CONSTRAINT fk_class_student_student
    FOREIGN KEY (student_id) REFERENCES user_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生入班关系表，学生只允许加入一个有效班级';

-- 词书与单词
CREATE TABLE IF NOT EXISTS word_book (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '词书ID',
  book_name VARCHAR(100) NOT NULL COMMENT '词书名称，例如 小学英语三年级上册',
  description VARCHAR(500) NULL COMMENT '词书说明',
  cover_url VARCHAR(500) NULL COMMENT '词书封面图片地址',
  word_count INT NOT NULL DEFAULT 0 COMMENT '词书单词总数，便于列表展示',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '词书状态：ACTIVE 启用，DISABLED 停用',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  KEY idx_word_book_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台内置词书表';

CREATE TABLE IF NOT EXISTS word (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '单词ID',
  word_text VARCHAR(100) NOT NULL COMMENT '英文单词内容',
  phonetic VARCHAR(100) NULL COMMENT '音标',
  correct_meaning VARCHAR(500) NOT NULL COMMENT '正确中文释义，学生答题判分依据',
  example_sentence VARCHAR(1000) NOT NULL COMMENT '英文例句',
  example_translation VARCHAR(1000) NOT NULL COMMENT '例句中文翻译',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_word_text (word_text)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='单词基础数据表';

CREATE TABLE IF NOT EXISTS word_option (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '单词选项ID',
  word_id BIGINT NOT NULL COMMENT '单词ID，关联 word.id',
  option_text VARCHAR(500) NOT NULL COMMENT '中文选项内容',
  is_correct TINYINT NOT NULL DEFAULT 0 COMMENT '是否正确答案：1 正确，0 错误',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '选项排序；导入时写入，出题时可打乱',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  KEY idx_word_option_word (word_id),
  KEY idx_word_option_correct (word_id, is_correct),
  CONSTRAINT fk_word_option_word
    FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='单词中文选项表：1 个正确项 + 3 个干扰项';

CREATE TABLE IF NOT EXISTS word_book_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '词书单词关系ID',
  book_id BIGINT NOT NULL COMMENT '词书ID，关联 word_book.id',
  word_id BIGINT NOT NULL COMMENT '单词ID，关联 word.id',
  sort_order INT NOT NULL COMMENT '单词在词书中的排序',
  week INT NULL COMMENT '所属周次，按整数排序',
  unit_name INT NULL COMMENT '所属单元序号，按整数排序',
  UNIQUE KEY uk_book_word (book_id, word_id),
  KEY idx_word_book_item_book_sort (book_id, sort_order),
  KEY idx_word_book_item_book_week_unit (book_id, week, unit_name, sort_order),
  KEY idx_word_book_item_word (word_id),
  CONSTRAINT fk_word_book_item_book
    FOREIGN KEY (book_id) REFERENCES word_book (id),
  CONSTRAINT fk_word_book_item_word
    FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='词书与单词关系表';

-- 班级学习任务与每日学习计划
CREATE TABLE IF NOT EXISTS class_word_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '班级学习任务ID',
  class_id BIGINT NOT NULL COMMENT '班级ID，关联 class_info.id',
  book_id BIGINT NOT NULL COMMENT '词书ID，关联 word_book.id',
  daily_new_count INT NOT NULL DEFAULT 10 COMMENT '每日新学单词数量',
  daily_review_limit INT NULL COMMENT '每日复习上限，为空时等于 daily_new_count * 6',
  start_date DATE NULL COMMENT '任务开始日期，为空表示立即开始',
  end_date DATE NULL COMMENT '任务结束日期，为空表示长期有效',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '任务状态：ACTIVE 生效，STOPPED 停止',
  created_by BIGINT NOT NULL COMMENT '创建任务的教师ID，关联 user_account.id',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  KEY idx_class_word_task_class (class_id),
  KEY idx_class_word_task_book (book_id),
  KEY idx_class_word_task_status (status),
  CONSTRAINT fk_class_word_task_class
    FOREIGN KEY (class_id) REFERENCES class_info (id),
  CONSTRAINT fk_class_word_task_book
    FOREIGN KEY (book_id) REFERENCES word_book (id),
  CONSTRAINT fk_class_word_task_creator
    FOREIGN KEY (created_by) REFERENCES user_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='班级词书与每日学习规则表';

CREATE TABLE IF NOT EXISTS class_daily_assignment (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '班级每日分配批次ID',
  task_id BIGINT NOT NULL COMMENT '班级学习任务ID，关联 class_word_task.id',
  class_id BIGINT NOT NULL COMMENT '班级ID，关联 class_info.id',
  book_id BIGINT NOT NULL COMMENT '词书ID，关联 word_book.id',
  assign_date DATE NOT NULL COMMENT '学习日期（业务日）',
  planned_count INT NOT NULL COMMENT '计划分配单词数',
  actual_count INT NOT NULL DEFAULT 0 COMMENT '实际分配单词数',
  status VARCHAR(20) NOT NULL COMMENT '批次状态：SUCCESS 足额，PARTIAL 词不够，SKIPPED 无词可分，FAILED 失败',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  UNIQUE KEY uk_class_daily_assignment_task_date (task_id, assign_date),
  KEY idx_class_daily_assignment_class_date (class_id, assign_date),
  KEY idx_class_daily_assignment_status (status),
  CONSTRAINT fk_class_daily_assignment_task
    FOREIGN KEY (task_id) REFERENCES class_word_task (id),
  CONSTRAINT fk_class_daily_assignment_class
    FOREIGN KEY (class_id) REFERENCES class_info (id),
  CONSTRAINT fk_class_daily_assignment_book
    FOREIGN KEY (book_id) REFERENCES word_book (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='班级每日单词分配批次表';

CREATE TABLE IF NOT EXISTS class_daily_assignment_word (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '班级每日分配单词明细ID',
  assignment_id BIGINT NOT NULL COMMENT '分配批次ID，关联 class_daily_assignment.id',
  student_id BIGINT NULL COMMENT '学生ID，关联 user_account.id；历史全班分配记录可为空',
  task_id BIGINT NOT NULL COMMENT '班级学习任务ID，关联 class_word_task.id',
  word_id BIGINT NOT NULL COMMENT '单词ID，关联 word.id',
  assign_date DATE NOT NULL COMMENT '学习日期（业务日）',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '展示排序，从 1 开始',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  UNIQUE KEY uk_class_daily_assignment_word_student (assignment_id, student_id, word_id),
  KEY idx_class_daily_assignment_word_task_word (task_id, word_id),
  KEY idx_class_daily_assignment_word_date (assign_date),
  KEY idx_class_daily_assignment_word_student_date (student_id, assign_date),
  CONSTRAINT fk_class_daily_assignment_word_assignment
    FOREIGN KEY (assignment_id) REFERENCES class_daily_assignment (id),
  CONSTRAINT fk_class_daily_assignment_word_student
    FOREIGN KEY (student_id) REFERENCES user_account (id),
  CONSTRAINT fk_class_daily_assignment_word_task
    FOREIGN KEY (task_id) REFERENCES class_word_task (id),
  CONSTRAINT fk_class_daily_assignment_word_word
    FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生每日学习词表明细';

-- 学习进度、答题与复习
CREATE TABLE IF NOT EXISTS student_word_progress (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '学生单词学习进度ID',
  student_id BIGINT NOT NULL COMMENT '学生ID，关联 user_account.id',
  word_id BIGINT NOT NULL COMMENT '单词ID，关联 word.id',
  class_id BIGINT NOT NULL COMMENT '学习时所属班级ID，关联 class_info.id',
  status VARCHAR(20) NOT NULL DEFAULT 'NEW' COMMENT '学习状态：NEW 未学，LEARNING 学习中，MASTERED 已掌握',
  review_count INT NOT NULL DEFAULT 0 COMMENT '已复习次数，连续答对 6 次后记为已掌握',
  correct_count INT NOT NULL DEFAULT 0 COMMENT '答对次数',
  wrong_count INT NOT NULL DEFAULT 0 COMMENT '答错次数',
  ease_factor DECIMAL(4,2) NOT NULL DEFAULT 2.50 COMMENT 'SM-2 难度系数，用于计算下次复习间隔',
  interval_days INT NOT NULL DEFAULT 0 COMMENT '当前复习间隔天数',
  next_review_date DATE NULL COMMENT '下次应复习日期，已掌握时为空',
  review_schedule VARCHAR(30) NULL COMMENT '下次复习原因：DAY1_FOLLOWUP 昨天新学，WRONG_RETRY 复习答错，CURVE 曲线到期',
  last_studied_at DATETIME NULL COMMENT '最近一次学习或复习时间',
  is_favorite TINYINT NOT NULL DEFAULT 0 COMMENT '是否收藏：0 否，1 是',
  is_wrong_word TINYINT NOT NULL DEFAULT 0 COMMENT '是否错题：0 否，1 是',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_student_word_progress (student_id, word_id),
  KEY idx_student_word_progress_review (student_id, next_review_date),
  KEY idx_student_word_progress_class (class_id),
  CONSTRAINT fk_student_word_progress_student
    FOREIGN KEY (student_id) REFERENCES user_account (id),
  CONSTRAINT fk_student_word_progress_word
    FOREIGN KEY (word_id) REFERENCES word (id),
  CONSTRAINT fk_student_word_progress_class
    FOREIGN KEY (class_id) REFERENCES class_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生单词掌握进度表';

CREATE TABLE IF NOT EXISTS answer_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '答题记录ID',
  student_id BIGINT NOT NULL COMMENT '学生ID，关联 user_account.id',
  word_id BIGINT NOT NULL COMMENT '单词ID，关联 word.id',
  class_id BIGINT NOT NULL COMMENT '班级ID，关联 class_info.id',
  answer_type VARCHAR(20) NOT NULL COMMENT '答题类型：NEW 新词测验，REVIEW 复习测验',
  question_type VARCHAR(20) NOT NULL COMMENT '题型：CHOICE 四选一，SPELL 拼写',
  selected_answer VARCHAR(500) NULL COMMENT '学生选择的答案内容',
  correct_answer VARCHAR(500) NOT NULL COMMENT '正确答案内容',
  is_correct TINYINT NOT NULL COMMENT '是否答对：0 否，1 是',
  quality_score INT NULL COMMENT 'SM-2 评分，通常 0-5 分',
  answered_at DATETIME NOT NULL COMMENT '答题时间',
  KEY idx_answer_record_student_time (student_id, answered_at),
  KEY idx_answer_record_word (word_id),
  KEY idx_answer_record_class (class_id),
  CONSTRAINT fk_answer_record_student
    FOREIGN KEY (student_id) REFERENCES user_account (id),
  CONSTRAINT fk_answer_record_word
    FOREIGN KEY (word_id) REFERENCES word (id),
  CONSTRAINT fk_answer_record_class
    FOREIGN KEY (class_id) REFERENCES class_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生答题记录表';

CREATE TABLE IF NOT EXISTS study_daily_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '每日学习记录ID',
  student_id BIGINT NOT NULL COMMENT '学生ID，关联 user_account.id',
  class_id BIGINT NOT NULL COMMENT '班级ID，关联 class_info.id',
  study_date DATE NOT NULL COMMENT '学习日期',
  new_word_count INT NOT NULL DEFAULT 0 COMMENT '当天新学单词数',
  review_word_count INT NOT NULL DEFAULT 0 COMMENT '当天复习单词数',
  correct_count INT NOT NULL DEFAULT 0 COMMENT '当天答对次数',
  wrong_count INT NOT NULL DEFAULT 0 COMMENT '当天答错次数',
  is_checked_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否完成打卡：0 否，1 是',
  checked_in_at DATETIME NULL COMMENT '打卡完成时间',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_study_daily_student_date (student_id, study_date),
  KEY idx_study_daily_class_date (class_id, study_date),
  CONSTRAINT fk_study_daily_student
    FOREIGN KEY (student_id) REFERENCES user_account (id),
  CONSTRAINT fk_study_daily_class
    FOREIGN KEY (class_id) REFERENCES class_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生每日学习与打卡记录表';

CREATE TABLE IF NOT EXISTS student_daily_review (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '学生每日复习明细ID',
  student_id BIGINT NOT NULL COMMENT '学生ID，关联 user_account.id',
  class_id BIGINT NOT NULL COMMENT '班级ID，关联 class_info.id',
  word_id BIGINT NOT NULL COMMENT '单词ID，关联 word.id',
  review_date DATE NOT NULL COMMENT '复习日期（业务日）',
  reason VARCHAR(30) NOT NULL COMMENT '进入原因：DAY1_FOLLOWUP 昨天新学，WRONG_RETRY 复习答错，CURVE 曲线到期',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '当天复习顺序，从 1 开始',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '复习状态：PENDING 待复习，DONE 已完成',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_student_daily_review (student_id, word_id, review_date),
  KEY idx_student_daily_review_date_status (student_id, review_date, status),
  KEY idx_student_daily_review_class_date (class_id, review_date),
  CONSTRAINT fk_student_daily_review_student
    FOREIGN KEY (student_id) REFERENCES user_account (id),
  CONSTRAINT fk_student_daily_review_class
    FOREIGN KEY (class_id) REFERENCES class_info (id),
  CONSTRAINT fk_student_daily_review_word
    FOREIGN KEY (word_id) REFERENCES word (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生每日复习计划明细表';

-- 系统配置与通知
CREATE TABLE IF NOT EXISTS system_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '配置ID',
  config_key VARCHAR(100) NOT NULL COMMENT '配置键，例如 default_daily_new_count',
  config_value VARCHAR(500) NOT NULL COMMENT '配置值',
  description VARCHAR(255) NULL COMMENT '配置说明',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  updated_at DATETIME NOT NULL COMMENT '更新时间',
  UNIQUE KEY uk_system_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统基础配置表';

CREATE TABLE IF NOT EXISTS notify_message (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '通知ID',
  receiver_id BIGINT NULL COMMENT '接收人ID，管理员通知可为空表示广播',
  title VARCHAR(100) NOT NULL COMMENT '通知标题',
  content VARCHAR(500) NOT NULL COMMENT '通知内容',
  type VARCHAR(30) NOT NULL COMMENT '通知类型，例如 TEACHER_APPROVAL 教师审批',
  is_read TINYINT NOT NULL DEFAULT 0 COMMENT '是否已读：0 未读，1 已读',
  created_at DATETIME NOT NULL COMMENT '创建时间',
  read_at DATETIME NULL COMMENT '阅读时间',
  KEY idx_notify_receiver_read (receiver_id, is_read),
  KEY idx_notify_type (type),
  CONSTRAINT fk_notify_receiver
    FOREIGN KEY (receiver_id) REFERENCES user_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统通知表';

INSERT INTO user_account (username, password_hash, role, real_name, status, created_at, updated_at)
SELECT 'admin', '123456', 'ADMIN', '超级管理员', 'NORMAL', NOW(), NOW()
WHERE NOT EXISTS (
  SELECT 1 FROM user_account WHERE username = 'admin'
);
