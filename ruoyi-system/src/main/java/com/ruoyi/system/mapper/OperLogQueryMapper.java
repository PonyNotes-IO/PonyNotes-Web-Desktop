package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

/**
 * 操作日志查询（后台主库 MySQL 的 sys_oper_log）。
 *
 * RuoYi 的日志切面（LogAspect）把带 @Log 注解的接口写进这张表，
 * 这里只做「按原型 #/oplog 的口径」检索：时间 / 操作人 / 模块 / 操作类型 / 操作内容。
 *
 * 【注意】放在 com.ruoyi.system.mapper，语句 id 不含 xmbj，才会走 MySQL 主库。
 */
public interface OperLogQueryMapper
{
    List<Map<String, Object>> selectOperLogList(@Param("keyword") String keyword,
                                                @Param("title") String title,
                                                @Param("businessType") Integer businessType,
                                                @Param("status") Integer status,
                                                @Param("beginTime") String beginTime,
                                                @Param("endTime") String endTime,
                                                @Param("limit") Integer limit);

    /** 单条明细：审计追溯需要完整入参 / 返回 / 错误信息，列表里做了截断 */
    Map<String, Object> selectOperLogDetail(@Param("operId") Long operId);

    Map<String, Object> selectOperLogStats(@Param("keyword") String keyword,
                                           @Param("title") String title,
                                           @Param("businessType") Integer businessType,
                                           @Param("status") Integer status,
                                           @Param("beginTime") String beginTime,
                                           @Param("endTime") String endTime);

    /** 模块下拉：库里真实出现过的 title */
    List<String> selectTitles();
}
