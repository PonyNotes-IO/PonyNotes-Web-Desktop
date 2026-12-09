package com.ruoyi.framework.web.exception;

import javax.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.ruoyi.common.constant.HttpStatus;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.text.Convert;
import com.ruoyi.common.exception.DemoModeException;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.html.EscapeUtil;

/**
 * 全局异常处理器
 * 
 * @author ruoyi
 */
@RestControllerAdvice
public class GlobalExceptionHandler
{
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 权限校验异常
     */
    @ExceptionHandler(AccessDeniedException.class)
    public AjaxResult handleAccessDeniedException(AccessDeniedException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',权限校验失败'{}'", requestURI, e.getMessage());
        return AjaxResult.error(HttpStatus.FORBIDDEN, "没有权限，请联系管理员授权");
    }

    /**
     * 请求方式不支持
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public AjaxResult handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException e,
            HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',不支持'{}'请求", requestURI, e.getMethod());
        return AjaxResult.error(e.getMessage());
    }

    /**
     * 业务异常
     */
    @ExceptionHandler(ServiceException.class)
    public AjaxResult handleServiceException(ServiceException e, HttpServletRequest request)
    {
        log.error(e.getMessage(), e);
        Integer code = e.getCode();
        return StringUtils.isNotNull(code) ? AjaxResult.error(code, e.getMessage()) : AjaxResult.error(e.getMessage());
    }

    /**
     * 请求路径中缺少必需的路径变量
     */
    @ExceptionHandler(MissingPathVariableException.class)
    public AjaxResult handleMissingPathVariableException(MissingPathVariableException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求路径中缺少必需的路径变量'{}',发生系统异常.", requestURI, e);
        return AjaxResult.error(String.format("请求路径中缺少必需的路径变量[%s]", e.getVariableName()));
    }

    /**
     * 请求参数类型不匹配
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public AjaxResult handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        String value = Convert.toStr(e.getValue());
        if (StringUtils.isNotEmpty(value))
        {
            value = EscapeUtil.clean(value);
        }
        log.error("请求参数类型不匹配'{}',发生系统异常.", requestURI, e);
        // 原来直接拼 e.getRequiredType().getName()，数组参数会显示成
        // 「要求类型为：'[Ljava.lang.Long;'」，属于内部类型签名，用户看不懂
        return AjaxResult.error(String.format("请求参数「%s」格式不正确，应为%s，实际传入「%s」", e.getName(), readableType(e.getRequiredType()), value));
    }

    /**
     * 把 Java 类型名换成中文，避免把 [Ljava.lang.Long; 这类内部签名抛给前端
     */
    private String readableType(Class<?> type)
    {
        if (type == null)
        {
            return "正确的值";
        }
        if (type.isArray() || java.util.Collection.class.isAssignableFrom(type))
        {
            return "数字列表（多个用英文逗号分隔）";
        }
        if (Number.class.isAssignableFrom(type) || type == int.class || type == long.class)
        {
            return "数字";
        }
        if (java.util.Date.class.isAssignableFrom(type))
        {
            return "日期";
        }
        return "正确的值";
    }

    /**
     * 拦截未知的运行时异常
     */
    @ExceptionHandler(RuntimeException.class)
    public AjaxResult handleRuntimeException(RuntimeException e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',发生未知异常.", requestURI, e);
        // 空指针的 message 是「Cannot invoke "xxx.getDictType()" because "dictType" is null」，
        // 直接回显会泄漏内部类名与方法名，而且对用户没有任何意义
        if (e instanceof NullPointerException)
        {
            return AjaxResult.error("操作失败：数据不存在或已被删除，请刷新页面后重试");
        }
        return AjaxResult.error(e.getMessage());
    }

