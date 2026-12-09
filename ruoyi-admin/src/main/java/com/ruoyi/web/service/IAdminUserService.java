package com.ruoyi.web.service;

import java.util.List;
import java.util.Map;

/**
 * 用户模块：用户列表与登录详情。
 */
public interface IAdminUserService
{
    /** 用户列表（分页由控制器 startPage 驱动） */
    List<Map<String, Object>> userList(String keyword, String planStatus, String uid);

    /** 用户模块概览指标 */
    Map<String, Object> userStats();

    /** 登录详情列表 */
    List<Map<String, Object>> signInList(String keyword, String provider, String sessionState, Integer days, String uid);

    /** 登录详情概览指标（与列表同条件） */
    Map<String, Object> signInStats(String keyword, String provider, String sessionState, Integer days, String uid);
}
