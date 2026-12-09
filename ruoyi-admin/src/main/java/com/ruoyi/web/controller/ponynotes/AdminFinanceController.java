package com.ruoyi.web.controller.ponynotes;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.xmbj.mapper.AdminFinanceMapper;

import com.alibaba.fastjson.JSONObject;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 资金模块（对齐后台原型 #/recharges、#/flows、#/orders）。
 *
 * 数据口径：
 *   订单管理 —— af_user_subscriptions 每条订阅即一笔业务订单，金额取套餐标准价；
 *   充值列表 —— 优先 af_recharge_order，该表为空时由订阅记录推导（只取金额 &gt; 0 的真实付款）；
 *   资金流水 —— 优先 af_wallet_flow，该表为空时由订阅记录推导（充值到账 + 开通会员两条）。
 * 两张资金表已建但当前 0 行，App 端与支付回调接入后页面自动切到真实表。
 */
@RestController
@RequestMapping("/xmbj/finance")
public class AdminFinanceController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(AdminFinanceController.class);

    @Autowired
    private AdminFinanceMapper adminFinanceMapper;

    /* ------------------------------ 订单管理 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:finance:order')")
    @GetMapping("/orders")
    public TableDataInfo orders(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminFinanceMapper.selectOrderList(keyword, status);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:finance:order')")
    @GetMapping("/orders/stats")
    public AjaxResult orderStats(@RequestParam(required = false) String keyword,
                                 @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminFinanceMapper.selectOrderStats(keyword, status));
    }

    /**
     * 售后退款：关闭对应订阅，会员权益同步结束，并给用户发站内信。
     *
     * id 用 String 接收后自行校验：直接用 Long 接，传 abc 会抛
     * MethodArgumentTypeMismatchException，把 Spring 内部提示原文吐给前端。
     *
     * 拒绝退款一律抛 ServiceException：返回 AjaxResult.error 会被操作日志记成「正常」，
     * 审计时看不出这笔退款到底成没成。
     */
    @PreAuthorize("@ss.hasPermi('xmbj:finance:order')")
    @Log(title = "订单退款", businessType = BusinessType.UPDATE)
    @PostMapping("/orders/refund")
    public AjaxResult refund(@RequestParam(required = false) String id)
    {
        if (StringUtils.isEmpty(id) || !id.trim().matches("\\d{1,19}"))
        {
            throw new ServiceException("订单参数不正确");
        }
        Long subId = Long.valueOf(id.trim());
        Map<String, Object> state = adminFinanceMapper.selectRefundState(subId);
        if (state == null)
        {
            throw new ServiceException("订阅记录不存在，无法退款");
        }
        if ("canceled".equals(String.valueOf(state.get("status"))))
        {
            throw new ServiceException("该订单已退款，不能重复退款");
        }
        if (!Boolean.TRUE.equals(state.get("inEffect")))
        {
            throw new ServiceException("该订单已到期（服务已结束），不能退款");
        }
        int rows = adminFinanceMapper.refundOrder(subId);
        if (rows <= 0)
        {
            throw new ServiceException("操作失败，订阅状态已变更，请刷新后重试");
        }
        notifyRefund(subId, state);
        return AjaxResult.success("已退款并关闭该会员");
    }

    /** 退款站内信：通知失败不影响退款结果，只记日志 */
    private void notifyRefund(Long subId, Map<String, Object> state)
    {
        try
        {
            Long uid = state.get("uid") == null ? null : Long.valueOf(String.valueOf(state.get("uid")));
            if (uid == null)
            {
                log.warn("退款订阅缺少 uid，跳过站内信 subId={}", subId);
                return;
            }
            JSONObject payload = new JSONObject();
            payload.put("title", "会员退款通知");
            payload.put("body", "您的「" + state.get("planName") + "」会员订单已退款，会员权益已同步结束。"
                    + "如有疑问请联系客服。");
            payload.put("planName", state.get("planName"));
            payload.put("amount", state.get("amount"));
            payload.put("endDate", state.get("endDate"));
            payload.put("subId", String.valueOf(subId));
            adminFinanceMapper.insertUserNotification(uid, "subscription_refunded", payload.toJSONString());
        }
        catch (Exception e)
        {
            log.error("退款站内信写入失败 subId={}", subId, e);
        }
    }

    /* ------------------------------ 充值列表 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:finance:recharge')")
    @GetMapping("/recharges")
    public TableDataInfo recharges(@RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) String channel,
                                   @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminFinanceMapper.selectRechargeList(keyword, channel, status);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:finance:recharge')")
    @GetMapping("/recharges/stats")
    public AjaxResult rechargeStats(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String channel,
                                    @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminFinanceMapper.selectRechargeStats(keyword, channel, status));
    }

    /* ------------------------------ 资金流水 ------------------------------ */

    @PreAuthorize("@ss.hasPermi('xmbj:finance:flow')")
    @GetMapping("/flows")
    public TableDataInfo flows(@RequestParam(required = false) String keyword,
                               @RequestParam(required = false) String flowType)
    {
        startPage();
        List<Map<String, Object>> rows = adminFinanceMapper.selectFlowList(keyword, flowType);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('xmbj:finance:flow')")
    @GetMapping("/flows/stats")
    public AjaxResult flowStats(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String flowType)
    {
        return AjaxResult.success(adminFinanceMapper.selectFlowStats(keyword, flowType));
    }
}
