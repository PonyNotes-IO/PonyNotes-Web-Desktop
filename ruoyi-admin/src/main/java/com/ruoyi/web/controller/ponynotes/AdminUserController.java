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
import com.ruoyi.web.service.IAdminUserService;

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
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String planStatus)
    {
        startPage();
        List<Map<String, Object>> rows = adminUserService.userList(keyword, planStatus);
        return getDataTable(rows);
    }

    /** 用户模块概览 */
    @GetMapping("/stats")
    public AjaxResult stats()
    {
        return AjaxResult.success(adminUserService.userStats());
    }

    /** 登录详情列表 */
    @GetMapping("/logins")
    public TableDataInfo logins(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String provider,
                                @RequestParam(required = false) String sessionState,
                                @RequestParam(required = false) Integer days)
    {
        startPage();
        List<Map<String, Object>> rows = adminUserService.signInList(keyword, provider, sessionState, days);
        return getDataTable(rows);
    }

    /** 登录详情概览（与列表同条件） */
    @GetMapping("/loginStats")
    public AjaxResult loginStats(@RequestParam(required = false) String keyword,
                                 @RequestParam(required = false) String provider,
                                 @RequestParam(required = false) String sessionState,
                                 @RequestParam(required = false) Integer days)
    {
        return AjaxResult.success(adminUserService.signInStats(keyword, provider, sessionState, days));
    }
}
