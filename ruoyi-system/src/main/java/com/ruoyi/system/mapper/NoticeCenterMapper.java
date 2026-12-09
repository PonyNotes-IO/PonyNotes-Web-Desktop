package com.ruoyi.system.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Param;

/**
 * 系统通知（后台主库 MySQL 的 sys_notice）。
 *
 * 在 RuoYi 原生公告表上扩了几列，用来表达原型 #/notices 的信息：
 *   notice_kind   通知类型 system 系统公告 / version 版本更新 / promo 营销活动 / maintain 维护通知
 *   position      展示位置 popup_msg 弹窗+消息中心 / banner 顶部横幅 / msg 消息中心列表 / popup 弹窗通知
 *   target        推送对象 all 全部用户 / member 会员用户 / non_member 非会员用户
 *   publish_state 发布状态 draft 草稿 / published 已发布 / offline 已下线
 *   read_rate     阅读率（APP 端回填，后台只读展示）
 *   publish_time  发布时间
 *   summary       列表摘要
 *
 * 【注意】必须放在 com.ruoyi.system.mapper：DynamicDataSourceInterceptor 按语句 id 是否含
 * xmbj 切库，sys_notice 在 MySQL 主库，放到 xmbj 包下会被打到 PostgreSQL。
 */
public interface NoticeCenterMapper
{
    /** 通知列表：标题 / 摘要 / 类型 / 位置 / 对象 / 状态 / 阅读率 / 发布时间 */
    List<Map<String, Object>> selectNoticeList(@Param("keyword") String keyword,
                                               @Param("state") String state,
                                               @Param("kind") String kind);

    /** 概览：总数 / 已发布 / 草稿 / 已下线 / 平均阅读率 */
    Map<String, Object> selectNoticeStats(@Param("keyword") String keyword,
                                          @Param("state") String state,
                                          @Param("kind") String kind);

    /** 详情：编辑弹窗回填正文 */
    Map<String, Object> selectNoticeById(@Param("noticeId") Long noticeId);

    int insertNotice(Map<String, Object> notice);

    int updateNotice(Map<String, Object> notice);

    /** 发布：置为已发布并记录发布时间（重复发布不覆盖首次发布时间） */
    int publishNotice(@Param("noticeId") Long noticeId);

    /** 下线 */
    int offlineNotice(@Param("noticeId") Long noticeId);

    int deleteNotice(@Param("noticeId") Long noticeId);
}
