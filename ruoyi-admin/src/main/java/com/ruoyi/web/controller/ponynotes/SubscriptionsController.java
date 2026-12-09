package com.ruoyi.web.controller.ponynotes;

import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.xmbj.domain.AfSubscriptionPlans;
import com.ruoyi.xmbj.domain.AfUserSubscriptions;
import com.ruoyi.xmbj.service.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/ponynotes/subscriptions")
public class SubscriptionsController extends BaseController {

    @Autowired
    private SubscriptionService subscriptionService;

    @PreAuthorize("@ss.hasPermi('ponynotes:appversion:mySubscriptions')")
    @GetMapping("/my")
    public TableDataInfo mySubscriptions(@RequestParam Long userId) {
        startPage();
        List<AfUserSubscriptions> list =  subscriptionService.getSubscriptionHistoryPaged(userId);
        return getDataTable(list);
    }

    @PostMapping("/subscribe")
    public AjaxResult subscribe(@RequestParam Long userId,
            @RequestParam Long planId,
            @RequestParam String billingType) {
        AfUserSubscriptions subscription = subscriptionService.subscribe(userId, planId, billingType);
        return AjaxResult.success(subscription);
    }

    @PostMapping("/cancel")
    public AjaxResult cancel(@RequestParam Long userId) {
        subscriptionService.cancelSubscription(userId);
        return AjaxResult.success();
    }

    /**
     * 套餐详情
     */
    @PostMapping("/detail")
    public AjaxResult detail(@RequestParam  List<Long> planIds) {
        List<AfSubscriptionPlans> list = new ArrayList<>();
        for (Long planId:planIds) {
            AfSubscriptionPlans afSubscriptionPlans =  subscriptionService.getSubscriptionPlanById(planId);
            list.add(afSubscriptionPlans);
        }
        return AjaxResult.success(list);
    }

    /**
     * 套餐配置-年卡月卡。
     *
     * 保留原样：不确定 App 是否会调它，按「不影响应用端」的要求恢复。
     * 这里加一行 warn，谁在调、UA 是什么，日志里能直接看到；
     * 确认无人调用后再按第 25 章的建议下线。
     * 注意它按请求体直接覆盖套餐价格，链上只校验客户端 JWT、没有角色校验。
     */
    @PostMapping("/edit")
    public AjaxResult edit(@RequestBody List<AfSubscriptionPlans> subscriptionPlanList) {
        logger.warn("旧接口 /api/ponynotes/subscriptions/edit 被调用，条数={}，请确认调用方后按计划下线",
                subscriptionPlanList == null ? 0 : subscriptionPlanList.size());
        for (AfSubscriptionPlans item:subscriptionPlanList) {
            int result  = subscriptionService.updateAfSubscriptionPlans(item);
        }
        return AjaxResult.success("修改套餐成功");
    }



}
