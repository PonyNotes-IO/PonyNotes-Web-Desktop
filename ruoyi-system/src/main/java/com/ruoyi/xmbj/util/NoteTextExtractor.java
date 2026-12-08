package com.ruoyi.xmbj.util;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 发布笔记正文提取工具。
 *
 * <p>af_published_collab.blob 存的是 appflowy-cloud 序列化后的文档结构（protobuf 风格二进制，
 * 未做压缩），正文文本以明文 UTF-8 内嵌在字节流中，夹杂着 blocks / text_map 之类的结构关键字。
 * 这里采用"扫描合法 UTF-8 片段 + 过滤结构关键字"的方式还原可读文本，用于内容安全审核。
 *
 * <p>注意：这是尽力而为的提取，不保证与客户端渲染结果逐字一致，但足以覆盖审核场景。
 */
public class NoteTextExtractor
{
    /** AppFlowy 文档结构里的字段名，属于噪声，不应参与审核 */
    private static final Set<String> STRUCT_KEYS = new HashSet<>(Arrays.asList(
            "document", "blocks", "children_map", "text_map", "page_id", "data", "type", "id",
            "attributes", "delta", "insert", "text", "rows", "columns", "cells", "meta",
            "children", "parent", "block_id", "field_type", "created_at", "updated_at",
            "database_id", "view_id", "workspace_id", "row_orders", "field_orders", "filters",
            "sorts", "group_orders", "layout", "icon", "cover", "collapsed", "level"
    ));

    /** 单段有效文本的最小长度，低于该长度多半是结构碎片 */
    private static final int MIN_RUN_LEN = 4;

    /** UUID / 随机标识的判定 */
    private static final java.util.regex.Pattern UUID_PATTERN = java.util.regex.Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /** 形如 GWMzaC41sp 的随机短 ID */
    private static final java.util.regex.Pattern RANDOM_ID_PATTERN = java.util.regex.Pattern.compile(
            "^[A-Za-z0-9_-]{6,32}$");

    private NoteTextExtractor()
    {
    }

    /**
     * 从二进制 blob 中提取可读正文。
     *
     * @param blob   文档二进制
     * @param maxLen 最大返回字符数（阿里云文本审核单次建议不超过 1 万字符）
     * @return 拼接后的正文，无内容时返回空串
     */
    public static String extract(byte[] blob, int maxLen)
    {
        if (blob == null || blob.length == 0 || maxLen <= 0)
        {
            return "";
        }

        StringBuilder result = new StringBuilder(Math.min(maxLen, 4096));
        StringBuilder run = new StringBuilder();
        int i = 0;
        int n = blob.length;

        while (i < n)
        {
            int consumed = appendChar(blob, i, n, run);
            if (consumed > 0)
            {
                i += consumed;
                continue;
            }

            // 遇到非法字节，结算当前片段
            flushRun(run, result, maxLen);
            run.setLength(0);
            i++;
        }
        flushRun(run, result, maxLen);

        return result.toString();
    }

    /**
     * 尝试从 pos 处解析一个 UTF-8 字符并追加到 run。
     *
     * @return 消耗的字节数；0 表示该位置不是合法可读字符
     */
    private static int appendChar(byte[] b, int pos, int n, StringBuilder run)
    {
        int c = b[pos] & 0xFF;

        // ASCII 可见字符 + 换行 + 制表符
        if (c < 0x80)
        {
            if ((c >= 0x20 && c != 0x7F) || c == '\n' || c == '\t')
            {
                run.append((char) c);
                return 1;
            }
            return 0;
        }

        int len;
        int min;
        int codePoint;
        if (c >= 0xC2 && c <= 0xDF)
        {
            len = 2;
            min = 0x80;
            codePoint = c & 0x1F;
        }
        else if (c >= 0xE0 && c <= 0xEF)
        {
            len = 3;
            min = 0x800;
            codePoint = c & 0x0F;
        }
        else if (c >= 0xF0 && c <= 0xF4)
        {
            len = 4;
            min = 0x10000;
            codePoint = c & 0x07;
        }
        else
        {
            return 0;
        }

        if (pos + len > n)
        {
            return 0;
        }
        for (int k = 1; k < len; k++)
        {
            int cc = b[pos + k] & 0xFF;
            if ((cc & 0xC0) != 0x80)
            {
                return 0;
            }
            codePoint = (codePoint << 6) | (cc & 0x3F);
        }
        // 拒绝过长编码与代理区，避免把随机二进制误解码成乱码
        if (codePoint < min || (codePoint >= 0xD800 && codePoint <= 0xDFFF) || codePoint > 0x10FFFF)
        {
            return 0;
        }

        run.appendCodePoint(codePoint);
        return len;
    }

    private static void flushRun(StringBuilder run, StringBuilder result, int maxLen)
    {
        if (run.length() < MIN_RUN_LEN)
        {
            return;
        }
        String s = run.toString().trim();
        if (!isMeaningful(s))
        {
            return;
        }
        if (result.length() + s.length() + 1 > maxLen)
        {
            int remain = maxLen - result.length();
            if (remain > 0)
            {
                result.append(s, 0, Math.min(remain, s.length()));
            }
            return;
        }
        result.append(s).append('\n');
    }

    /**
     * 判断一段文本是否值得送去审核。
     *
     * <p>文档二进制里混杂大量 UUID、块 ID、字段名等结构碎片，这些既不是正文也没有审核价值，
     * 直接送审只会增加噪声和调用成本。判定策略：
     * <ul>
     *   <li>含中文的一律保留（正文基本是中文）</li>
     *   <li>纯 ASCII 的需要足够长且有空格分隔，才认为是句子</li>
     *   <li>UUID、随机短 ID、结构关键字一律丢弃</li>
     * </ul>
     */
    private static boolean isMeaningful(String s)
    {
        if (s.length() < MIN_RUN_LEN)
        {
            return false;
        }
        String lower = s.toLowerCase();
        if (STRUCT_KEYS.contains(lower) || UUID_PATTERN.matcher(s).matches())
        {
            return false;
        }

        int cjk = 0;
        int spaces = 0;
        for (int i = 0; i < s.length(); i++)
        {
            char ch = s.charAt(i);
            if (ch >= 0x4E00 && ch <= 0x9FFF)
            {
                cjk++;
            }
            else if (ch == ' ')
            {
                spaces++;
            }
        }

        // 含中文：正文，保留
        if (cjk > 0)
        {
            return true;
        }

        // 纯 ASCII 且整体是"随机标识"形态，丢弃
        if (RANDOM_ID_PATTERN.matcher(s).matches() && spaces == 0)
        {
            return false;
        }

        // 纯英文句子：要有空格分词，且足够长
        return spaces >= 2 && s.length() >= 12;
    }
}
