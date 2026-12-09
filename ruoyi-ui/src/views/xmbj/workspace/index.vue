<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>空间</h2>
        <p>用户创建的协作空间与内容容器 · 后台只读（数据来源 af_workspace）</p>
      </div>
      <div class="pn-ops">
        <el-button
          size="mini"
          icon="el-icon-download"
          @click="handleExport"
          v-hasPermi="['xmbj:workspace:export']"
        >导出</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">空间总数</div>
        <div class="pn-kpi-val">{{ stats.spaceTotal || 0 }}<small>个</small></div>
        <div class="pn-kpi-trend">已删除 {{ stats.deletedCount || 0 }} 个不计入</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">多人空间</div>
        <div class="pn-kpi-val">{{ stats.multiMemberCount || 0 }}<small>个</small></div>
        <div class="pn-kpi-trend">成员 ≥ 2 人</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">仅一人空间</div>
        <div class="pn-kpi-val">{{ singleCount }}<small>个</small></div>
        <div class="pn-kpi-trend">仅创建者自己</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">已初始化</div>
        <div class="pn-kpi-val">{{ stats.initializedCount || 0 }}<small>个</small></div>
        <div class="pn-kpi-trend">未初始化 {{ stats.uninitializedCount || 0 }} 个</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-toolbar">
        <el-form :model="queryParams" ref="queryForm" size="small" :inline="true" v-show="showSearch" @submit.native.prevent>
          <el-form-item prop="workspaceName">
            <el-input
              v-model="queryParams.workspaceName"
              placeholder="空间名称"
              clearable
              style="width: 180px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="ownerUid">
            <el-input
              v-model="queryParams.ownerUid"
              placeholder="所有者 UID"
              clearable
              style="width: 190px"
              @keyup.enter.native="handleQuery"
            />
          </el-form-item>
          <el-form-item prop="memberScope">
            <el-select v-model="queryParams.memberScope" placeholder="成员规模" clearable style="width: 140px">
              <el-option label="多人协作" value="multi" />
              <el-option label="仅一人" value="single" />
            </el-select>
          </el-form-item>
          <el-form-item prop="isInitialized">
            <el-select v-model="queryParams.isInitialized" placeholder="初始化状态" clearable style="width: 140px">
              <el-option label="未初始化" :value="0" />
              <el-option label="已初始化" :value="1" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" icon="el-icon-search" size="mini" @click="handleQuery">搜索</el-button>
            <el-button icon="el-icon-refresh" size="mini" @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="pn-toolbar-spacer" />
        <right-toolbar :showSearch.sync="showSearch" @queryTable="getList" />
      </div>

      <el-table v-loading="loading" :data="workspaceList">
        <el-table-column label="空间" min-width="240">
          <template slot-scope="scope">
            <div class="ws-name">
              <el-image v-if="scope.row.icon" :src="scope.row.icon" class="ws-icon" fit="cover" />
              <div>
                <div class="pn-cell-strong">{{ scope.row.workspaceName || '未命名空间' }}</div>
                <div class="pn-cell-sub">{{ shortId(scope.row.workspaceId) }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="所有者" width="240">
          <template slot-scope="scope">
            <div class="cell-user">
              <div class="info">
                <span class="pn-cell-strong">{{ scope.row.ownerName || '未知用户' }}</span>
                <span class="pn-cell-sub one-line">
                  {{ maskPhone(scope.row.ownerPhone) || '无手机号' }} · {{ scope.row.ownerUid }}
                </span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="成员" width="130">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.memberCount > 1 ? 'is-blue' : 'is-gray'">
              {{ scope.row.memberCount > 1 ? '多人 ' + scope.row.memberCount + ' 人' : '仅创建者' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="初始化" width="120">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.isInitialized === 1 ? 'is-green' : 'is-orange'">
              {{ scope.row.isInitialized === 1 ? '已初始化' : '未初始化' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template slot-scope="scope">
            <span class="pn-cell-sub">{{ parseTime(scope.row.createdAt) || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template slot-scope="scope">
            <span class="pn-chip" :class="scope.row.deletedAt ? 'is-red' : 'is-green'">
              {{ scope.row.deletedAt ? '已删除' : '正常' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" align="right">
          <template slot-scope="scope">
            <div class="pn-ops" style="justify-content: flex-end">
              <span
                v-if="!scope.row.deletedAt"
                class="pn-op"
                @click="handleViewNote(scope.row)"
                v-hasPermi="['xmbj:note:list']"
              >快速笔记</span>
              <span v-else class="pn-op is-muted">已删除</span>
            </div>
          </template>
        </el-table-column>
        <template slot="empty">
          <div class="pn-empty">暂无空间数据</div>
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
  </div>
</template>

<script>
import { listWorkspace, getWorkspaceStats } from "@/api/xmbj/workspace"

export default {
  name: "Workspace",
  data() {
    return {
      loading: true,
      showSearch: true,
      total: 0,
      workspaceList: [],
      stats: {},
      queryParams: {
        pageNum: 1,
        pageSize: 10,
        workspaceName: null,
        ownerUid: null,
        memberScope: null,
        isInitialized: null
      }
    }
  },
  computed: {
    // 汇总接口给的是未删除口径，直接相减即可得到「仅创建者一人」的空间数
    singleCount() {
      const total = Number(this.stats.spaceTotal || 0)
      const multi = Number(this.stats.multiMemberCount || 0)
      return Math.max(total - multi, 0)
    }
  },
  created() {
    this.getList()
    this.getStats()
  },
  methods: {
    getList() {
      this.loading = true
      listWorkspace(this.queryParams).then(response => {
        this.workspaceList = response.rows
        this.total = response.total
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getStats() {
      getWorkspaceStats().then(response => {
        this.stats = response.data || {}
      }).catch(() => {})
    },
    shortId(id) {
      if (!id) return '—'
      return id.length > 12 ? id.slice(0, 8) + '…' : id
    },
    maskPhone(phone) {
      if (!phone) return ''
      return phone.length === 11 ? phone.slice(0, 3) + '****' + phone.slice(7) : phone
    },
    handleViewNote(row) {
      this.$router.push({
        path: '/doc/note',
        query: {
          workspaceId: row.workspaceId
        }
      })
    },
    handleQuery() {
      this.queryParams.pageNum = 1
      this.getList()
    },
    resetQuery() {
      this.resetForm("queryForm")
      this.handleQuery()
    },
    handleExport() {
      this.download('xmbj/workspace/export', {
        ...this.queryParams
      }, `workspace_${new Date().getTime()}.xlsx`)
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.ws-name {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ws-icon {
  width: 28px;
  height: 28px;
  border-radius: 7px;
  flex: 0 0 auto;
}

.pn-empty {
  padding: 30px 0;
  font-size: 13px;
  color: #a9b3c5;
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
  min-width: 0;
}

/* 手机号 + UID 拼起来较长，单行省略，避免在列里折成两行 */
.one-line {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
