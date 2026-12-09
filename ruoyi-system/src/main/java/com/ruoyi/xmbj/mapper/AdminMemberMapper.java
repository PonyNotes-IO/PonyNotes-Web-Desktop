package com.ruoyi.xmbj.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;

/**
 * 会员模块：会员列表（af_user_subscriptions）与续费 / 关闭 / 手动开通（PG 从库）。
 *
 * 状态口径统一在这里算，避免前端和列表各算一套：
 *   canceled —— 运营已关闭；active —— 到期时间未过；expired —— 到期时间已过。
 */
@DataSource(DataSourceType.SLAVE)
public interface AdminMemberMapper
{
    /** 会员列表：会员用户 / 套餐 / 开通时间 / 到期时间 / 状态 / 计费方式 */
    List<Map<String, Object>> selectMemberList(@Param("keyword") String keyword,
                                               @Param("status") String status);

    /** 会员概览：有效 / 已过期 / 已关闭 / 会员人数 / 近 30 天新增 / 有效会员年化金额 */
    Map<String, Object> selectMemberStats(@Param("keyword") String keyword,
                                          @Param("status") String status);

    /** 续费：在「当前到期时间与今天中的较晚者」上加一个周期，并把状态改回 active */
    int renewSubscription(@Param("id") Long id, @Param("billingType") String billingType);

    /** 关闭会员：置 canceled 并记录取消时间 */
    int cancelSubscription(@Param("id") Long id);

    /** 手动开通：插入一条新订阅 */
    int insertSubscription(@Param("uid") Long uid,
                           @Param("planId") Long planId,
                           @Param("billingType") String billingType);

    /**
     * 该用户当前是否已有生效中的会员（status=active 且未到期）。
     *
     * 用来拦住重复开通：库里已经有 uid=656341612611244032 两条同套餐同到期日的重复记录，
     * 页面上就是两行完全一样的数据，运营分不清哪条是真。
     */
    int countEffectiveByUid(@Param("uid") Long uid);
}
