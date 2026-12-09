<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>存储监控</h2>
        <p>对象存储的容量与文件分布，容量接近配额上限时上传会失败</p>
      </div>
      <div class="pn-head-ops">
        <span class="pn-updated" v-if="storageInfo.lastUpdateTime">更新于 {{ storageInfo.lastUpdateTime }}</span>
        <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="refresh">刷新</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>已用容量</span>
          <span class="pn-chip is-blue">{{ storageInfo.fileCount || 0 }} 个文件</span>
        </div>
        <div class="pn-kpi-val">{{ formatSize(storageInfo.spaceSize) }}</div>
        <div class="pn-bar">
          <div class="pn-bar-inner" :class="usageBarClass" :style="{ width: usageBarWidth }"></div>
        </div>
        <div class="pn-kpi-trend" v-if="hasQuota">剩余 {{ formatSize(storageInfo.remainingCapacity) }}</div>
        <div class="pn-kpi-trend" v-else>未配置桶配额，无法计算剩余容量</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>配额利用率</span>
          <span class="pn-chip" :class="usageChipClass">{{ usageChipText }}</span>
        </div>
        <div class="pn-kpi-val">
          <template v-if="hasQuota">{{ usageRateText }}<small>%</small></template>
          <template v-else>—</template>
        </div>
        <div class="pn-kpi-trend" v-if="hasQuota">配额 {{ formatSize(storageInfo.totalCapacity) }}</div>
        <div class="pn-kpi-trend" v-else>在配置中填 qiniu.total-capacity 后才会显示</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>平均文件大小</span>
          <span class="pn-chip is-gray">抽样 {{ sampledCount }} 个</span>
        </div>
        <div class="pn-kpi-val">{{ formatSize(avgFileSize) }}</div>
        <div class="pn-kpi-trend">按已用容量 / 文件总数估算</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>存储桶</span>
          <span class="pn-chip is-gray">七牛云</span>
        </div>
        <div class="pn-kpi-val bucket-name">{{ storageInfo.bucket || '—' }}</div>
        <div class="pn-kpi-trend">{{ storageInfo.domain || '—' }}</div>
      </div>
    </div>

    <div class="pn-grid-2">
      <div class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>文件类型分布</h3>
            <p>按 MIME 主类型归并。仅统计下方已加载的 {{ sampledCount }} 个对象，与上方「已用容量」的全量口径不同</p>
          </div>
        </div>
        <div ref="typeChart" class="chart-box" v-show="typeStats.length"></div>
        <div class="pn-empty" v-show="!typeStats.length">暂无文件数据</div>
      </div>

      <div class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>目录占用 Top 6</h3>
            <p>按对象键的首级目录聚合，同样只基于已加载的 {{ sampledCount }} 个对象</p>
          </div>
        </div>
        <div ref="dirChart" class="chart-box" v-show="dirStats.length"></div>
        <div class="pn-empty" v-show="!dirStats.length">暂无目录数据</div>
      </div>
    </div>

    <div class="pn-card" style="margin-top: 16px">
      <div class="pn-card-head">
        <div>
          <h3>最近上传</h3>
          <p>按上传时间倒序，最多展示 10 条</p>
        </div>
        <span class="pn-chip is-blue">已加载 {{ fileList.length }} 个对象</span>
      </div>
      <el-table :data="recentFiles" size="small" v-if="recentFiles.length">
        <el-table-column label="文件名" min-width="240" show-overflow-tooltip>
          <template slot-scope="scope">
            <div class="pn-cell-strong">{{ baseName(scope.row.key) }}</div>
            <div class="pn-cell-sub">{{ dirName(scope.row.key) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template slot-scope="scope">
            <span class="pn-chip" :class="typeChipClass(scope.row.mimeType)">{{ typeLabel(scope.row.mimeType) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="大小" width="110">
          <template slot-scope="scope">{{ formatSize(scope.row.fsize) }}</template>
        </el-table-column>
        <el-table-column label="上传时间" width="170">
          <template slot-scope="scope">{{ formatTime(scope.row.putTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" align="right">
          <template slot-scope="scope">
            <span class="pn-ops">
              <span class="pn-op" @click="openFile(scope.row)">打开</span>
              <span class="pn-op" @click="copyLink(scope.row)">复制链接</span>
            </span>
          </template>
        </el-table-column>
      </el-table>
      <div class="pn-empty" v-else>暂无文件</div>
    </div>
  </div>
</template>

<script>
import * as echarts from "echarts"
import { getStorageInfo, listFiles } from "@/api/system/qiniu"

const TYPE_MAP = {
  image: { label: "图片", color: "#2f6bff", chip: "is-blue" },
  video: { label: "视频", color: "#d9550f", chip: "is-orange" },
  audio: { label: "音频", color: "#0f9d58", chip: "is-green" },
  text: { label: "文本", color: "#6b7688", chip: "is-gray" },
  application: { label: "文档/二进制", color: "#8a94a6", chip: "is-gray" }
}
const OTHER_COLOR = "#c3cbd9"

export default {
  name: "Qiniu",
  data() {
    return {
      loading: false,
      storageInfo: {
        totalCapacity: 0,
        spaceSize: 0,
        remainingCapacity: 0,
        usageRate: 0,
        fileCount: 0,
        bucket: "",
        domain: "",
        lastUpdateTime: ""
      },
      fileList: [],
      typeChart: null,
      dirChart: null,
      resizeHandler: null
    }
  },
  computed: {
    // 后端未配置 qiniu.total-capacity 时，totalCapacity / usageRate 会返回 null，
    // 此时不应再拿假配额算「充足 / 偏高」，直接显示未配置
    hasQuota() {
      return this.storageInfo.totalCapacity != null && Number(this.storageInfo.totalCapacity) > 0
    },
    usagePercent() {
      if (!this.hasQuota) return 0
      const rate = Number(this.storageInfo.usageRate) || 0
      return Math.min(Math.max(rate, 0), 100)
    },
    usageRateText() {
      if (!this.hasQuota) return "—"
      const rate = Number(this.storageInfo.usageRate) || 0
      if (rate > 0 && rate < 0.01) return "<0.01"
      return rate.toFixed(2)
    },
    usageChipClass() {
      if (!this.hasQuota) return "is-gray"
      if (this.usagePercent >= 80) return "is-red"
      if (this.usagePercent >= 60) return "is-orange"
      return "is-green"
    },
    usageChipText() {
      if (!this.hasQuota) return "未配置"
      if (this.usagePercent >= 80) return "偏高"
      if (this.usagePercent >= 60) return "关注"
      return "充足"
    },
    usageBarClass() {
      if (!this.hasQuota) return ""
      if (this.usagePercent >= 80) return "is-danger"
      if (this.usagePercent >= 60) return "is-warn"
      return ""
    },
    // 用量极低时保留最小可见宽度，避免进度条看起来像一条分割线
    usageBarWidth() {
      if (!this.hasQuota) return "0%"
      const p = this.usagePercent
      return (p < 2 ? 2 : p) + "%"
    },
    sampledCount() {
      return this.fileList.length
    },
    totalSampledSize() {
      return this.fileList.reduce((sum, f) => sum + (Number(f.fsize) || 0), 0)
    },
    avgFileSize() {
      const count = Number(this.storageInfo.fileCount) || 0
      const size = Number(this.storageInfo.spaceSize) || 0
      if (!count) return 0
      return Math.round(size / count)
    },
    typeStats() {
      const map = {}
      this.fileList.forEach(f => {
        const key = this.typeKey(f.mimeType)
        if (!map[key]) map[key] = { name: TYPE_MAP[key] ? TYPE_MAP[key].label : "其他", value: 0, count: 0 }
        map[key].value += Number(f.fsize) || 0
        map[key].count += 1
      })
      return Object.values(map).sort((a, b) => b.value - a.value)
    },
    dirStats() {
      const map = {}
      this.fileList.forEach(f => {
        const dir = this.dirName(f.key)
        if (!map[dir]) map[dir] = { name: dir, value: 0, count: 0 }
        map[dir].value += Number(f.fsize) || 0
        map[dir].count += 1
      })
      return Object.values(map).sort((a, b) => b.value - a.value).slice(0, 6)
    },
    recentFiles() {
      return this.fileList
        .slice()
        .sort((a, b) => (Number(b.putTime) || 0) - (Number(a.putTime) || 0))
        .slice(0, 10)
    }
  },
  created() {
    this.refresh()
  },
  beforeDestroy() {
    if (this.resizeHandler) window.removeEventListener("resize", this.resizeHandler)
    if (this.typeChart) this.typeChart.dispose()
    if (this.dirChart) this.dirChart.dispose()
  },
  methods: {
    refresh() {
      this.getStorageInfo()
      this.getFileList()
    },
    getStorageInfo() {
      this.loading = true
      getStorageInfo().then(response => {
        this.storageInfo = response.data || this.storageInfo
        this.loading = false
      }).catch(() => {
        this.loading = false
      })
    },
    getFileList() {
      listFiles({ limit: 1000 }).then(response => {
        this.fileList = (response && response.rows) || []
        this.$nextTick(() => {
          this.renderTypeChart()
          this.renderDirChart()
        })
      }).catch(() => {
        this.fileList = []
      })
    },
    renderTypeChart() {
      if (!this.typeStats.length || !this.$refs.typeChart) return
      if (this.typeChart) this.typeChart.dispose()
      this.typeChart = echarts.init(this.$refs.typeChart)
      const palette = ["#2f6bff", "#d9550f", "#0f9d58", "#6b7688", "#8a94a6", OTHER_COLOR]
      this.typeChart.setOption({
        tooltip: {
          trigger: "item",
          formatter: p => p.name + "：" + this.formatSize(p.value) + "（" + p.percent + "%）"
        },
        legend: { bottom: 4, itemWidth: 8, itemHeight: 8, textStyle: { color: "#77839a", fontSize: 12 } },
        series: [{
          type: "pie",
          radius: ["48%", "72%"],
          center: ["50%", "44%"],
          itemStyle: { borderColor: "#fff", borderWidth: 2 },
          label: {
            show: true,
            position: "center",
            formatter: () => this.formatSize(this.totalSampledSize) + "\n共 " + this.sampledCount + " 个文件",
            fontSize: 15,
            fontWeight: 700,
            color: "#1b2437",
            lineHeight: 24
          },
          emphasis: { label: { fontSize: 15 } },
          labelLine: { show: false },
          data: this.typeStats.map((item, idx) => ({
            name: item.name,
            value: item.value,
            itemStyle: { color: palette[idx % palette.length] }
          }))
        }]
      })
      this.bindResize()
    },
    renderDirChart() {
      if (!this.dirStats.length || !this.$refs.dirChart) return
      if (this.dirChart) this.dirChart.dispose()
      this.dirChart = echarts.init(this.$refs.dirChart)
      const data = this.dirStats.slice().sort((a, b) => a.value - b.value)
      this.dirChart.setOption({
        grid: { left: 8, right: 64, top: 12, bottom: 8, containLabel: true },
        tooltip: {
          trigger: "axis",
          axisPointer: { type: "shadow" },
          formatter: params => params[0].name + "：" + this.formatSize(params[0].value)
        },
        xAxis: {
          type: "value",
          axisLine: { show: false },
          axisTick: { show: false },
          splitLine: { lineStyle: { color: "#f0f3f8" } },
          axisLabel: { color: "#77839a", fontSize: 11, formatter: v => this.formatSize(v) }
        },
        yAxis: {
          type: "category",
          data: data.map(d => d.name),
          axisLine: { show: false },
          axisTick: { show: false },
          axisLabel: { color: "#3a4761", fontSize: 12 }
        },
        series: [{
          type: "bar",
          data: data.map(d => d.value),
          barWidth: 12,
          itemStyle: { color: "#2f6bff", borderRadius: [0, 6, 6, 0] },
          label: {
            show: true,
            position: "right",
            color: "#77839a",
            fontSize: 11,
            formatter: p => this.formatSize(p.value)
          }
        }]
      })
      this.bindResize()
    },
    bindResize() {
      if (this.resizeHandler) return
      this.resizeHandler = () => {
        if (this.typeChart) this.typeChart.resize()
        if (this.dirChart) this.dirChart.resize()
      }
      window.addEventListener("resize", this.resizeHandler)
    },
    typeKey(mimeType) {
      if (!mimeType) return "other"
      const main = String(mimeType).split("/")[0]
      return TYPE_MAP[main] ? main : "other"
    },
    typeLabel(mimeType) {
      const key = this.typeKey(mimeType)
      return TYPE_MAP[key] ? TYPE_MAP[key].label : "其他"
    },
    typeChipClass(mimeType) {
      const key = this.typeKey(mimeType)
      return TYPE_MAP[key] ? TYPE_MAP[key].chip : "is-gray"
    },
    baseName(key) {
      if (!key) return "—"
      const parts = String(key).split("/")
      return parts[parts.length - 1]
    },
    dirName(key) {
      if (!key) return "根目录"
      const parts = String(key).split("/")
      return parts.length > 1 ? parts[0] : "根目录"
    },
    formatTime(putTime) {
      if (!putTime) return "—"
      const ms = Number(putTime) / 10000
      const d = new Date(ms)
      if (isNaN(d.getTime())) return "—"
      const p = n => (n < 10 ? "0" + n : "" + n)
      return d.getFullYear() + "-" + p(d.getMonth() + 1) + "-" + p(d.getDate()) + " " +
        p(d.getHours()) + ":" + p(d.getMinutes())
    },
    fileUrl(row) {
      const domain = this.storageInfo.domain
      if (!domain) return ""
      return "https://" + domain + "/" + row.key
    },
    openFile(row) {
      const url = this.fileUrl(row)
      if (!url) return this.$modal.msgWarning("未配置访问域名")
      window.open(url, "_blank")
    },
    copyLink(row) {
      const url = this.fileUrl(row)
      if (!url) return this.$modal.msgWarning("未配置访问域名")
      const input = document.createElement("input")
      input.value = url
      document.body.appendChild(input)
      input.select()
      try {
        document.execCommand("copy")
        this.$modal.msgSuccess("链接已复制")
      } catch (e) {
        this.$modal.msgError("复制失败，请手动复制")
      }
      document.body.removeChild(input)
    },
    formatSize(size) {
      const n = Number(size) || 0
      if (!n) return "0 B"
      const units = ["B", "KB", "MB", "GB", "TB", "PB"]
      let index = 0
      let val = n
      while (val >= 1024 && index < units.length - 1) {
        val /= 1024
        index++
      }
      return val.toFixed(2) + " " + units[index]
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.bucket-name {
  font-size: 17px;
  letter-spacing: 0;
  word-break: break-all;
}

.chart-box {
  height: 300px;
  padding: 8px 6px 4px;
}

.pn-empty {
  padding: 60px 0;
  text-align: center;
  font-size: 13px;
  color: #a9b3c5;
}
</style>
