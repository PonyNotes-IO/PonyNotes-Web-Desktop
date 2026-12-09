package com.ruoyi.web.controller.ponynotes;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.system.mapper.OperLogQueryMapper;

/**
 * 操作日志（对齐后台原型 #/oplog）。
 *
 * 数据直接读 sys_oper_log —— RuoYi 的 LogAspect 在带 @Log 注解的接口上自动落库，
 * 这里只负责按「时间 / 操作人 / 模块 / 操作类型 / 操作内容」检索与导出，不写入。
 *
 * 路径用 /xmbj/oplog，与 RuoYi 原生 /monitor/operlog（管理端监控页）互不影响。
 */
@RestController
@RequestMapping("/xmbj/oplog")
public class OperLogController extends BaseController
{
    @Autowired
    private OperLogQueryMapper operLogQueryMapper;

    @PreAuthorize("@ss.hasPermi('monitor:operlog:query')")
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
                              @RequestParam(required = false) String title,
                              @RequestParam(required = false) Integer businessType,
                              @RequestParam(required = false) Integer status,
                              @RequestParam(required = false) String beginTime,
                              @RequestParam(required = false) String endTime)
    {
        startPage();
        List<Map<String, Object>> rows = operLogQueryMapper.selectOperLogList(
                keyword, title, businessType, status, beginTime, endTime, null);
        return getDataTable(rows);
    }

    @PreAuthorize("@ss.hasPermi('monitor:operlog:query')")
    @GetMapping("/stats")
    public AjaxResult stats(@RequestParam(required = false) String keyword,
                            @RequestParam(required = false) String title,
                            @RequestParam(required = false) Integer businessType,
                            @RequestParam(required = false) Integer status,
                            @RequestParam(required = false) String beginTime,
                            @RequestParam(required = false) String endTime)
    {
        return AjaxResult.success(operLogQueryMapper.selectOperLogStats(
                keyword, title, businessType, status, beginTime, endTime));
    }

    /** 模块下拉：只列库里真实出现过的模块，避免出现查不到数据的死选项 */
    @PreAuthorize("@ss.hasPermi('monitor:operlog:query')")
    @GetMapping("/modules")
    public AjaxResult modules()
    {
        return AjaxResult.success(operLogQueryMapper.selectTitles());
    }

    /** 单条明细：列表只展示清洗后的摘要，审计追溯要看完整入参 / 返回 / 错误信息 */
    @PreAuthorize("@ss.hasPermi('monitor:operlog:query')")
    @GetMapping("/{operId}")
    public AjaxResult detail(@PathVariable("operId") Long operId)
    {
        Map<String, Object> row = operLogQueryMapper.selectOperLogDetail(operId);
        if (row == null)
        {
            return AjaxResult.warn("操作日志不存在或已被清理");
        }
        return AjaxResult.success(row);
    }

    /** 导出当前筛选结果（CSV，最多 5000 行） */
    @Log(title = "操作日志", businessType = BusinessType.EXPORT)
    @PreAuthorize("@ss.hasPermi('monitor:operlog:export')")
    @PostMapping("/export")
    public void export(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String title,
                       @RequestParam(required = false) Integer businessType,
                       @RequestParam(required = false) Integer status,
                       @RequestParam(required = false) String beginTime,
                       @RequestParam(required = false) String endTime,
                       HttpServletResponse response) throws IOException
    {
        List<Map<String, Object>> rows = operLogQueryMapper.selectOperLogList(
                keyword, title, businessType, status, beginTime, endTime, 5000);

        String fileName = URLEncoder.encode("操作日志.csv", "UTF-8").replaceAll("\\+", "%20");
        response.setContentType("text/csv;charset=utf-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + fileName);

        PrintWriter writer = response.getWriter();
        // BOM：Excel 打开中文 CSV 不乱码
        writer.write('\ufeff');
        writer.println("时间,操作人,模块,操作类型,操作内容,状态,IP,耗时(ms)");

        for (Map<String, Object> row : rows)
        {
            writer.println(String.join(",",
                    csv(str(row.get("operTime"))),
                    csv(str(row.get("operName"))),
                    csv(str(row.get("title"))),
                    csv(businessLabel(row.get("businessType"))),
                    csv(operContent(row)),
                    csv(Integer.valueOf(0).equals(intOf(row.get("status"))) ? "成功" : "失败"),
                    csv(str(row.get("operIp"))),
                    csv(str(row.get("costTime")))));
        }
        writer.flush();
    }

    /* ------------------------------ 工具 ------------------------------ */

    private static String str(Object value)
    {
        return value == null ? "" : String.valueOf(value);
    }

    private static Integer intOf(Object value)
    {
        try
        {
            return value == null ? null : Integer.valueOf(String.valueOf(value));
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    /** 操作类型中文：与前端 chip 文案保持一致 */
    private static String businessLabel(Object value)
    {
        Integer type = intOf(value);
        if (type == null)
        {
            return "其它";
        }
        switch (type)
        {
            case 1: return "新增";
            case 2: return "修改";
            case 3: return "删除";
            case 4: return "授权";
            case 5: return "导出";
            case 6: return "导入";
            case 7: return "强退";
            case 8: return "生成代码";
            case 9: return "清空数据";
            default: return "其它";
        }
    }

    /** 操作内容：优先入参，失败时补错误信息 */
    private static String operContent(Map<String, Object> row)
    {
        String param = str(row.get("operParam"));
        if ("{}".equals(param) || "null".equals(param))
        {
            param = "";
        }
        Integer status = intOf(row.get("status"));
        if (status != null && status == 1)
        {
            String err = str(row.get("errorMsg"));
            param = param.isEmpty() ? err : param + "（失败：" + err + "）";
        }
        return param.replaceAll("[\\r\\n]+", " ");
    }

    /** CSV 单元格转义：逗号、引号、换行 */
    private static String csv(String value)
    {
        String text = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + text + "\"";
    }
}
