package com.ruoyi.web.controller.monitor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysCache;

/**
 * 缓存监控
 * 
 * @author ruoyi
 */
@RestController
@RequestMapping("/monitor/cache")
public class CacheController
{
    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    private final static List<SysCache> caches = new ArrayList<SysCache>();
    {
        caches.add(new SysCache(CacheConstants.LOGIN_TOKEN_KEY, "用户信息"));
        caches.add(new SysCache(CacheConstants.SYS_CONFIG_KEY, "配置信息"));
        caches.add(new SysCache(CacheConstants.SYS_DICT_KEY, "数据字典"));
        caches.add(new SysCache(CacheConstants.CAPTCHA_CODE_KEY, "验证码"));
        caches.add(new SysCache(CacheConstants.REPEAT_SUBMIT_KEY, "防重提交"));
        caches.add(new SysCache(CacheConstants.RATE_LIMIT_KEY, "限流处理"));
        caches.add(new SysCache(CacheConstants.PWD_ERR_CNT_KEY, "密码错误次数"));
    }

    @PreAuthorize("@ss.hasPermi('monitor:cache:list')")
    @GetMapping()
    public AjaxResult getInfo() throws Exception
    {
        Properties info = (Properties) redisTemplate.execute((RedisCallback<Object>) connection -> connection.info());
        Properties commandStats = (Properties) redisTemplate.execute((RedisCallback<Object>) connection -> connection.info("commandstats"));
        Object dbSize = redisTemplate.execute((RedisCallback<Object>) connection -> connection.dbSize());

        Map<String, Object> result = new HashMap<>(3);
        result.put("info", info);
        result.put("dbSize", dbSize);

        List<Map<String, String>> pieList = new ArrayList<>();
        commandStats.stringPropertyNames().forEach(key -> {
            Map<String, String> data = new HashMap<>(2);
            String property = commandStats.getProperty(key);
            data.put("name", StringUtils.removeStart(key, "cmdstat_"));
            data.put("value", StringUtils.substringBetween(property, "calls=", ",usec"));
            pieList.add(data);
        });
        result.put("commandStats", pieList);
        return AjaxResult.success(result);
    }

    @PreAuthorize("@ss.hasPermi('monitor:cache:list')")
    @GetMapping("/getNames")
    public AjaxResult cache()
    {
        return AjaxResult.success(caches);
    }

    @PreAuthorize("@ss.hasPermi('monitor:cache:list')")
    @GetMapping("/getKeys/{cacheName}")
    public AjaxResult getCacheKeys(@PathVariable String cacheName)
    {
        String prefix = checkCacheName(cacheName);
        Set<String> cacheKeys = redisTemplate.keys(prefix + "*");
        return AjaxResult.success(new TreeSet<>(cacheKeys));
    }

    @PreAuthorize("@ss.hasPermi('monitor:cache:list')")
    @GetMapping("/getValue/{cacheName}/{cacheKey}")
    public AjaxResult getCacheValue(@PathVariable String cacheName, @PathVariable String cacheKey)
    {
        String prefix = checkCacheName(cacheName);
        String realKey = normalizeCacheKey(prefix, cacheKey);
        String cacheValue = redisTemplate.opsForValue().get(realKey);
        if (realKey.startsWith(CacheConstants.LOGIN_TOKEN_KEY))
        {
            cacheValue = maskLoginToken(cacheValue);
        }
        // SysCache 构造器会把 cacheName 从 cacheKey 里替换掉，这里先截掉前缀，
        // 否则页面上的键名会显示成「:sys_app_status」（前端传的是带前缀的完整键）
        SysCache sysCache = new SysCache(prefix, StringUtils.removeStart(realKey, prefix), cacheValue);
        return AjaxResult.success(sysCache);
    }

    @PreAuthorize("@ss.hasPermi('monitor:cache:remove')")
    @Log(title = "缓存监控", businessType = BusinessType.CLEAN)
    @DeleteMapping("/clearCacheName/{cacheName}")
    public AjaxResult clearCacheName(@PathVariable String cacheName)
    {
        String prefix = checkCacheName(cacheName);
        Collection<String> cacheKeys = redisTemplate.keys(prefix + "*");
        if (StringUtils.isEmpty(cacheKeys))
        {
            return AjaxResult.success("该分组下没有缓存键");
        }
        return AjaxResult.success("已清理 " + deleteKeys(cacheKeys) + " 个缓存键");
    }

