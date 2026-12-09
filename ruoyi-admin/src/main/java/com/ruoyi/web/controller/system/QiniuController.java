package com.ruoyi.web.controller.system;

import com.qiniu.storage.model.FileInfo;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.utils.qiniu.QiniuService;
import com.ruoyi.common.utils.qiniu.QiniuStorageInfo;
import com.ruoyi.system.utils.qiniu.QiniuCapacityAnalyzer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 存储监控（七牛云）
 *
 * 说明：这里原本还有一个 DELETE /file/delete —— 要求权限点 system:qiniu:remove，而该点从未在
 * sys_menu 建过，对非超管恒 403；对超管则是「直接物理删除生产桶里的任意对象」，前端又没有入口。
 * 属于「没人用、一用就出事」的能力，已随本次巡检删除，见部署文档第 19 章。
 */
@RestController
@RequestMapping("/system/qiniu")
public class QiniuController extends BaseController
{
    @Autowired
    private QiniuService qiniuService;

    @Autowired
    private QiniuCapacityAnalyzer capacityAnalyzer;

    @GetMapping("/storage/info")
    @PreAuthorize("@ss.hasPermi('system:qiniu:query')")
    public AjaxResult getStorageInfo()
    {
        try
        {
            QiniuStorageInfo info = qiniuService.getStorageInfo();
            return AjaxResult.success(info);
        }
        catch (Exception e)
        {
            // 七牛 SDK 的异常消息里带着 ResponseInfo（reqId / xlog / 后端节点 IP / 请求地址），
            // 这些是实现细节，不该出现在运营界面上；原文只进日志。
            logger.error("获取七牛云存储信息失败", e);
            return AjaxResult.error("获取存储信息失败，请检查对象存储配置或网络后重试");
        }
    }

    @GetMapping("/file/list")
    @PreAuthorize("@ss.hasPermi('system:qiniu:query')")
    public TableDataInfo getFileList(@RequestParam(required = false) String prefix,
                               @RequestParam(defaultValue = "100") int limit)
    {
        try
        {
            List<FileInfo> fileList = qiniuService.getFileList(prefix, limit);
            TableDataInfo rspData = new TableDataInfo();
            rspData.setCode(200);
            rspData.setMsg("查询成功");
            rspData.setRows(fileList);
            rspData.setTotal(fileList.size());
            return rspData;
        }
        catch (Exception e)
        {
            logger.error("获取七牛云文件列表失败", e);
            TableDataInfo rspData = new TableDataInfo();
            rspData.setCode(500);
            rspData.setMsg("获取文件列表失败，请检查对象存储配置或网络后重试");
            rspData.setRows(new java.util.ArrayList<>());
            rspData.setTotal(0);
            return rspData;
        }
    }

    /**
     * 容量趋势
     *
     * 数据来自 qiniu_capacity_history，由定时任务 qiniuCapacityTask.recordCapacity 每天写入。
     * 该任务在 sys_job 里**尚未注册**，所以历史表为空，任何调用都会走到「没有历史数据」这条路上。
     * 原实现把这当成异常返回 500，运营看到的是"报错"；这里改为 200 + 明确的空状态说明。
     */
    @GetMapping("/capacity/trend")
    @PreAuthorize("@ss.hasPermi('system:qiniu:query')")
    public AjaxResult getCapacityTrend()
    {
        try
        {
            return AjaxResult.success(capacityAnalyzer.analyzeFromDatabase(6));
        }
        catch (IllegalArgumentException e)
        {
            AjaxResult empty = AjaxResult.success();
            empty.put("trendList", new java.util.ArrayList<>());
            empty.put("period", "");
            empty.put("emptyReason", "暂无容量历史数据。需在「系统工具 → 定时任务」新增调用目标"
                    + " qiniuCapacityTask.recordCapacity（建议每天 01:00 执行），之后才会累积趋势数据。");
            return empty;
        }
        catch (Exception e)
        {
            logger.error("获取七牛云容量趋势分析失败", e);
            return AjaxResult.error("获取容量趋势失败，请稍后重试");
        }
    }
}
