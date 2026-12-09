package com.ruoyi.web.controller.tool;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.web.model.ParseRequest;
import com.ruoyi.web.service.DocParseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文档解析（对接阿里云 DocMind，按次计费）。
 *
 * 注意：这两个接口在全仓没有任何调用方（App 端走的是 /api/** 自己的通道），
 * 之前被写进 SecurityConfig 的 permitAll，等于匿名可调付费 OCR 并按 taskId 读他人解析结果。
 * 现已移出白名单，并限制为超管，避免被当成免费 OCR 网关刷。
 */
@RestController
@RequestMapping("/tool/docParse")
public class DocParseController {
    @Autowired
    private DocParseService docParseService;

    @PreAuthorize("@ss.hasRole('admin')")
    @RequestMapping(value = "parse",method = RequestMethod.POST)
    public AjaxResult parse(ParseRequest request) {
        return AjaxResult.success(() -> docParseService.parsePdf(request));
    }

    @PreAuthorize("@ss.hasRole('admin')")
    @RequestMapping(value = "content/{taskId}",method = {RequestMethod.POST,RequestMethod.GET})
    public AjaxResult content(@PathVariable String taskId) {
        return AjaxResult.success(() -> docParseService.content(taskId));
    }
}
