package com.ruoyi.xmbj.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

import com.ruoyi.common.annotation.DataSource;
import com.ruoyi.common.enums.DataSourceType;

/**
 * 资金模块（PG 从库）：
 *   订单管理 —— 会员订阅即为业务订单，读 af_user_subscriptions + 套餐标准价；
 *   充值列表 —— af_recharge_order（测试库已建表，当前 0 行）；
 *   资金流水 —— af_wallet_flow（测试库已建表，当前 0 行）。
 */
@DataSource(DataSourceType.SLAVE)
public interface AdminFinanceMapper
{
    /* ------------------------------ 订单管理 ------------------------------ */

    List<Map<String, Object>> selectOrderList(@Param("keyword") String keyword,
                                             @Param("status") String status);

    Map<String, Object> selectOrderStats(@Param("keyword") String keyword,
                                         @Param("status") String status);

    /** 售后退款：把订阅置为已关闭（会员权益同步结束） */
    int refundOrder(@Param("id") Long id);

    /* ------------------------------ 充值列表 ------------------------------ */

    List<Map<String, Object>> selectRechargeList(@Param("keyword") String keyword,
                                                @Param("channel") String channel,
                                                @Param("status") String status);

    Map<String, Object> selectRechargeStats(@Param("keyword") String keyword,
                                            @Param("channel") String channel,
                                            @Param("status") String status);

    /* ------------------------------ 资金流水 ------------------------------ */

    List<Map<String, Object>> selectFlowList(@Param("keyword") String keyword,
                                             @Param("flowType") String flowType);

    Map<String, Object> selectFlowStats(@Param("keyword") String keyword,
                                        @Param("flowType") String flowType);
}
