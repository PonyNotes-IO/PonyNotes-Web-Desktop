package com.ruoyi.web.controller.monitor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysUserOnline;
import com.ruoyi.system.service.ISysUserOnlineService;

/**
 * 在线用户监控
 * 
 * @author ruoyi
 */
@RestController
@RequestMapping("/monitor/online")
public class SysUserOnlineController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(SysUserOnlineController.class);

    @Autowired
    private ISysUserOnlineService userOnlineService;

    @Autowired
    private RedisCache redisCache;

    @PreAuthorize("@ss.hasPermi('monitor:online:list')")
    @GetMapping("/list")
    public TableDataInfo list(String ipaddr, String userName)
    {
        Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
        List<SysUserOnline> userOnlineList = new ArrayList<SysUserOnline>();
        int broken = 0;
        for (String key : keys)
        {
            LoginUser user;
            try
            {
                user = redisCache.getCacheObject(key);
            }
            catch (Exception e)
            {
                // 键在 keys() 与取值之间过期，或缓存里的旧结构反序列化不了，
                // 原来这里会直接 NPE 把整个在线用户页打成 500
                broken++;
                log.warn("读取在线用户缓存失败，已跳过：{}", key);
                continue;
            }
            if (StringUtils.isNull(user))
            {
                broken++;
                continue;
            }
            if (StringUtils.isNotEmpty(ipaddr) && StringUtils.isNotEmpty(userName))
            {
                userOnlineList.add(userOnlineService.selectOnlineByInfo(ipaddr, userName, user));
            }
            else if (StringUtils.isNotEmpty(ipaddr))
            {
                userOnlineList.add(userOnlineService.selectOnlineByIpaddr(ipaddr, user));
            }
            else if (StringUtils.isNotEmpty(userName))
            {
                userOnlineList.add(userOnlineService.selectOnlineByUserName(userName, user));
            }
            else
            {
                userOnlineList.add(userOnlineService.loginUserToUserOnline(user));
            }
        }
        Collections.reverse(userOnlineList);
        userOnlineList.removeAll(Collections.singleton(null));
        TableDataInfo table = getDataTable(userOnlineList);
        if (broken > 0)
        {
            table.setMsg("有 " + broken + " 个失效的登录缓存已跳过");
        }
        return table;
    }

    /**
     * 强退用户
     */
    @PreAuthorize("@ss.hasPermi('monitor:online:forceLogout')")
    @Log(title = "在线用户", businessType = BusinessType.FORCE)
    @DeleteMapping("/{tokenId}")
    public AjaxResult forceLogout(@PathVariable String tokenId)
    {
        return logoutOne(tokenId);
    }

    /**
     * 批量强退。
     * 权限点 monitor:online:batchLogout（1047）一直存在，但前后端都没有实现，
     * 属于「看得见权限、点不到按钮」的死权限，这次补齐。
     */
    @PreAuthorize("@ss.hasPermi('monitor:online:batchLogout')")
    @Log(title = "在线用户", businessType = BusinessType.FORCE)
    @DeleteMapping("/batch/{tokenIds}")
    public AjaxResult batchForceLogout(@PathVariable String tokenIds)
    {
        if (StringUtils.isBlank(tokenIds))
        {
            return error("请选择要强退的会话");
        }
        int ok = 0;
        int self = 0;
        for (String tokenId : tokenIds.split(","))
        {
            String id = tokenId.trim();
            if (StringUtils.isEmpty(id))
            {
                continue;
            }
            if (isSelf(id))
            {
                self++;
                continue;
            }
            if (Boolean.TRUE.equals(redisCache.deleteObject(CacheConstants.LOGIN_TOKEN_KEY + id)))
            {
                ok++;
            }
        }
        if (ok == 0)
        {
            return self > 0 ? error("所选会话中包含当前登录会话，已跳过，没有其他可强退的会话")
                    : error("所选会话均已过期，请刷新后重试");
        }
        return success(self > 0 ? "已强退 " + ok + " 个会话，当前登录会话已跳过" : "已强退 " + ok + " 个会话");
    }

    private AjaxResult logoutOne(String tokenId)
    {
        String id = StringUtils.trim(tokenId);
        if (StringUtils.isEmpty(id))
        {
            return error("会话标识不能为空");
        }
        if (isSelf(id))
        {
            return error("这是当前登录的会话，强退后需要重新登录；请改用退出登录");
        }
        if (!Boolean.TRUE.equals(redisCache.deleteObject(CacheConstants.LOGIN_TOKEN_KEY + id)))
        {
            return error("该会话不存在或已过期，请刷新后重试");
        }
        return success("已强退该会话");
    }

    /**
     * 判断目标会话是不是发起请求的这个会话。
     * 原来强退自己也会「成功」，页面提示成功、下一次请求才 401，容易被当成系统故障。
     */
    private boolean isSelf(String tokenId)
    {
        LoginUser current = getLoginUser();
        return current != null && StringUtils.equals(current.getToken(), tokenId);
    }
}
