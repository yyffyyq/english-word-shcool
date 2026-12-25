package yfy.englishschoolmaster.controller;

import com.mybatisflex.core.paginate.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import yfy.englishschoolmaster.common.BaseResponse;
import yfy.englishschoolmaster.common.ResultUtils;
import yfy.englishschoolmaster.exception.ErrorCode;
import yfy.englishschoolmaster.exception.ThrowUtils;
import yfy.englishschoolmaster.model.dto.SystemLoginRequest;
import yfy.englishschoolmaster.model.dto.SystemRegisterRequest;
import yfy.englishschoolmaster.model.dto.UserAccountLoginRequest;
import yfy.englishschoolmaster.model.dto.UserAccountStudentRegisterRequest;
import yfy.englishschoolmaster.model.dto.UserAccountTeacherRegisterRequest;
import yfy.englishschoolmaster.model.vo.TeacherApprovalVO;
import yfy.englishschoolmaster.model.vo.UserAccountVO;
import yfy.englishschoolmaster.service.TeacherApprovalService;
import yfy.englishschoolmaster.service.UserAccountService;

/**
 * 用户账号表，统一存管理员、教师、学生基础信息 控制层。
 *
 * @author <a href="https://github.com/yyffyyq">代码制造者yfy</a>
 */
@Tag(name = "用户账号", description = "微信登录/注册、Web 管理端登录注册等账号相关接口")
@RestController
@RequestMapping("/userAccount")
public class UserAccountController {

    @Autowired
    private UserAccountService userAccountService;

    @Autowired
    private TeacherApprovalService teacherApprovalService;

    /**
     * 微信一键登录接口：
     * 匹配数据库中的用户信息，
     *       判断是否需要注册
     *       a. 第一次登录需要注册
     *       b. 已经登录过了，就匹配数据库中openid。
     * 登录成功后，会按用户 id 查询 class_student 中已加入的班级，
     *       将 classId 列表写入 Redis（key: student.class.ids:{userId}）
     * 教师在 user_account 中没有记录时，再用 openid 查询 teacher_approval。
     * 存在待审批记录则返回审核中状态，不再引导重新注册。
     * @param request
     * @return
     */
    @Operation(summary = "微信一键登录",
            description = "小程序通过 code + 登录角色登录。优先读 Redis 会话，未命中再查库；"
                    + "未注册时返回仅含 openid 的 VO。教师没有账号时会再查待审批记录，审核中返回 role=TEACHER、status=PENDING。"
                    + "学生登录成功后会缓存已加入班级 ID，并刷新今日作业/复习词表缓存。")
    @PostMapping("/login")
    public BaseResponse<UserAccountVO> loginUser(@RequestBody UserAccountLoginRequest request){

        // 1. 判断请求是否为空
        ThrowUtils.throwIf(request == null , ErrorCode.PARAMS_ERROR,"微信登录请求为空");

        // 2. 查询登录信息：优先读 Redis，未命中再查库；未注册时返回仅含 openid 的 VO
        //    已注册用户登录成功后，会同步缓存其加入的班级 id 列表到 Redis
        UserAccountVO loginInfo = userAccountService.getLogin(request);

        // 3. 封装返回。id 为空且 status=PENDING 表示教师审核中；id 为空且没有 status 才是未注册
        return ResultUtils.success(loginInfo);
    }

    /**
     * Web 管理端登录接口：
     * 校验管理员账号与密码，密码先加盐加密再与 password_hash 比对；
     * 登录成功后将用户信息写入 Redis（key: system.user.login.ids:{userId}）。
     *
     * @param request 登录请求
     * @return 登录用户信息
     */
    @Operation(summary = "Web 管理端登录",
            description = "校验管理员账号与密码（MD5 加盐后与 password_hash 比对），"
                    + "登录成功后将会话写入 Redis：system.user.login.ids:{userId}。后续请求头携带 userId。")
    @PostMapping("/system/login")
    public BaseResponse<UserAccountVO> systemLogin(@RequestBody SystemLoginRequest request){

        // 1. 判断请求是否为空
        ThrowUtils.throwIf(request == null , ErrorCode.PARAMS_ERROR,"登录请求为空");

        // 2. 校验账号密码，登录成功后按用户 ID 缓存会话到 Redis
        UserAccountVO userAccountVO = userAccountService.systemLogin(request);

        // 3. 封装返回类型给前端
        return ResultUtils.success(userAccountVO);
    }

    /**
     * Web 管理端注册接口：
     * 创建新的管理员账号，
     *       密码使用固定盐值加密后写入 password_hash
     *       角色默认设置为 ADMIN
     * @param request
     * @return
     */
    @Operation(summary = "Web 管理端注册管理员",
            description = "创建管理员账号：密码使用固定盐值 MD5 加密后写入 password_hash，角色默认 ADMIN。")
    @PostMapping("/system/register")
    public BaseResponse<UserAccountVO> systemRegister(@RequestBody SystemRegisterRequest request){

        // 1. 判断请求是否为空
        ThrowUtils.throwIf(request == null , ErrorCode.PARAMS_ERROR,"注册请求为空");

        // 2. 创建管理员账号
        UserAccountVO userAccountVO = userAccountService.systemRegister(request);

        // 3. 封装返回类型给前端
        return ResultUtils.success(userAccountVO);
    }

    /**
     * 学生注册接口：
     * 微信小程序提交 openid、姓名、学号，
     *       校验通过后直接写入 user_account 表
     *       学生注册无需审批，注册成功即可登录
     * @param request
     * @return
     */
    @Operation(summary = "学生注册",
            description = "小程序提交 openid、姓名、学号等，校验通过后直接写入 user_account；学生注册无需审批。")
    @PostMapping("/register/student")
    public BaseResponse<UserAccountVO> registerStudent(@RequestBody UserAccountStudentRegisterRequest request){

        // 1. 判断请求是否为空
        ThrowUtils.throwIf(request == null , ErrorCode.PARAMS_ERROR,"学生注册请求为空");

        // 2. 写入学生账号信息
        UserAccountVO userAccountVO = userAccountService.registerStudent(request);

        // 3. 封装返回类型给前端
        return ResultUtils.success(userAccountVO);
    }

    /**
     * 教师注册接口：
     * 微信小程序提交教师注册信息，
     *       生成教师审批记录写入 teacher_approval 表
     *       审批状态为待审批，暂不创建 user_account 记录
     * @param request
     * @return
     */
    @Operation(summary = "教师注册申请",
            description = "小程序提交教师注册信息，写入 teacher_approval 待审批记录；审批通过前不创建 user_account。")
    @PostMapping("/register/teacher")
    public BaseResponse<TeacherApprovalVO> registerTeacher(@RequestBody UserAccountTeacherRegisterRequest request){

        // 1. 判断请求是否为空
        ThrowUtils.throwIf(request == null , ErrorCode.PARAMS_ERROR,"教师注册请求为空");

        // 2. 提交教师注册审批申请
        TeacherApprovalVO teacherApprovalVO = teacherApprovalService.registerTeacher(request);

        // 3. 封装返回类型给前端
        return ResultUtils.success(teacherApprovalVO);
    }

    // 3. 微信登录注销接口：
    //  这里需要做的是在注销用户信息。
}
