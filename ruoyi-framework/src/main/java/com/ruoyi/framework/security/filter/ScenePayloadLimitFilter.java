package com.ruoyi.framework.security.filter;

import java.io.IOException;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 协作画布通道的请求体上限。
 *
 * /api/scenes/** 是匿名放行的白板协作接口（知道链接即可协作），
 * 原来没有任何大小约束：nginx 允许 200m，而 JVM 堆只有 -Xmx768m。
 * createShare 会把整个请求体读进 byte[]，saveScene 的 @RequestBody 也会把
 * 整个 JSON 反序列化进堆，实测 2 个 20MB 的并发请求就能让内存从 577MB 涨到 722MB。
 *
 * 这里在进入 MVC 之前按 Content-Length 拦一道。chunked 请求没有该头，
 * 由 SceneController 内部的流式计数兜底（copyLimited）。
 *
 * 阈值与 SceneController.MAX_SCENE_BYTES 保持一致（16MB）。
 */
@Component
public class ScenePayloadLimitFilter extends OncePerRequestFilter
{
    private static final Logger log = LoggerFactory.getLogger(ScenePayloadLimitFilter.class);

    private static final long MAX_PAYLOAD_BYTES = 16L * 1024 * 1024;

    private static final String PATH_PREFIX = "/api/scenes";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException
    {
        long declared = request.getContentLengthLong();
        if (declared > MAX_PAYLOAD_BYTES && isScenePath(request))
        {
            log.warn("拦截超限请求：{} {} 声明长度 {} 字节，上限 {} 字节",
                    request.getMethod(), request.getRequestURI(), declared, MAX_PAYLOAD_BYTES);
            response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"error\":true,\"message\":\"请求体超过 "
                    + (MAX_PAYLOAD_BYTES / 1024 / 1024) + "MB 上限\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isScenePath(HttpServletRequest request)
    {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath))
        {
            uri = uri.substring(contextPath.length());
        }
        return uri.startsWith(PATH_PREFIX);
    }
}
