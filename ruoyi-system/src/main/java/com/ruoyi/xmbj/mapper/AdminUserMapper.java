package com.ruoyi.xmbj.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;

/**
 * 用户模块：用户列表 + 登录详情（PG 从库）。
 *
 * 用户列表取 af_user 关联当前生效订阅；登录详情取 GoTrue 审计日志 auth.audit_log_entries
 * （action=login），再用 lateral 关联 auth.sessions 补 IP / User-Agent。
 */
@DataSource(DataSourceType.SLAVE)
public interface AdminUserMapper
{
    /**
     * 用户列表：昵称 / 手机号 / 邮箱 / 会员套餐 / 空间数 / 注册时间。
     */
    List<Map<String, Object>> selectUserList(@Param("keyword") String keyword,
                                            @Param("planStatus") String planStatus,
                                            @Param("uid") String uid);

    /**
     * 用户总数统计（卡片头与 KPI 用）。
     */
    Map<String, Object> selectUserStats();

    /**
     * 登录详情：账号、登录时间、IP、设备、登录方式、最近活跃、会话状态。
     *
     * @param provider     登录方式 email / phone / other（all 或空为不限）
     * @param sessionState 会话状态 linked（已关联会话）/ expired（会话已清理）
     */
    List<Map<String, Object>> selectSignInList(@Param("keyword") String keyword,
                                              @Param("provider") String provider,
                                              @Param("sessionState") String sessionState,
                                              @Param("days") Integer days,
                                              @Param("uid") String uid);

    /**
     * 登录详情统计（与列表同一套筛选条件，保证卡片数字和表格行数一致）。
     */
    Map<String, Object> selectSignInStats(@Param("keyword") String keyword,
                                         @Param("provider") String provider,
                                         @Param("sessionState") String sessionState,
                                         @Param("days") Integer days,
                                         @Param("uid") String uid);
}