    /**
     * 系统异常
     */
    @ExceptionHandler(Exception.class)
    public AjaxResult handleException(Exception e, HttpServletRequest request)
    {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',发生系统异常.", requestURI, e);
        return AjaxResult.error(e.getMessage());
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(BindException.class)
    public AjaxResult handleBindException(BindException e)
    {
        log.error(e.getMessage(), e);
        String message = e.getAllErrors().get(0).getDefaultMessage();
        return AjaxResult.error(message);
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Object handleMethodArgumentNotValidException(MethodArgumentNotValidException e)
    {
        log.error(e.getMessage(), e);
        String message = e.getBindingResult().getFieldError().getDefaultMessage();
        return AjaxResult.error(message);
    }

    /**
     * 演示模式异常
     */
    @ExceptionHandler(DemoModeException.class)
    public AjaxResult handleDemoModeException(DemoModeException e)
    {
        return AjaxResult.error("演示模式，不允许操作");
    }

    /**
     * 请求体 JSON 解析失败（字段类型对不上、JSON 语法错）
     * 默认会落进 handleRuntimeException，把 Jackson 的
     * "Cannot deserialize value of type `java.lang.Long` from String "abc" ...
     * (through reference chain: com.ruoyi.system.domain.AppVersion["versionCode"])"
     * 整段原文返回给前端，既看不懂也泄漏了内部类名。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public AjaxResult handleHttpMessageNotReadableException(HttpMessageNotReadableException e, HttpServletRequest request)
    {
        log.warn("请求地址'{}',请求体解析失败：{}", request.getRequestURI(), e.getMessage());
        String field = "";
        Throwable cause = e.getCause();
        if (cause instanceof JsonMappingException)
        {
            java.util.List<JsonMappingException.Reference> path = ((JsonMappingException) cause).getPath();
            if (path != null && !path.isEmpty())
            {
                field = path.get(path.size() - 1).getFieldName();
            }
        }
        if (StringUtils.isNotEmpty(field))
        {
            return AjaxResult.error("请求参数「" + field + "」格式不正确，请检查填写内容");
        }
        return AjaxResult.error("请求参数格式不正确，请检查填写内容");
    }

    /**
     * 数据库约束类异常（唯一键冲突、非空、外键、CHECK、类型不匹配等）
     * 默认会落进 handleRuntimeException，把 MyBatis + JDBC 的整段堆栈返回给前端，形如：
     * "### Error updating database. Cause: org.postgresql.util.PSQLException: ERROR: duplicate key
     *  value violates unique constraint "af_subscription_addons_addon_code_key"
     *  ### The error may exist in URL [jar:file:/D:/.../ruoyi-system-3.9.1.jar!/mapper/...]"
     * 里面既有 SQL、约束名、失败行的全部字段值，还有服务器上的 jar 绝对路径。
     */
    @ExceptionHandler(DataAccessException.class)
    public AjaxResult handleDataAccessException(DataAccessException e, HttpServletRequest request)
    {
        log.error("请求地址'{}',数据库操作异常：{}", request.getRequestURI(), e.getMessage());
        String detail = e.getMostSpecificCause() == null ? StringUtils.EMPTY : e.getMostSpecificCause().getMessage();
        String lower = detail == null ? StringUtils.EMPTY : detail.toLowerCase();
        if (lower.contains("duplicate") || lower.contains("unique"))
        {
            return AjaxResult.error("保存失败：该记录已存在（编码/名称不能重复），请修改后重试");
        }
        if (lower.contains("not-null") || lower.contains("null value in column"))
        {
            return AjaxResult.error("保存失败：必填项未填写，请检查后再提交");
        }
        if (lower.contains("foreign key"))
        {
            return AjaxResult.error("操作失败：该数据已被其他记录引用，不能删除");
        }
        if (lower.contains("check constraint"))
        {
            return AjaxResult.error("保存失败：字段取值不在允许范围内");
        }
        if (lower.contains("boolean = integer") || lower.contains("could not determine data type"))
        {
            return AjaxResult.error("查询失败：筛选条件类型不匹配，请把该情况反馈给技术");
        }
        return AjaxResult.error("数据库操作失败，请稍后重试；若持续失败请联系技术查看日志");
    }
}
