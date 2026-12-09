<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>快速笔记</h2>
        <p>
          用户在 App 内随手记下的碎片内容，后台只读
          <span class="pn-updated">数据来源：af_quick_note（data jsonb）· 共 {{ total }} 条</span>
        </p>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="content">
            <el-input
              v-model="queryParams.content"
              placeholder="搜索笔记内容"
              clearable
              style="width: 220px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="uid">
            <el-input
              v-model="queryParams.uid"
              placeholder="用户 UID（纯数字）"
              clearable
              style="width: 180px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="workspaceId">
            <el-input
              v-model="queryParams.workspaceId"
              placeholder="空间 ID（36 位 uuid）"
              clearable
              style="width: 260px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item>
            <el-date-picker
              v-model="dateRange"
              size="small"
              style="width: 240px"
              value-format="yyyy-MM-dd"
              type="daterange"
              range-separator="-"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['xmbj:note:export']"
        >导出</el-button>
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="noteList">
        <el-table-column label="内容" min-width="340">
          <template slot-scope="scope">
            <div
              :class="['pn-cell-strong', 'note-line', { 'is-empty': !scope.row.content }]"
            >{{ scope.row.content || '（空笔记，或只有非文本内容）' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="所属用户" width="200" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.ownerName || '未命名用户' }}</span>
                <span class="pn-cell-sub">
                  {{ maskPhone(scope.row.phone) || '无手机号' }} · {{ scope.row.uid || '—' }}
                </span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="空间" width="190" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.workspaceName || '未命名空间' }}</span>
                <span class="pn-cell-sub mono">{{ shortId(scope.row.workspaceId) }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="段落" width="80" align="center">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.blockCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="150">
          <template slot-scope="scope">
            <span class="pn-cell-sub mono">{{ scope.row.updatedAt || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span class="pn-op" @click="handleDetail(scope.row)">查看</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无快速笔记</div>
        </template>
      </el-table>

      <div class="pn-pager">
        <pagination
          v-show="total > 0"
          :total="total"
          :page.sync="queryParams.pageNum"
          :limit.sync="queryParams.pageSize"
          @pagination="getList"
        />
      </div>
    </div>

    <el-drawer title="笔记内容" :visible.sync="detailOpen" direction="rtl" size="560px" append-to-body>
      <div class="pn-detail" v-loading="detailLoading">
        <div class="pn-detail-meta">
          <span>{{ detail.ownerName || '未命名用户' }}</span>
          <span class="dot">·</span>
          <span>{{ maskPhone(detail.phone) || '无手机号' }}</span>
          <span class="dot">·</span>
          <span>UID {{ detail.uid || '—' }}</span>
        </div>
        <div class="detail-grid">
          <div class="pn-detail-item">
            <span class="pn-detail-label">空间</span>
            <span class="pn-detail-value">
              {{ detail.workspaceName || '未命名空间' }}
              <em class="mono">{{ detail.workspaceId || '—' }}</em>
            </span>
          </div>
          <div class="pn-detail-item">
            <span class="pn-detail-label">段落 / 字数</span>
            <span class="pn-detail-value">{{ detail.blockCount || 0 }} 段 · {{ (detail.content || '').length }} 字</span>
          </div>
          <div class="pn-detail-item">
            <span class="pn-detail-label">创建时间</span>
            <span class="pn-detail-value mono">{{ detail.createdAt || '—' }}</span>
          </div>
          <div class="pn-detail-item">
            <span class="pn-detail-label">更新时间</span>
            <span class="pn-detail-value mono">{{ detail.updatedAt || '—' }}</span>
          </div>
          <div class="pn-detail-item">
            <span class="pn-detail-label">笔记 ID</span>
            <span class="pn-detail-value mono">{{ detail.id || '—' }}</span>
          </div>
        </div>

        <div class="pn-detail-label" style="margin-top: 18px">正文</div>
        <el-input
          type="textarea"
          :rows="12"
          readonly
          :value="detail.content"
          placeholder="（空笔记，或只有非文本内容）"
        />

        <div class="pn-detail-label" style="margin-top: 18px">
          原始 data（App 落库的编辑器 JSON，只读）
        </div>
        <el-input
          class="raw-json"
          type="textarea"
          :rows="10"
          readonly
          :value="detail.rawData"
          placeholder="—"
        />
        <p class="pn-hint">
          正文由 data 中所有 insert 文本按顺序拼接得到；图片、表格等非文本块不会出现在正文里，可看下方原始 JSON。
        </p>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { listNote, getNote } from "@/api/xmbj/note"

export default {
  name: "Note",
  data() {
    return {
      loading: true,
      detailLoading: false,
      showSearch: true,
      total: 0,
      noteList: [],
      dateRange: [],
      detailOpen: false,
      detail: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        uid: null,
        workspaceId: null,
        content: null
      }
    }
  },
  created() {
    // 从空间页点「快速笔记」进来时带 workspaceId
    const workspaceId = this.$route.query.workspaceId
    if (workspaceId) {
      this.queryParams.workspaceId = workspaceId
    }
    this.getList()
  },
  methods: {
    getList() {
      this.loading = true
      listNote(this.addDateRange(this.queryParams, this.dateRange)).then(response => {
        this.noteList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    shortId(id) {
      if (!id) return '—'
      return id.length > 12 ? id.slice(0, 8) + '…' : id
    },
    maskPhone(phone) {
      if (!phone) return ''
      return String(phone).replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2')
    },
    handleDetail(row) {
      // 列表不带 rawData，明细单独查一次
      this.detail = row
      this.detailOpen = true
      this.detailLoading = true
      getNote(row.id).then(res => {
        this.detail = res.data || row
        this.detailLoading = false
      }).catch(() => {
        this.detailLoading = false
      })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.dateRange = []
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleExport() {
      this.$modal.confirm('单次最多导出 5000 条，超限会提示缩小范围。继续导出？').then(() => {
        return this.download('xmbj/note/export', {
          ...this.addDateRange(this.queryParams, this.dateRange)
        }, `quick_note_${new Date().getTime()}.xlsx`)
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.note-line {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.55;
  white-space: pre-wrap;
}

.note-line.is-empty {
  color: var(--muted-light);
  font-weight: 400;
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: var(--muted-light);
}

.cell-user {
  display: flex;
  align-items: center;
  gap: 8px;
  line-height: 1.4;
}

.cell-user .info {
  display: flex;
  flex-direction: column;
}

.detail-grid {
  margin-top: 14px;
}

.pn-detail-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 7px 0;
  border-bottom: 1px dashed var(--line-soft);

  .pn-detail-label {
    width: 92px;
    flex: 0 0 92px;
    margin-bottom: 0;
  }
}

.pn-detail-value em {
  display: block;
  font-style: normal;
  font-size: 12px;
  color: var(--muted-light);
}

.mono {
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
}

.pn-hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--muted-light);
  line-height: 1.6;
}

.raw-json ::v-deep textarea {
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-sub);
  background: var(--line-soft);
}
</style>
