package com.ruoyi.web.controller.tool;

import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.web.util.ClientIpUtils;
import com.ruoyi.web.model.ParseRequest;
import com.ruoyi.web.service.DocParseService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

/**
 * 文档解析（对接阿里云 DocMind，按次计费）。
 *
 * 历史：模块 16 曾把这两个接口移出 permitAll 并限超管，理由是「全仓没有调用方」——
 * 那个判断只 grep 了后端仓库。App 端（PonyNotes-New）的
 * plugins/import_page/processor/aliyun_doc_parse_processor.dart 用 http.MultipartRequest
 * 硬编码调用 /prod-api/tool/docParse/parse，且不带任何 Authorization 头，
 * 所以从模块 16 起 App 的 PDF/Word 导入一直是 401。
 *
 * 现在恢复匿名，但不再是无条件匿名：付费接口必须限流，否则等于对外开放一个免费 OCR 网关。
 *   - 单 IP 每分钟：parse 4 次、content 240 次（App 轮询上限是 60 次 × 2s，留 4 倍余量）
 *   - 全站每日：parse 上限可配（docparse.daily-limit，默认 2000）
 * 超限返回 HTTP 200 + body code=429，App 侧会显示「阿里云解析失败: 请求过于频繁」。
 */
@Anonymous
@RestController
@RequestMapping("/tool/docParse")
public class DocParseController {

    private static final Logger log = LoggerFactory.getLogger(DocParseController.class);

    /** 单 IP 每分钟解析任务创建次数 */
    private static final int PARSE_IP_PER_MINUTE = 4;

    /** 单 IP 每分钟解析结果轮询次数 */
    private static final int CONTENT_IP_PER_MINUTE = 240;

    private static final DateTimeFormatter MINUTE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 容器时区是 UTC；每日额度按北京时间切 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private DocParseService docParseService;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    /** 全站每日付费解析任务上限，防止被当成免费 OCR 网关刷爆账单 */
    @Value("${docparse.daily-limit:2000}")
    private int dailyLimit;

    @RequestMapping(value = "parse",method = RequestMethod.POST)
    public AjaxResult parse(ParseRequest request, HttpServletRequest httpRequest) {
        String ip = ClientIpUtils.resolve(httpRequest);

        // 匿名入口：没带文件时直接给业务错误，不要让它掉到 service 里抛 NPE（会污染错误日志和监控）
        if (request == null || request.getDoc() == null || request.getDoc().isEmpty())
        {
            return AjaxResult.error("请上传需要解析的文档");
        }

        if (!allow("docparse:ipmin:parse:" + ip + ":" + LocalDateTime.now(ZONE).format(MINUTE_FORMAT), PARSE_IP_PER_MINUTE))
        {
            log.warn("[docParse] 单 IP 每分钟上限拦截，ip={}", ip);
            return AjaxResult.error(429, "请求过于频繁，请稍后再试");
        }

        long daily = incr("docparse:day:" + LocalDateTime.now(ZONE).format(DAY_FORMAT), 2, TimeUnit.DAYS);
        if (daily > dailyLimit)
        {
            log.error("[docParse] 全站每日上限已用尽，当前 {} / {}，ip={}", daily, dailyLimit, ip);
            return AjaxResult.error(429, "今日文档解析服务已达上限，请明日再试");
        }

        return AjaxResult.success(() -> docParseService.parsePdf(request));
    }

    @RequestMapping(value = "content/{taskId}",method = {RequestMethod.POST,RequestMethod.GET})
    public AjaxResult content(@PathVariable String taskId, HttpServletRequest httpRequest) {
        String ip = ClientIpUtils.resolve(httpRequest);
        if (!allow("docparse:ipmin:content:" + ip + ":" + LocalDateTime.now(ZONE).format(MINUTE_FORMAT), CONTENT_IP_PER_MINUTE))
        {
            log.warn("[docParse] 轮询频率超限，ip={}，taskId={}", ip, taskId);
            return AjaxResult.error(429, "请求过于频繁，请稍后再试");
        }
        if (StringUtils.isEmpty(taskId))
        {
            return AjaxResult.error("任务ID不能为空");
        }
        return AjaxResult.success(() -> docParseService.content(taskId));
    }

    /**
     * 计数型限流：INCR 后与上限比较，首次计数时补 TTL。
     * 用 Redis INCR 而不是读改写，多实例部署下也是原子的。
     */
    private boolean allow(String key, int limit)
    {
        long current = incr(key, 2, TimeUnit.MINUTES);
        return current <= limit;
    }

    private long incr(String key, long timeout, TimeUnit unit)
    {
        Long current = redisTemplate.opsForValue().increment(key);
        if (current == null)
        {
            return 1L;
        }
        if (current == 1L)
        {
            redisTemplate.expire(key, timeout, unit);
        }
        return current;
    }
}
