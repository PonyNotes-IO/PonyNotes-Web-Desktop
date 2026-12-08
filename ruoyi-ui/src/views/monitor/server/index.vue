<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>服务监控</h2>
        <p>服务器与 JVM 的实时运行状态，用于排查性能问题</p>
      </div>
      <div class="pn-head-ops">
        <span class="pn-updated" v-if="updatedAt">更新于 {{ updatedAt }}</span>
        <el-switch v-model="autoRefresh" active-text="自动刷新" @change="toggleAutoRefresh" />
        <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="getList">刷新</el-button>
      </div>
    </div>

    <!-- 核心指标 -->
    <div class="pn-kpi-grid">
      <div class="pn-kpi" v-for="item in kpis" :key="item.label">
        <div class="pn-kpi-label">
          <span>{{ item.label }}</span>
          <span class="pn-chip" :class="item.chipClass">{{ item.chip }}</span>
        </div>
        <div class="pn-kpi-val">{{ item.value }}<small v-if="item.unit">{{ item.unit }}</small></div>
        <div class="pn-bar">
          <div class="pn-bar-inner" :class="barClass(item.percent)" :style="{ width: barWidth(item.percent) }"></div>
        </div>
        <div class="pn-kpi-trend">{{ item.sub }}</div>
      </div>
    </div>

    <div class="pn-grid-2">
      <div class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>服务器信息</h3>
            <p>承载后台服务的主机</p>
          </div>
        </div>
        <div class="pn-desc is-2">
          <div class="pn-desc-item" :class="{ 'is-span2': row.span }" v-for="row in sysRows" :key="row.label">
            <div class="pn-desc-label">{{ row.label }}</div>
            <div class="pn-desc-val">{{ row.value || '—' }}</div>
          </div>
        </div>
      </div>

      <div class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>Java 虚拟机</h3>
            <p>进程视角的内存与运行时长</p>
          </div>
        </div>
        <div class="pn-desc is-2">
          <div class="pn-desc-item" :class="{ 'is-span2': row.span }" v-for="row in jvmRows" :key="row.label">
            <div class="pn-desc-label">{{ row.label }}</div>
            <div class="pn-desc-val">{{ row.value || '—' }}</div>
          </div>
        </div>
      </div>
    </div>

    <!-- 磁盘 -->
    <div class="pn-card" style="margin-top: 16px">
      <div class="pn-card-head">
        <div>
          <h3>磁盘状态</h3>
          <p>占用超过 80% 需要关注，超过 90% 会影响日志与上传写入</p>
        </div>
        <span class="pn-chip" :class="diskChipClass">{{ diskCount }} 个分区</span>
      </div>
      <el-table :data="server.sysFiles || []" size="small">
        <el-table-column prop="dirName" label="盘符" min-width="110">
          <template slot-scope="scope">
            <span class="pn-cell-strong">{{ scope.row.dirName }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sysTypeName" label="文件系统" width="110" />
        <el-table-column prop="typeName" label="盘符类型" min-width="200" show-overflow-tooltip />
        <el-table-column prop="total" label="总大小" width="110" />
        <el-table-column prop="used" label="已用" width="110" />
        <el-table-column prop="free" label="可用" width="110" />
        <el-table-column label="使用率" min-width="200">
          <template slot-scope="scope">
            <div class="disk-usage">
              <div class="pn-bar">
                <div class="pn-bar-inner" :class="barClass(scope.row.usage)" :style="{ width: barWidth(scope.row.usage) }"></div>
              </div>
              <span class="disk-num" :class="textClass(scope.row.usage)">{{ scope.row.usage }}%</span>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script>
import { getServer } from "@/api/monitor/server"

export default {
  name: "Server",
  data() {
    return {
      // 服务器信息
      server: {},
      loading: false,
      autoRefresh: false,
      timer: null,
      updatedAt: ""
    }
  },
  computed: {
    kpis() {
      const s = this.server || {}
      const cpu = s.cpu || {}
      const mem = s.mem || {}
      const jvm = s.jvm || {}
      const disks = s.sysFiles || []
      const topDisk = disks.slice().sort((a, b) => (b.usage || 0) - (a.usage || 0))[0] || {}
      return [
        {
          label: "CPU 占用",
          value: this.num(cpu.used),
          unit: "%",
          percent: cpu.used || 0,
          chip: (cpu.cpuNum || 0) + " 核",
          chipClass: "is-blue",
          sub: "系统 " + this.num(cpu.sys) + "% · 空闲 " + this.num(cpu.free) + "%"
        },
        {
          label: "物理内存",
          value: this.num(mem.usage),
          unit: "%",
          percent: mem.usage || 0,
          chip: "内存",
          chipClass: "is-gray",
          sub: mem.total ? "已用 " + mem.used + "G / 共 " + mem.total + "G" : "—"
        },
        {
          label: "JVM 堆内存",
          value: this.num(jvm.usage),
          unit: "%",
          percent: jvm.usage || 0,
          chip: "JVM",
          chipClass: "is-gray",
          sub: jvm.total ? "已用 " + jvm.used + "M / 已分配 " + jvm.total + "M" : "—"
        },
        {
          label: "磁盘占用" + (topDisk.dirName ? " " + topDisk.dirName : ""),
          value: this.num(topDisk.usage),
          unit: "%",
          percent: topDisk.usage || 0,
          chip: "最高分区",
          chipClass: topDisk.usage > 80 ? "is-orange" : "is-gray",
          sub: topDisk.total ? "已用 " + topDisk.used + " / 共 " + topDisk.total : "—"
        }
      ]
    },
    sysRows() {
      const sys = this.server.sys || {}
      const cpu = this.server.cpu || {}
      const mem = this.server.mem || {}
      return [
        { label: "服务器名称", value: sys.computerName },
        { label: "服务器 IP", value: sys.computerIp },
        { label: "操作系统", value: sys.osName },
        { label: "系统架构", value: sys.osArch },
        { label: "CPU 核心数", value: cpu.cpuNum ? cpu.cpuNum + " 核" : "" },
        { label: "内存总量", value: mem.total ? mem.total + "G" : "" },
        { label: "项目路径", value: sys.userDir, span: true }
      ]
    },
    jvmRows() {
      const jvm = this.server.jvm || {}
      return [
        { label: "Java 名称", value: jvm.name },
        { label: "Java 版本", value: jvm.version },
        { label: "启动时间", value: jvm.startTime },
        { label: "运行时长", value: jvm.runTime },
        { label: "堆已分配", value: jvm.total ? jvm.total + "M" : "" },
        { label: "堆上限", value: jvm.max ? jvm.max + "M" : "" },
        { label: "安装路径", value: jvm.home, span: true },
        { label: "运行参数", value: jvm.inputArgs, span: true }
      ]
    },
    diskCount() {
      return (this.server.sysFiles || []).length
    },
    diskChipClass() {
      const disks = this.server.sysFiles || []
      if (disks.some(d => (d.usage || 0) >= 90)) return "is-red"
      if (disks.some(d => (d.usage || 0) >= 80)) return "is-orange"
      return "is-green"
    }
  },
  created() {
    this.openLoading()
    this.getList()
  },
  beforeDestroy() {
    this.stopTimer()
  },
  methods: {
    /** 查询服务器信息 */
    getList() {
      this.loading = true
      getServer().then(response => {
        this.server = response.data || {}
        this.loading = false
        this.updatedAt = this.nowTime()
        this.$modal.closeLoading()
      }).catch(() => {
        this.loading = false
        this.$modal.closeLoading()
      })
    },
    toggleAutoRefresh(val) {
      this.stopTimer()
      if (val) {
        this.timer = setInterval(this.getList, 10000)
      }
    },
    stopTimer() {
      if (this.timer) {
        clearInterval(this.timer)
        this.timer = null
      }
    },
    nowTime() {
      const d = new Date()
      const p = n => (n < 10 ? "0" + n : "" + n)
      return p(d.getHours()) + ":" + p(d.getMinutes()) + ":" + p(d.getSeconds())
    },
    num(val) {
      if (val === undefined || val === null || val === "") return "0"
      const n = Number(val)
      return isNaN(n) ? val : n.toFixed(2)
    },
    barWidth(percent) {
      const n = Math.max(0, Math.min(Number(percent) || 0, 100))
      return n + "%"
    },
    barClass(percent) {
      const n = Number(percent) || 0
      if (n >= 90) return "is-danger"
      if (n >= 75) return "is-warn"
      return ""
    },
    textClass(percent) {
      const n = Number(percent) || 0
      if (n >= 90) return "is-danger-text"
      if (n >= 75) return "is-warn-text"
      return ""
    },
    // 打开加载层
    openLoading() {
      this.$modal.loading("正在加载服务监控数据，请稍候！")
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.disk-usage {
  display: flex;
  align-items: center;
  gap: 10px;

  .pn-bar {
    flex: 1;
    min-width: 80px;
  }
}

.disk-num {
  width: 52px;
  text-align: right;
  font-size: 12px;
  color: var(--text-sub);

  &.is-warn-text { color: var(--orange); font-weight: 600; }
  &.is-danger-text { color: var(--red); font-weight: 600; }
}

.pn-desc-item {
  min-width: 0;
}
</style>
