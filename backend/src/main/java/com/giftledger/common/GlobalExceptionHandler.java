package com.giftledger.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Set;

/**
 * 统一异常处理：不向前端暴露堆栈、内部路径与密钥信息
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 日期型字段：格式不对时统一提示日期格式，不回传 Spring 的转换细节 */
    private static final Set<String> DATE_FIELDS = Set.of("startDate", "endDate", "recordDate");

    @ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        return Result.error(e.getCode(), e.getMessage());
    }

    /**
     * 口令不合规：把「规则码 + 起止位置」带给前端标红，响应里只有位置、没有密码内容
     */
    @ExceptionHandler(PasswordPolicyException.class)
    public Result<List<PasswordPolicy.Violation>> handlePasswordPolicy(PasswordPolicyException e) {
        Result<List<PasswordPolicy.Violation>> r = new Result<>();
        r.setCode(e.getCode());
        r.setMessage(e.getMessage());
        r.setData(e.getViolations());
        return r;
    }

    /**
     * 参数绑定失败：字段格式不对时给出人话
     */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        if (fieldError == null) {
            return Result.error(HttpStatus.BAD_REQUEST.value(), "参数校验失败");
        }
        if (!"typeMismatch".equals(fieldError.getCode())) {
            return Result.error(HttpStatus.BAD_REQUEST.value(), fieldError.getDefaultMessage());
        }
        String field = fieldError.getField();
        log.warn("参数格式不对：{}.{}", e.getObjectName(), field);
        if (DATE_FIELDS.contains(field)) {
            return Result.error(HttpStatus.BAD_REQUEST.value(), "日期格式不正确，请用 YYYY-MM-DD");
        }
        return Result.error(HttpStatus.BAD_REQUEST.value(), "参数「" + field + "」格式不正确");
    }

    /** 路径或查询参数类型不对，例如 /api/records/abc/status 里的 id */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("参数类型不对：{}={}", e.getName(), e.getValue());
        return Result.error(HttpStatus.BAD_REQUEST.value(), "参数「" + e.getName() + "」格式不正确");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return Result.error(HttpStatus.BAD_REQUEST.value(), "缺少必要参数「" + e.getParameterName() + "」");
    }

    /** 上传接口没带文件时，别落到「系统繁忙」 */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public Result<Void> handleMissingPart(MissingServletRequestPartException e) {
        return Result.error(HttpStatus.BAD_REQUEST.value(), "缺少上传内容「" + e.getRequestPartName() + "」");
    }

    /** 上传超过大小上限：它是 MultipartException 的子类，先说清是「太大」而不是「没选文件」 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleUploadTooLarge(MaxUploadSizeExceededException e) {
        log.warn("上传文件过大：{}", e.getMessage());
        return Result.error(HttpStatus.BAD_REQUEST.value(), "文件太大，单次最多 10MB，请拆分后再导");
    }

    /** 请求根本不是表单上传（例如没带文件、或用了 JSON） */
    @ExceptionHandler(MultipartException.class)
    public Result<Void> handleMultipart(MultipartException e) {
        log.warn("上传请求不合法：{}", e.getMessage());
        return Result.error(HttpStatus.BAD_REQUEST.value(), "请选择要上传的文件");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleNotReadable(HttpMessageNotReadableException e) {
        String detail = String.valueOf(e.getMessage());
        log.warn("请求体解析失败：{}", detail);
        // 请求体里的日期不是 YYYY-MM-DD（或这天根本不存在）时，说清是日期问题而不是「格式不正确」
        if (detail.contains("java.time.LocalDate")) {
            return Result.error(HttpStatus.BAD_REQUEST.value(), "日期格式不正确，请用 YYYY-MM-DD");
        }
        return Result.error(HttpStatus.BAD_REQUEST.value(), "提交内容格式不正确");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return Result.error(HttpStatus.METHOD_NOT_ALLOWED.value(), "该接口不支持 " + e.getMethod() + " 请求");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNotFound(NoResourceFoundException e) {
        return Result.error(HttpStatus.NOT_FOUND.value(), "接口不存在");
    }

    /**
     * 唯一键冲突：两个请求同时提交同一份内容（连点两下保存、网络重试、两个人同时建档）时，
     * 业务层的查重都查不到对方，最后由数据库唯一键拦下来；这里说清是「重复」而不是「系统繁忙」
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKey(DuplicateKeyException e) {
        String message = String.valueOf(e.getMessage());
        log.warn("唯一键冲突：{}", message);
        if (message.contains("uk_contact_name_address")) {
            return Result.error(HttpStatus.BAD_REQUEST.value(), "同名同地址的对象已存在，看看对象页是不是已经建好了");
        }
        if (message.contains("username")) {
            return Result.error(HttpStatus.BAD_REQUEST.value(), "这个账号名已经有人用了，换一个；也可能刚才已经建好了");
        }
        return Result.error(HttpStatus.BAD_REQUEST.value(), "这条内容已经存在，可能是刚才重复提交了一次，刷新看看");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        // 堆栈仅记服务端日志，不返回前端
        log.error("系统异常", e);
        return Result.error(HttpStatus.INTERNAL_SERVER_ERROR.value(), "系统繁忙，请稍后再试");
    }
}
