<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>快速笔记</h2>
        <p>用户在 App 内随手记下的碎片内容，共 {{ total }} 条</p>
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
              placeholder="用户 UID"
              clearable
              style="width: 180px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="workspaceId">
            <el-input
              v-model="queryParams.workspaceId"
              placeholder="空间 ID"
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
        <el-table-column label="内容" min-width="360">
          <template slot-scope="scope">
            <div class="pn-cell-strong note-line">{{ scope.row.content || '（空笔记）' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="所属用户" width="190">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ scope.row.uid || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="空间" width="180">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ shortId(scope.row.workspaceId) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.createdAt) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.updatedAt) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="right">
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

    <el-drawer title="笔记内容" :visible.sync="detailOpen" direction="rtl" size="520px" append-to-body>
      <div class="pn-detail">
        <div class="pn-detail-meta">
          <span>用户 {{ detail.uid || '—' }}</span>
          <span class="dot">·</span>
          <span>{{ parseTime(detail.createdAt) || '—' }}</span>
        </div>
        <div class="pn-detail-block" style="margin-top: 16px">
          <div class="pn-detail-label">空间</div>
          <div class="pn-detail-value">{{ detail.workspaceId || '—' }}</div>
        </div>
        <div class="pn-detail-label" style="margin-top: 16px">正文（{{ (detail.content || '').length }} 字）</div>
        <el-input
          type="textarea"
          :rows="16"
          readonly
          :value="detail.content"
          placeholder="（空笔记）"
        />
      </div>
    </el-drawer>
  </div>
</template>

<script>
import { listNote } from "@/api/xmbj/note"

export default {
  name: "Note",
  data() {
    return {
      loading: true,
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
    handleDetail(row) {
      this.detail = row
      this.detailOpen = true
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
      this.download('xmbj/note/export', {
        ...this.addDateRange(this.queryParams, this.dateRange)
      }, `quick_note_${new Date().getTime()}.xlsx`)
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

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;
}
</style>
