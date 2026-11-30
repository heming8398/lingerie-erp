const { apiBase } = require('../../config')
Page({
  data: { token: '', username: '', password: '', orderNo: '', styleNo: '', skuCode: '', productionOrderId: 0, productionLineId: 0, operationId: 0, workerId: 0, goodQty: 0, defectQty: 0, reworkQty: 0, operations: [], operationIndex: 0, summary: null, pendingReports: [], factorySummary: null },
  onLoad() {
    const token = wx.getStorageSync('erpToken') || ''
    this.setData({ token, workerId: wx.getStorageSync('erpUserId') || 0 })
    if (token && apiBase()) { this.loadOperations(); this.loadSummary() }
  },
  auth() { return { Authorization: 'Bearer ' + this.data.token } },
  loadOperations() {
    wx.request({ url: apiBase() + '/operations', header: this.auth(), success: r => { if (r.statusCode === 200) this.setData({ operations: r.data || [] }) } })
  },
  loadSummary() {
    wx.request({ url: apiBase() + '/reports/me/summary', header: this.auth(), success: r => { if (r.statusCode === 200) this.setData({ summary: r.data.summary }) } })
  },
  username(e) { this.setData({ username: e.detail.value }) },
  password(e) { this.setData({ password: e.detail.value }) },
  login() {
    if (!apiBase()) { wx.showToast({ title: '尚未配置真机 API 域名', icon: 'none' }); return }
    wx.request({ url: apiBase() + '/auth/login', method: 'POST', data: { username: this.data.username, password: this.data.password }, success: r => {
      if (r.statusCode !== 200) { wx.showToast({ title: '登录失败', icon: 'none' }); return }
      wx.setStorageSync('erpToken', r.data.token); wx.setStorageSync('erpUserId', r.data.userId)
      this.setData({ token: r.data.token, workerId: r.data.userId }); this.loadOperations(); this.loadSummary()
    }, fail: () => wx.showToast({ title: '网络连接失败', icon: 'none' }) })
  },
  logout() {
    wx.request({ url: apiBase() + '/auth/logout', method: 'POST', header: this.auth() })
    wx.removeStorageSync('erpToken'); wx.removeStorageSync('erpUserId')
    this.setData({ token: '', workerId: 0, summary: null, orderNo: '', productionOrderId: 0, productionLineId: 0 })
  },
  scan() {
    wx.scanCode({ success: r => {
      this.setData({ orderNo: r.result, productionOrderId: 0, productionLineId: 0, styleNo: '', skuCode: '' })
      wx.request({ url: apiBase() + '/barcodes/' + encodeURIComponent(r.result), header: this.auth(), success: x => {
        if (x.statusCode === 200 && x.data.productionLineId) this.setData({ productionOrderId: x.data.productionOrderId, productionLineId: x.data.productionLineId, styleNo: x.data.styleNo, skuCode: x.data.skuCode })
        else wx.showToast({ title: '条码未匹配生产明细', icon: 'none' })
      }, fail: () => wx.showToast({ title: '条码解析失败', icon: 'none' }) })
    } })
  },
loadFactorySummary() {
    wx.request({ url: apiBase() + '/dashboard/summary', header: this.auth(), success: r => {
      if (r.statusCode === 200) this.setData({ factorySummary: r.data })
      else wx.showToast({ title: '当前账号无老板看板权限', icon: 'none' })
    } })
  },
  loadPending() {
    wx.request({ url: apiBase() + '/reports/pending', header: this.auth(), success: r => {
      if (r.statusCode === 200) this.setData({ pendingReports: r.data || [] })
      else wx.showToast({ title: '当前账号无组长审核权限', icon: 'none' })
    } })
  },
  approveReport(e) {
    const id = Number(e.currentTarget.dataset.id)
    wx.request({ url: apiBase() + '/reports/' + id + '/approve', method: 'POST', header: this.auth(), data: { reviewerId: this.data.workerId }, success: r => {
      wx.showToast({ title: r.statusCode < 300 ? '审核通过' : '审核失败', icon: r.statusCode < 300 ? 'success' : 'none' })
      if (r.statusCode < 300) this.loadPending()
    } })
  },
  rejectReport(e) {
    const id = Number(e.currentTarget.dataset.id)
    wx.showModal({ title: '拒绝报工', content: '确认拒绝此条报工并留存审核记录？', success: result => {
      if (!result.confirm) return
      wx.request({ url: apiBase() + '/reports/' + id + '/reject', method: 'POST', header: this.auth(), data: { reviewerId: this.data.workerId, reason: '组长审核拒绝' }, success: r => {
        wx.showToast({ title: r.statusCode < 300 ? '已拒绝' : '操作失败', icon: r.statusCode < 300 ? 'success' : 'none' })
        if (r.statusCode < 300) this.loadPending()
      } })
    } })
  },
  operation(e) { const i = Number(e.detail.value); this.setData({ operationIndex: i, operationId: this.data.operations[i] ? this.data.operations[i].id : 0 }) },
  good(e) { this.setData({ goodQty: Number(e.detail.value) }) },
  defect(e) { this.setData({ defectQty: Number(e.detail.value) }) },
  rework(e) { this.setData({ reworkQty: Number(e.detail.value) }) },
  submit() {
    if (!this.data.productionOrderId || !this.data.productionLineId || !this.data.operationId || !this.data.workerId) { wx.showToast({ title: '请扫描工单并选择工序', icon: 'none' }); return }
    const body = { productionOrderId: this.data.productionOrderId, productionLineId: this.data.productionLineId, operationId: this.data.operationId, workerId: this.data.workerId, goodQty: this.data.goodQty, defectQty: this.data.defectQty, reworkQty: this.data.reworkQty }
    wx.request({ url: apiBase() + '/reports', method: 'POST', header: this.auth(), data: body, success: r => {
      wx.showToast({ title: r.statusCode < 300 ? '报工已提交' : '提交失败', icon: r.statusCode < 300 ? 'success' : 'none' })
      if (r.statusCode < 300) { this.setData({ goodQty: 0, defectQty: 0, reworkQty: 0 }); this.loadSummary() }
    }, fail: () => wx.showToast({ title: '网络连接失败', icon: 'none' }) })
  }
})
