package com.ruoyi.xmbj.mapper;

import java.util.List;
import com.ruoyi.xmbj.domain.AfQuickNote;

/**
 * 快速笔记Mapper接口
 *
 * 后台只做查询/导出：笔记正文是 App 端生成的编辑器 JSON（data jsonb），
 * 后台无法凭空造出合法结构，写操作一律不开放。
 *
 * @author 张继科
 * @date 2026-01-25
 */
public interface AfQuickNoteMapper
{
    /**
     * 查询快速笔记
     *
     * @param id 快速笔记主键（quick_note_id）
     * @return 快速笔记
     */
    public AfQuickNote selectAfQuickNoteById(String id);

    /**
     * 查询快速笔记列表
     *
     * @param afQuickNote 快速笔记
     * @return 快速笔记集合
     */
    public List<AfQuickNote> selectAfQuickNoteList(AfQuickNote afQuickNote);

    /**
     * 按同样的筛选条件统计条数（导出前做上限判断）
     *
     * @param afQuickNote 快速笔记
     * @return 条数
     */
    public long selectAfQuickNoteCount(AfQuickNote afQuickNote);
}
