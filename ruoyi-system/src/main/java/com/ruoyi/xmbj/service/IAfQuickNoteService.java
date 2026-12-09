package com.ruoyi.xmbj.service;

import java.util.List;
import com.ruoyi.xmbj.domain.AfQuickNote;

/**
 * 快速笔记Service接口
 *
 * @author 张继科
 * @date 2026-01-25
 */
public interface IAfQuickNoteService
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
     * 按同样的筛选条件统计条数
     *
     * @param afQuickNote 快速笔记
     * @return 条数
     */
    public long selectAfQuickNoteCount(AfQuickNote afQuickNote);
}
