package com.ruoyi.web.controller.ponynotes;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.web.service.IAdminUserService;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 用户模块：用户列表 + 登录详情（对齐后台原型 #/users 与 #/logins）。
 */
@RestController
@RequestMapping("/xmbj/userMgmt")
public class AdminUserController extends BaseController
{
    @Autowired
    private IAdminUserService adminUserService;

    /** 用户列表 */
    @PreAuthorize("@ss.hasPermi('system:userList:list')")
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String planStatus,
                              @RequestParam(required = false) String uid)
    {
        checkUid(uid);
        startPage();
        List<Map<String, Object>> rows = adminUserService.userList(keyword, planStatus, uid);
        return getDataTable(rows);
    }

    /** 用户模块概览 */
    @PreAuthorize("@ss.hasPermi('system:userList:list')")
    @GetMapping("/stats")
    public AjaxResult stats()
    {
        return AjaxResult.success(adminUserService.userStats());
    }

    /** 登录详情列表 */
    @PreAuthorize("@ss.hasPermi('system:loginDetail:list')")
    @GetMapping("/logins")
    public TableDataInfo logins(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String provider,
                                @RequestParam(required = false) String sessionState,
                                @RequestParam(required = false) Integer days,
                                @RequestParam(required = false) String uid)
    {
        checkUid(uid);
        startPage();
        List<Map<String, Object>> rows = adminUserService.signInList(keyword, provider, sessionState, days, uid);
        return getDataTable(rows);
    }

    /** 登录详情概览（与列表同条件） */
    @PreAuthorize("@ss.hasPermi('system:loginDetail:list')")
    @GetMapping("/loginStats")
    public AjaxResult loginStats(@RequestParam(required = false) String keyword,
                                 @RequestParam(required = false) String provider,
                                 @RequestParam(required = false) String sessionState,
                                 @RequestParam(required = false) Integer days,
                                 @RequestParam(required = false) String uid)
    {
        checkUid(uid);
        return AjaxResult.success(adminUserService.signInStats(keyword, provider, sessionState, days, uid));
    }

    /**
     * uid 来自 URL 查询串，必须先确保是纯数字：
     * 一是不让脏参数进 SQL，二是给用户一句人话而不是一条数据库异常。
     */
    private void checkUid(String uid)
    {
        if (uid != null && !uid.isEmpty() && !uid.matches("\\d{1,19}"))
        {
            throw new ServiceException("用户 ID 参数不正确");
        }
    }
}
