package com.ruoyi.web.controller.ponynotes;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.xmbj.mapper.AdminFinanceMapper;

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
    @Autowired
    private AdminFinanceMapper adminFinanceMapper;

    /* ------------------------------ 订单管理 ------------------------------ */

    @GetMapping("/orders")
    public TableDataInfo orders(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminFinanceMapper.selectOrderList(keyword, status);
        return getDataTable(rows);
    }

    @GetMapping("/orders/stats")
    public AjaxResult orderStats(@RequestParam(required = false) String keyword,
                                 @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminFinanceMapper.selectOrderStats(keyword, status));
    }

    /** 售后退款：关闭对应订阅，会员权益同步结束 */
    @PostMapping("/orders/refund")
    public AjaxResult refund(@RequestParam Long id)
    {
        int rows = adminFinanceMapper.refundOrder(id);
        return rows > 0 ? AjaxResult.success("已退款并关闭该会员") : AjaxResult.error("操作失败，订阅记录不存在");
    }

    /* ------------------------------ 充值列表 ------------------------------ */

    @GetMapping("/recharges")
    public TableDataInfo recharges(@RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) String channel,
                                   @RequestParam(required = false) String status)
    {
        startPage();
        List<Map<String, Object>> rows = adminFinanceMapper.selectRechargeList(keyword, channel, status);
        return getDataTable(rows);
    }

    @GetMapping("/recharges/stats")
    public AjaxResult rechargeStats(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String channel,
                                    @RequestParam(required = false) String status)
    {
        return AjaxResult.success(adminFinanceMapper.selectRechargeStats(keyword, channel, status));
    }

    /* ------------------------------ 资金流水 ------------------------------ */

    @GetMapping("/flows")
    public TableDataInfo flows(@RequestParam(required = false) String keyword,
                               @RequestParam(required = false) String flowType)
    {
        startPage();
        List<Map<String, Object>> rows = adminFinanceMapper.selectFlowList(keyword, flowType);
        return getDataTable(rows);
    }

    @GetMapping("/flows/stats")
    public AjaxResult flowStats(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String flowType)
    {
        return AjaxResult.success(adminFinanceMapper.selectFlowStats(keyword, flowType));
    }
}
