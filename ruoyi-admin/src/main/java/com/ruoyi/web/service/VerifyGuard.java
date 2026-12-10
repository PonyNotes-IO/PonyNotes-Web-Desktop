package com.ruoyi.web.service;

import com.ruoyi.common.utils.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

/**
 * 验证码「发送频率 + 校验失败次数」守卫。
 *
 * 背景：/verify/** 与 /api/loginWithCode 共用同一份 Redis 验证码（sms:verify:{phone}），
 * 此前 sendSmsCode / sendEmailCode 匿名无频控（真实阿里云短信、真实 SMTP，按条计费），
 * 校验侧失败不计数不锁定（6 位码、90 万种、5 分钟有效，可爆破）。
 *
 * 本类把两件事收在一个地方，供 Controller（发送侧）和 Service（校验侧）共用，
 * 原因是校验入口有两个：/verify/verifySmsCode 和 /api/loginWithCode 系列，
 * 只有两边都走同一份计数，才不会被绕过。
 *
 * Redis key 约定（计数全部用 INCR 原生命令，不经过 value 序列化）：
 *   verify:cool:{scene}:{target}          发送冷却，单值，TTL = 60s
 *   verify:day:{scene}:{target}:{yyyyMMdd} 同目标当日发送次数
 *   verify:ipday:{scene}:{ip}:{yyyyMMdd}   同 IP 当日发送次数
 *   verify:err:{scene}:{target}            连续校验失败次数
 *   verify:lock:{scene}:{target}           锁定标记，TTL = 15min
 */
@Component
public class VerifyGuard
{
    /** 同一手机号/邮箱两次发送之间的最小间隔（秒） */
    public static final long SEND_COOLDOWN_SECONDS = 60;

    /** 同一手机号/邮箱每日最多发送条数 */
    public static final int SEND_DAILY_LIMIT = 10;

    /** 同一 IP 每日最多发送条数（防止换号刷） */
    public static final int IP_DAILY_LIMIT = 60;

    /** 同一条验证码允许的最大错误次数 */
    public static final int MAX_ATTEMPTS = 5;

    /** 超出错误次数后的锁定时长（分钟） */
    public static final long LOCK_MINUTES = 15;

    public static final String SCENE_SMS = "sms";

    public static final String SCENE_EMAIL = "email";

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 容器时区是 UTC，配额窗口按北京时间切，否则每日上限会在北京时间早上 8 点才重置 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    /**
     * 发送前检查。
     *
     * @return null 表示放行；否则返回给调用方的提示语
     */
    public String checkSend(String scene, String target, String ip)
    {
        if (StringUtils.isEmpty(target))
        {
            return "手机号或邮箱不能为空";
        }
        if (isLocked(scene, target))
        {
            return "尝试次数过多，请 " + LOCK_MINUTES + " 分钟后再试";
        }
        String coolKey = coolKey(scene, target);
        if (Boolean.TRUE.equals(redisTemplate.hasKey(coolKey)))
        {
            return "操作过于频繁，请 " + SEND_COOLDOWN_SECONDS + " 秒后再试";
        }

        String dayKey = "verify:day:" + scene + ":" + target + ":" + today();
        long targetCount = incrWithTtl(dayKey, 2, TimeUnit.DAYS);
        if (targetCount > SEND_DAILY_LIMIT)
        {
            return "该号码今日验证码发送次数已达上限";
        }

        if (StringUtils.isNotEmpty(ip))
        {
            String ipKey = "verify:ipday:" + scene + ":" + ip + ":" + today();
            long ipCount = incrWithTtl(ipKey, 2, TimeUnit.DAYS);
            if (ipCount > IP_DAILY_LIMIT)
            {
                return "当前网络请求过于频繁，请次日再试";
            }
        }
        return null;
    }

    /**
     * 发送成功后：落冷却、清空失败计数。
     *
     * 清 err 是有意的 —— 新验证码等于新的一次机会，不清会让「输错几次再重发」的正常用户
     * 一直被旧计数拖住。攻击收益被冷却（60s）和每日上限（10 条）压住了：
     * 一天最多 10 条 × 5 次试错 = 50 次猜测，相对 90 万的空间可以忽略。
     */
    public void markSent(String scene, String target)
    {
        redisTemplate.opsForValue().set(coolKey(scene, target), "1", SEND_COOLDOWN_SECONDS, TimeUnit.SECONDS);
        redisTemplate.delete(errKey(scene, target));
        redisTemplate.delete(lockKey(scene, target));
    }

    /** 当前目标是否被锁 */
    public boolean isLocked(String scene, String target)
    {
        if (StringUtils.isEmpty(target))
        {
            return false;
        }
        return Boolean.TRUE.equals(redisTemplate.hasKey(lockKey(scene, target)));
    }

    /**
     * 记一次校验失败。
     *
     * @return true 表示这一次失败触发了锁定
     */
    public boolean onFailure(String scene, String target)
    {
        if (StringUtils.isEmpty(target))
        {
            return false;
        }
        String key = errKey(scene, target);
        long count = incrWithTtl(key, LOCK_MINUTES, TimeUnit.MINUTES);
        if (count >= MAX_ATTEMPTS)
        {
            redisTemplate.opsForValue().set(lockKey(scene, target), "1", LOCK_MINUTES, TimeUnit.MINUTES);
            return true;
        }
        return false;
    }

    /** 校验成功：清空失败计数 */
    public void onSuccess(String scene, String target)
    {
        if (StringUtils.isEmpty(target))
        {
            return;
        }
        redisTemplate.delete(errKey(scene, target));
        redisTemplate.delete(lockKey(scene, target));
    }

    private long incrWithTtl(String key, long timeout, TimeUnit unit)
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

    private String today()
    {
        return LocalDate.now(ZONE).format(DAY_FORMAT);
    }

    private String coolKey(String scene, String target)
    {
        return "verify:cool:" + scene + ":" + target;
    }

    private String errKey(String scene, String target)
    {
        return "verify:err:" + scene + ":" + target;
    }

    private String lockKey(String scene, String target)
    {
        return "verify:lock:" + scene + ":" + target;
    }
}
