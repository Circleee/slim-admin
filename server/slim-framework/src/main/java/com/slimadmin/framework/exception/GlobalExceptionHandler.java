package com.slimadmin.framework.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.slimadmin.framework.i18n.I18nConfig.I18nHelper;
import com.slimadmin.framework.web.R;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常统一处理器（支持 Accept-Language 国际化提示）
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final I18nHelper i18n;

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<?> handleNotLogin(NotLoginException ex, HttpServletRequest request) {
        String msg = i18n.msg("error.unauthorized", "未登录或会话已过期，请重新登录");
        if (isSseRequest(request)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .contentType(MediaType.TEXT_EVENT_STREAM)
                    .body("event: unauthorized\ndata: " + msg + "\n\n");
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(R.fail(401, msg));
    }

    @ExceptionHandler(NotPermissionException.class)
    public ResponseEntity<?> handleNotPermission(NotPermissionException ex, HttpServletRequest request) {
        String msg = i18n.msg("error.forbidden", "无操作权限：" + ex.getPermission(), ex.getPermission());
        if (isSseRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .contentType(MediaType.TEXT_EVENT_STREAM)
                    .body("event: forbidden\ndata: " + msg + "\n\n");
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body(R.fail(403, msg));
    }

    @ExceptionHandler(NotRoleException.class)
    public ResponseEntity<?> handleNotRole(NotRoleException ex, HttpServletRequest request) {
        String msg = i18n.msg("error.forbidden", "无角色权限：" + ex.getRole(), ex.getRole());
        if (isSseRequest(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .contentType(MediaType.TEXT_EVENT_STREAM)
                    .body("event: forbidden\ndata: " + msg + "\n\n");
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body(R.fail(403, msg));
    }

    private boolean isSseRequest(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null
                && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE)
                && !accept.contains(MediaType.APPLICATION_JSON_VALUE)
                && !accept.contains(MediaType.ALL_VALUE);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public R<Void> handleDuplicateKey(DuplicateKeyException ex) {
        log.warn("Duplicate key exception: {}", ex.getMessage());
        return R.fail(400, "数据编码或唯一标识已存在，请修改后重试");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public R<Void> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return R.fail(400, "上传文件大小超过系统限制");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public R<Void> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return R.fail(400, "请求参数格式不正确");
    }

    @ExceptionHandler(BusinessException.class)
    public R<Void> handleBusiness(BusinessException ex) {
        log.warn("Business exception: code={}, msg={}", ex.getCode(), ex.getMessage());
        return R.fail(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public R<Void> handleValidation(Exception ex) {
        String msg = i18n.msg("error.validation", "参数校验失败");
        if (ex instanceof MethodArgumentNotValidException manve
                && manve.getBindingResult().getFieldError() != null) {
            msg = manve.getBindingResult().getFieldError().getDefaultMessage();
        } else if (ex instanceof BindException be
                && be.getBindingResult().getFieldError() != null) {
            msg = be.getBindingResult().getFieldError().getDefaultMessage();
        }
        return R.fail(400, msg);
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ExceptionHandler(NoResourceFoundException.class)
    public R<Void> handleNotFound(NoResourceFoundException ex) {
        return R.fail(404, "接口或资源不存在：" + ex.getResourcePath());
    }

    @ExceptionHandler(Exception.class)
    public R<Void> handleUnknown(Exception ex) {
        log.error("Unhandled server exception", ex);
        return R.fail(500, i18n.msg("error.internal", "系统内部异常，请联系管理员"));
    }
}