    @PreAuthorize("@ss.hasPermi('monitor:cache:remove')")
    @Log(title = "缓存监控", businessType = BusinessType.CLEAN)
    @DeleteMapping("/clearCacheKey/{cacheKey}")
    public AjaxResult clearCacheKey(@PathVariable String cacheKey)
    {
        String realKey = normalizeCacheKey(null, cacheKey);
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(realKey)))
        {
            return AjaxResult.error("缓存键「" + realKey + "」不存在或已过期");
        }
        redisTemplate.delete(realKey);
        return AjaxResult.success("已删除该缓存键");
    }

    /**
     * 清空全部缓存。
     *
     * 原来这里与「查看缓存」共用 monitor:cache:list 权限，等于任何能看缓存列表的人
     * 都能一键清掉 Redis 里的全部数据（所有登录令牌 + 配置 + 字典），而且不留操作日志。
     * 现在改为独立的 monitor:cache:all 权限并记审计日志，同时保留操作者自己的会话，
     * 避免清完把自己踢下线。
     */
    @PreAuthorize("@ss.hasPermi('monitor:cache:all')")
    @Log(title = "缓存监控", businessType = BusinessType.CLEAN)
    @DeleteMapping("/clearCacheAll")
    public AjaxResult clearCacheAll()
    {
        Collection<String> cacheKeys = redisTemplate.keys("*");
        if (StringUtils.isEmpty(cacheKeys))
        {
            return AjaxResult.success("缓存已是空的");
        }
        cacheKeys.remove(CacheConstants.LOGIN_TOKEN_KEY + currentLoginId());
        return AjaxResult.success("已清理 " + deleteKeys(cacheKeys) + " 个缓存键（已保留当前登录会话）");
    }

    private Long deleteKeys(Collection<String> keys)
    {
        Long removed = redisTemplate.delete(keys);
        return removed == null ? 0L : removed;
    }

    /**
     * 只允许操作页面里列出的那几个命名空间。
     * 原来 cacheName 直接拼 "*" 去 keys()，传 "*" 就能枚举全部键，
     * 再配合 clearCacheName 等于绕过权限清库。
     */
    private String checkCacheName(String cacheName)
    {
        String name = StringUtils.isBlank(cacheName) ? "" : cacheName.trim();
        if (!name.endsWith(":"))
        {
            name = name + ":";
        }
        for (SysCache cache : caches)
        {
            if (StringUtils.equals(cache.getCacheName(), name))
            {
                return name;
            }
        }
        throw new ServiceException("缓存分组「" + StringUtils.removeEnd(name, ":") + "」不存在");
    }

    /**
     * 缓存键必须落在已知命名空间内，否则等同于可读写任意 Redis 键。
     * 前端既可能传带前缀的完整键，也可能传去掉前缀的键，这里统一补全。
     */
    private String normalizeCacheKey(String prefix, String cacheKey)
    {
        String key = StringUtils.isBlank(cacheKey) ? "" : cacheKey.trim();
        if (StringUtils.isNotEmpty(prefix) && !key.startsWith(prefix))
        {
            if (key.startsWith(":"))
            {
                key = prefix + key.substring(1);
            }
            else if (!key.contains(":"))
            {
                key = prefix + key;
            }
        }
        for (SysCache cache : caches)
        {
            if (key.startsWith(cache.getCacheName()))
            {
                return key;
            }
        }
        throw new ServiceException("缓存键不合法，只能操作列表中已有的缓存分组");
    }

    /**
     * 登录令牌里存的是整份 LoginUser 序列化结果（含密码哈希、权限集合、用户与部门树），
     * 缓存列表页原来把它明文铺在页面上，这里只回摘要。
     */
    private String maskLoginToken(String cacheValue)
    {
        if (StringUtils.isEmpty(cacheValue))
        {
            return cacheValue;
        }
        try
        {
            JSONObject obj = JSON.parseObject(cacheValue);
            JSONObject user = obj.getJSONObject("user");
            Map<String, Object> brief = new LinkedHashMap<>();
            brief.put("userName", user == null ? "" : user.getString("userName"));
            brief.put("nickName", user == null ? "" : user.getString("nickName"));
            brief.put("ipaddr", obj.getString("ipaddr"));
            brief.put("loginLocation", obj.getString("loginLocation"));
            brief.put("expireTime", obj.getLong("expireTime"));
            brief.put("remark", "登录令牌内容已脱敏，不返回密码哈希与权限明细");
            return JSON.toJSONString(brief);
        }
        catch (Exception e)
        {
            return "登录令牌内容已脱敏";
        }
    }

    /**
     * 当前会话在 Redis 里的键后缀是 LoginUser.token（也就是 JWT 里携带的 uuid），
     * 不是整串 JWT 本身。拼错就保留不到自己，清完直接把自己也踢下线。
     */
    private String currentLoginId()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || StringUtils.isEmpty(loginUser.getToken()))
        {
            return "";
        }
        return loginUser.getToken();
    }
}
