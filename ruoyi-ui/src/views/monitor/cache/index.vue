<template>
  <div class="app-container pn-page pn-plain">
    <div class="pn-page-head">
      <div>
        <h2>缓存监控</h2>
        <p>Redis 的运行信息与内存占用，键数量异常增长通常是缓存未设过期</p>
      </div>
      <div class="pn-head-ops">
        <span class="pn-updated" v-if="updatedAt">更新于 {{ updatedAt }}</span>
        <el-button size="small" icon="el-icon-refresh" :loading="loading" @click="getList">刷新</el-button>
      </div>
    </div>

    <div class="pn-kpi-grid">
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>Key 数量</span>
          <span class="pn-chip is-blue">{{ modeText }}</span>
        </div>
        <div class="pn-kpi-val">{{ cache.dbSize || 0 }}<small>个</small></div>
        <div class="pn-kpi-trend">分布 {{ dbList.length }} 个库</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>已用内存</span>
          <span class="pn-chip is-gray">峰值 {{ info.used_memory_peak_human || '—' }}</span>
        </div>
        <div class="pn-kpi-val">{{ info.used_memory_human || '—' }}</div>
        <div class="pn-bar">
          <div class="pn-bar-inner" :class="memBarClass" :style="{ width: memPercent + '%' }"></div>
        </div>
        <div class="pn-kpi-trend">系统总内存 {{ info.total_system_memory_human || '—' }}</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>命中率</span>
          <span class="pn-chip" :class="hitRate >= 80 ? 'is-green' : 'is-orange'">{{ hitRateText }}</span>
        </div>
        <div class="pn-kpi-val">{{ hitRate }}<small>%</small></div>
        <div class="pn-kpi-trend">命中 {{ num(info.keyspace_hits) }} · 未命中 {{ num(info.keyspace_misses) }}</div>
      </div>
      <div class="pn-kpi">
        <div class="pn-kpi-label">
          <span>客户端连接</span>
          <span class="pn-chip is-gray">端口 {{ info.tcp_port || '—' }}</span>
        </div>
        <div class="pn-kpi-val">{{ num(info.connected_clients) }}<small>个</small></div>
        <div class="pn-kpi-trend">累计处理命令 {{ num(info.total_commands_processed) }} 次</div>
      </div>
    </div>

    <div class="pn-card">
      <div class="pn-card-head">
        <div>
          <h3>基本信息</h3>
          <p>Redis {{ info.redis_version || '—' }} · 已运行 {{ info.uptime_in_days || 0 }} 天</p>
        </div>
        <span class="pn-chip" :class="info.aof_enabled === '1' ? 'is-blue' : 'is-gray'">
          AOF {{ info.aof_enabled === '1' ? '已开启' : '未开启' }}
        </span>
      </div>
      <div class="pn-desc">
        <div class="pn-desc-item" v-for="row in infoRows" :key="row.label">
          <div class="pn-desc-label">{{ row.label }}</div>
          <div class="pn-desc-val">{{ row.value }}</div>
        </div>
      </div>
    </div>

    <div class="pn-grid-2" style="margin-top: 16px">
      <div class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>命令调用分布</h3>
            <p>累计调用次数 Top 10，读多写少属正常</p>
          </div>
        </div>
        <div ref="commandstats" class="chart-box" v-show="hasCommands"></div>
        <div class="pn-empty" v-show="!hasCommands">暂无命令统计数据</div>
      </div>

      <div class="pn-card">
        <div class="pn-card-head">
          <div>
            <h3>缓存命中</h3>
            <p>命中率低于 80% 通常意味着缓存穿透或过期策略偏短</p>
          </div>
        </div>
        <div ref="hitChart" class="chart-box" v-show="hasKeyspace"></div>
        <div class="pn-empty" v-show="!hasKeyspace">暂无访问统计数据</div>
      </div>
    </div>

    <div class="pn-card" style="margin-top: 16px">
      <div class="pn-card-head">
        <div>
          <h3>键空间</h3>
          <p>已设过期时间的键会在到期后自动释放</p>
        </div>
        <span class="pn-chip is-blue">共 {{ cache.dbSize || 0 }} 个键</span>
      </div>
      <el-table :data="dbList" size="small" v-if="dbList.length">
        <el-table-column prop="name" label="库" width="120">
          <template slot-scope="scope">
            <span class="pn-cell-strong">db{{ scope.row.index }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="keys" label="键数量" width="120" />
        <el-table-column prop="expires" label="已设过期" width="120" />
        <el-table-column label="过期占比" min-width="220">
          <template slot-scope="scope">
            <div class="disk-usage">
              <div class="pn-bar">
                <div class="pn-bar-inner" :class="expirePercent(scope.row) >= 80 ? 'is-ok' : 'is-warn'"
                     :style="{ width: expirePercent(scope.row) + '%' }"></div>
              </div>
              <span class="disk-num">{{ expirePercent(scope.row) }}%</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="ttlText" label="平均 TTL" min-width="140" />
      </el-table>
      <div class="pn-empty" v-else>当前没有键数据</div>
    </div>
  </div>
</template>

<script>
import { getCache } from "@/api/monitor/cache"
import * as echarts from "echarts"

export default {
  name: "Cache",
  data() {
    return {
      cache: {},
      commandChart: null,
      hitChart: null,
      loading: false,
      updatedAt: "",
      resizeHandler: null
    }
  },
  computed: {
    info() {
      return (this.cache && this.cache.info) || {}
    },
    modeText() {
      return this.info.redis_mode === "standalone" ? "单机" : this.info.redis_mode ? "集群" : "—"
    },
    hasCommands() {
      return (this.cache.commandStats || []).length > 0
    },
    hasKeyspace() {
      return this.num(this.info.keyspace_hits) + this.num(this.info.keyspace_misses) > 0
    },
    hitRate() {
      const hits = Number(this.info.keyspace_hits) || 0
      const misses = Number(this.info.keyspace_misses) || 0
      const total = hits + misses
      if (!total) return 0
      return Math.round((hits / total) * 1000) / 10
    },
    hitRateText() {
      return this.hitRate >= 90 ? "健康" : this.hitRate >= 80 ? "正常" : "偏低"
    },
    memPercent() {
      const used = Number(this.info.used_memory) || 0
      const sys = Number(this.info.total_system_memory) || 0
      if (!sys) return 0
      const raw = Math.min((used / sys) * 100, 100)
      // 占比极低时保留最小可见宽度，避免进度条看起来像一条分割线
      return Math.max(Math.round(raw * 10) / 10, 2)
    },
    memBarClass() {
      if (this.memPercent >= 80) return "is-danger"
      if (this.memPercent >= 60) return "is-warn"
      return ""
    },
    infoRows() {
      const i = this.info
      return [
        { label: "Redis 版本", value: i.redis_version || "—" },
        { label: "运行模式", value: this.modeText },
        { label: "端口", value: i.tcp_port || "—" },
        { label: "运行天数", value: (i.uptime_in_days || 0) + " 天" },
        { label: "最大内存", value: Number(i.maxmemory) > 0 ? i.maxmemory_human : "未限制" },
        { label: "内存碎片率", value: i.mem_fragmentation_ratio || "—" },
        { label: "AOF 持久化", value: i.aof_enabled === "1" ? "已开启" : "未开启" },
        { label: "RDB 最近保存", value: i.rdb_last_bgsave_status === "ok" ? "成功" : (i.rdb_last_bgsave_status || "—") },
        { label: "网络入口 / 出口", value: (i.instantaneous_input_kbps || "0.00") + " / " + (i.instantaneous_output_kbps || "0.00") + " kbps" },
        { label: "内存 RSS", value: i.used_memory_rss_human || "—" },
        { label: "系统总内存", value: i.total_system_memory_human || "—" },
        { label: "累计处理命令", value: this.num(i.total_commands_processed) + " 次" }
      ]
    },
    dbList() {
      const i = this.info
      const list = []
      Object.keys(i).forEach(key => {
        const m = /^db(\d+)$/.exec(key)
        if (!m) return
        const raw = String(i[key] || "")
        const get = name => {
          const r = new RegExp(name + "=(-?\\d+)").exec(raw)
          return r ? Number(r[1]) : 0
        }
        const avgTtl = get("avg_ttl")
        list.push({
          index: Number(m[1]),
          name: "db" + m[1],
          keys: get("keys"),
          expires: get("expires"),
          avgTtl,
          ttlText: avgTtl > 0 ? this.formatTtl(avgTtl) : "无过期键"
        })
      })
      return list.sort((a, b) => a.index - b.index)
    }
  },
  created() {
    this.openLoading()
    this.getList()
  },
  beforeDestroy() {
    if (this.resizeHandler) {
      window.removeEventListener("resize", this.resizeHandler)
    }
    if (this.commandChart) this.commandChart.dispose()
    if (this.hitChart) this.hitChart.dispose()
  },
  methods: {
    /** 查询缓存信息 */
    getList() {
      this.loading = true
      getCache().then(response => {
        this.cache = response.data || {}
        this.loading = false
        this.updatedAt = this.nowTime()
        this.$modal.closeLoading()
        this.$nextTick(() => {
          this.renderCommandChart()
          this.renderHitChart()
        })
      }).catch(() => {
        this.loading = false
        this.$modal.closeLoading()
      })
    },
    renderCommandChart() {
      if (!this.hasCommands || !this.$refs.commandstats) return
      const data = (this.cache.commandStats || [])
        .map(item => ({ name: item.name, value: Number(item.value) || 0 }))
        .sort((a, b) => a.value - b.value)
        .slice(-10)
      if (this.commandChart) this.commandChart.dispose()
      this.commandChart = echarts.init(this.$refs.commandstats)
      this.commandChart.setOption({
        grid: { left: 8, right: 40, top: 12, bottom: 8, containLabel: true },
        tooltip: {
          trigger: "axis",
          axisPointer: { type: "shadow" },
          formatter: params => params[0].name + "：" + params[0].value + " 次"
        },
        xAxis: {
          type: "value",
          axisLine: { show: false },
          axisTick: { show: false },
          splitLine: { lineStyle: { color: "#f0f3f8" } },
          axisLabel: { color: "#77839a", fontSize: 11 }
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
          label: { show: true, position: "right", color: "#77839a", fontSize: 11 }
        }]
      })
      this.bindResize()
    },
    renderHitChart() {
      if (!this.hasKeyspace || !this.$refs.hitChart) return
      const hits = Number(this.info.keyspace_hits) || 0
      const misses = Number(this.info.keyspace_misses) || 0
      if (this.hitChart) this.hitChart.dispose()
      this.hitChart = echarts.init(this.$refs.hitChart)
      this.hitChart.setOption({
        tooltip: {
          trigger: "item",
          formatter: "{b}：{c} 次（{d}%）"
        },
        legend: { bottom: 4, itemWidth: 8, itemHeight: 8, textStyle: { color: "#77839a", fontSize: 12 } },
        series: [{
          type: "pie",
          radius: ["52%", "74%"],
          center: ["50%", "44%"],
          avoidLabelOverlap: false,
          itemStyle: { borderColor: "#fff", borderWidth: 2 },
          label: {
            show: true,
            position: "center",
            formatter: () => this.hitRate + "%\n命中率",
            fontSize: 20,
            fontWeight: 700,
            color: "#1b2437",
            lineHeight: 26
          },
          emphasis: { label: { fontSize: 20 } },
          labelLine: { show: false },
          data: [
            { name: "命中", value: hits, itemStyle: { color: "#2f6bff" } },
            { name: "未命中", value: misses, itemStyle: { color: "#dce4f2" } }
          ]
        }]
      })
      this.bindResize()
    },
    bindResize() {
      if (this.resizeHandler) return
      this.resizeHandler = () => {
        if (this.commandChart) this.commandChart.resize()
        if (this.hitChart) this.hitChart.resize()
      }
      window.addEventListener("resize", this.resizeHandler)
    },
    expirePercent(row) {
      if (!row.keys) return 0
      return Math.round((row.expires / row.keys) * 100)
    },
    formatTtl(ms) {
      if (ms >= 3600000) return (Math.round((ms / 3600000) * 10) / 10) + " 小时"
      if (ms >= 60000) return (Math.round((ms / 60000) * 10) / 10) + " 分钟"
      return (Math.round(ms / 1000) || 0) + " 秒"
    },
    num(val) {
      const n = Number(val)
      return isNaN(n) ? 0 : n
    },
    nowTime() {
      const d = new Date()
      const p = n => (n < 10 ? "0" + n : "" + n)
      return p(d.getHours()) + ":" + p(d.getMinutes()) + ":" + p(d.getSeconds())
    },
    // 打开加载层
    openLoading() {
      this.$modal.loading("正在加载缓存监控数据，请稍候！")
    }
  }
}
</script>

<style lang="scss" scoped>
.pn-page {
  padding-top: 20px;
}

.chart-box {
  height: 320px;
  padding: 8px 6px 4px;
}

.pn-empty {
  padding: 60px 0;
  text-align: center;
  font-size: 13px;
  color: #a9b3c5;
}

.disk-usage {
  display: flex;
  align-items: center;
  gap: 10px;
  max-width: 280px;

  .pn-bar {
    flex: 1;
    min-width: 80px;
  }
}

.disk-num {
  width: 44px;
  text-align: right;
  font-size: 12px;
  color: var(--text-sub);
}

.pn-desc-item {
  min-width: 0;
}
</style>
