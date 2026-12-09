package com.ruoyi.web.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.ruoyi.xmbj.mapper.AdminUserMapper;
import com.ruoyi.web.service.IAdminUserService;

/**
 * 用户模块服务实现。
 */
@Service
public class AdminUserServiceImpl implements IAdminUserService
{
    @Autowired
    private AdminUserMapper adminUserMapper;

    @Override
    public List<Map<String, Object>> userList(String keyword, String planStatus, String uid)
    {
        return nullToEmpty(adminUserMapper.selectUserList(keyword, planStatus, uid));
    }

    @Override
    public Map<String, Object> userStats()
    {
        return nullToEmptyMap(adminUserMapper.selectUserStats());
    }

    @Override
    public List<Map<String, Object>> signInList(String keyword, String provider, String sessionState, Integer days, String uid)
    {
        return nullToEmpty(adminUserMapper.selectSignInList(keyword, provider, sessionState, days, uid));
    }

    @Override
    public Map<String, Object> signInStats(String keyword, String provider, String sessionState, Integer days, String uid)
    {
        return nullToEmptyMap(adminUserMapper.selectSignInStats(keyword, provider, sessionState, days, uid));
    }

    private List<Map<String, Object>> nullToEmpty(List<Map<String, Object>> list)
    {
        return list == null ? new ArrayList<>() : list;
    }

    private Map<String, Object> nullToEmptyMap(Map<String, Object> map)
    {
        return map == null ? new LinkedHashMap<>() : map;
    }
}
